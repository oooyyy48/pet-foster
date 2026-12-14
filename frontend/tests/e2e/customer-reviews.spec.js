import { expect, test } from '@playwright/test'

async function mockReviews(page) {
  const items = [
    { orderId: '187', institutionName: '维也猫 · 黄石湖北理工店', petName: '布丁', species: 'CAT', serviceName: '猫咪独享房',
      checkInDate: '2026-12-06', checkOutDate: '2026-12-10', nights: 4 },
    { orderId: '163', institutionName: '山野小院宠物民宿', petName: '豆包', species: 'DOG', serviceName: '庭院活力房',
      checkInDate: '2026-11-18', checkOutDate: '2026-11-21', nights: 3, review: { stars: 5, createdAt: '2026-11-21T09:20:00Z',
        content: '每天都能收到豆包在院子里玩的视频。接它回家时，连平时怕生的它都舍不得走了。',
        reply: '谢谢你的信任！豆包最喜欢在草地上追球了，期待下次再见。', repliedAt: '2026-11-22T02:36:00Z' } },
    { orderId: '138', institutionName: '云栖猫舍', petName: '布丁', species: 'CAT', serviceName: '阳光猫房',
      checkInDate: '2026-10-01', checkOutDate: '2026-10-06', nights: 5, review: { stars: 4, createdAt: '2026-10-07T05:20:00Z',
        content: '房间很干净，布丁第二天就适应了新环境。' } },
  ]
  const writes = []
  await page.addInitScript(() => {
    sessionStorage.setItem('paw-neighbors.session', JSON.stringify({ token: 'customer-review-test', expiresAt: Date.now() + 120000 }))
  })
  await page.route('**/api/v1/**', route => {
    const request = route.request()
    const url = new URL(request.url())
    const path = url.pathname.replace('/api/v1', '')
    const ok = data => route.fulfill({ json: { code: 'OK', data } })
    if (path === '/me') return ok({ id: '9', role: 'CUSTOMER', nickname: '小许' })
    if (path.endsWith('/unread-count')) return ok({ count: 2 })
    if (path === '/orders') return ok({ items: [], page: 1, pageSize: 10, total: 0 })
    if (path === '/orders/reviews') {
      const groups = { all: items, pending: items.filter(i => !i.review), reviewed: items.filter(i => i.review),
        replied: items.filter(i => i.review?.reply) }
      const results = groups[url.searchParams.get('filter').toLowerCase()]
      return ok({ items: results, page: 1, pageSize: 10, total: results.length,
        counts: Object.fromEntries(Object.entries(groups).map(([key, rows]) => [key, rows.length])) })
    }
    if (path === '/orders/187/reviews' && request.method() === 'POST') {
      writes.push(request.postDataJSON())
      if (writes.length === 1) return route.fulfill({ status: 503, json: { code: 'UNAVAILABLE', message: '请重试' } })
      items[0].review = { ...writes[1], createdAt: '2026-12-12T07:30:00Z' }
      return ok(items[0].review)
    }
    return route.fulfill({ status: 404, json: { code: 'NOT_FOUND' } })
  })
  return writes
}

test('从我的预约评价，提交失败保留草稿，成功后更新待评价和历史', async ({ page }) => {
  const writes = await mockReviews(page)
  await page.goto('/account/orders')
  await page.getByRole('main').getByRole('link', { name: '寄养评价' }).click()
  const tabs = page.getByRole('navigation', { name: '评价分组' })
  await tabs.getByRole('link', { name: /待评价/ }).click()
  await page.getByRole('button', { name: '写评价' }).click()
  const dialog = page.getByRole('dialog')
  await dialog.getByRole('radio', { name: /4 星/ }).check()
  const text = dialog.getByLabel('评价内容')
  await text.fill('   ')
  const submit = dialog.getByRole('button', { name: '发布评价' })
  await expect(submit).toBeDisabled()
  await text.fill('沟通及时，布丁吃得很好。')
  await submit.click()
  await expect(dialog.getByText('操作未完成')).toBeVisible()
  await expect(text).toHaveValue('沟通及时，布丁吃得很好。')
  await submit.click()
  await expect(page.getByText('目前没有待评价的订单')).toBeVisible()
  expect(writes[1]).toEqual({ stars: 4, content: '沟通及时，布丁吃得很好。' })
  await tabs.getByRole('link', { name: /已评价/ }).click()
  await expect(page.getByText('沟通及时，布丁吃得很好。')).toBeVisible()
  await tabs.getByRole('link', { name: /有回复/ }).click()
  await expect(page.getByRole('article')).toHaveCount(1)
  await expect(page.getByText(/最喜欢在草地上追球/)).toBeVisible()
  await expect(page.getByRole('link', { name: /查看关联订单 #163/ })).toHaveAttribute('href', '/account/orders/163')
})

test('桌面和手机可从主导航进入，评价和订单入口在窄屏可用', async ({ page }, info) => {
  await mockReviews(page)
  await page.goto('/account/orders')
  await page.getByRole('navigation', { name: '用户工作区导航', exact: true }).getByRole('link', { name: '评价' }).click()
  await expect(page.getByRole('article')).toHaveCount(3)
  const capture = async name => {
    if (process.env.E2E_REVIEW_SCREENSHOTS) await page.screenshot({ path: info.outputPath(name + '.png'), animations: 'disabled' })
  }
  for (const width of [1440, 901, 768, 390, 320]) {
    await page.setViewportSize({ width, height: 920 })
    await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    await page.mouse.move(0, 0)
    await capture('customer-' + width)
    if (width < 500) {
      await expect(page.getByRole('navigation', { name: '用户工作区快捷导航' }).getByRole('link', { name: '评价' }))
        .toHaveAttribute('aria-current', 'page')
      await page.getByRole('button', { name: '写评价' }).click()
      const dialog = page.getByRole('dialog')
      await expect(dialog).toBeVisible()
      expect(await dialog.evaluate(el => el.scrollWidth <= el.clientWidth)).toBe(true)
      await capture('editor-' + width)
      await page.keyboard.press('Escape')
      await expect(dialog).not.toBeVisible()
    }
  }
})
