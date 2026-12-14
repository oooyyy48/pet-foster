import { expect, test } from '@playwright/test'

async function openReviews(page, admin) {
  const base = admin ? '/admin/reviews' : '/institution/reviews'
  const items = [
    { id: '42', orderId: '18', nickname: 'MoMo', stars: 5, status: 'VISIBLE', createdAt: '2026-12-11T07:28:00Z',
      institutionName: '维也猫·黄石湖北理工店', content: '宠物精神状态非常好，值得推荐的一家宝藏店铺。' },
    { id: '41', orderId: '4', nickname: '小许', stars: 4, status: 'VISIBLE', createdAt: '2026-12-01T06:00:00Z',
      institutionName: '云栖猫舍', content: '房间干净，客服沟通及时。', reply: '欢迎布丁下次再来！', repliedAt: '2026-12-01T10:00:00Z' },
  ]
  if (admin) Object.assign(items[1], { reportStatus: 'PENDING', reportReason: '评价中包含其他订单的信息，请核查。' })
  const writes = []
  await page.addInitScript(() => {
    sessionStorage.setItem('paw-neighbors.session', JSON.stringify({ token: 'review-test', expiresAt: Date.now() + 120000 }))
  })
  await page.route('**/api/v1/**', async route => {
    const request = route.request()
    const url = new URL(request.url())
    const path = url.pathname.replace('/api/v1', '')
    const ok = data => route.fulfill({ json: { code: 'OK', data } })
    if (path === '/me') return ok(admin ? { id: '1', role: 'ADMIN', nickname: '平台管理员' } : {
      id: '2', role: 'INSTITUTION', nickname: '维也猫', institutionRole: 'MANAGER', permissions: ['FULFILLMENT', 'MANAGE_INSTITUTION'],
    })
    if (path === '/institution/profile') return ok({ status: 'APPROVED', timeZone: 'Asia/Shanghai' })
    if (path.endsWith('/unread-count')) return ok({ count: 2 })
    if (path === base + '/summary') {
      const visible = items.filter(item => item.status === 'VISIBLE')
      return ok({ total: items.length, visible: visible.length, averageStars: visible.length === 2 ? 4.5 : 5,
        fiveStars: 1, fourStars: visible.length - 1, threeStars: 0, twoStars: 0, oneStar: 0,
        pending: items.filter(item => admin ? item.reportStatus === 'PENDING' : !item.reply).length })
    }
    if (path === base) {
      const q = url.searchParams
      const results = items.filter(item => (!q.has('reported') || item.reportStatus === 'PENDING') &&
        (!q.has('status') || q.get('status') === item.status) && (!q.has('stars') || q.get('stars') === String(item.stars)) &&
        (!q.has('replied') || q.get('replied') === String(Boolean(item.reply))) && (!q.has('keyword') || item.content.includes(q.get('keyword'))))
      return ok({ total: results.length, page: 1, pageSize: 20, items: results })
    }
    if (path.startsWith(base + '/')) {
      const body = request.postDataJSON()
      writes.push({ path, body })
      if (body.content && writes.length === 1) return route.fulfill({ status: 503, json: { code: 'UNAVAILABLE', message: '请稍后重试' } })
      const item = items.find(row => path.startsWith(base + '/' + row.id))
      if (body.content) item.reply = body.content
      if (body.reason) item.reportStatus = 'PENDING'
      if (body.action) {
        item.status = body.action === 'HIDE' ? 'HIDDEN' : 'VISIBLE'
        item.reportStatus = null
        item.reportReason = null
        item.hiddenReason = body.note
      }
      return ok(item)
    }
    return ok(null)
  })
  await page.goto(base)
  await expect(page.getByText(items[0].content)).toBeVisible()
  return writes
}

const button = (page, name) => page.getByRole('button', { name, exact: true })

test('机构按回复和星级筛选，失败保留草稿，发布后不能重复回复', async ({ page }) => {
  const writes = await openReviews(page, false)
  await button(page, '待回复').click()
  await page.getByLabel('评价星级').selectOption('4')
  await expect(page.getByText('没有匹配的评价')).toBeVisible()
  await button(page, '查看全部评价').click()
  await button(page, '回复评价').click()
  await expect(page.getByLabel('回复内容')).toBeFocused()
  await page.getByLabel('回复内容').fill('感谢您的反馈')
  await button(page, '发布回复').click()
  await expect(page.getByText('操作未完成')).toBeVisible()
  await expect(page.getByLabel('回复内容')).toHaveValue('感谢您的反馈')
  await button(page, '发布回复').click()
  await expect(page.getByText('感谢您的反馈', { exact: true })).toBeVisible()
  await expect(button(page, '回复评价')).toHaveCount(0)
  await button(page, '申请下架').first().click()
  await page.getByLabel('申请下架原因').fill('订单信息错误')
  await button(page, '提交下架申请').click()
  await expect(page.getByText('举报处理中')).toBeVisible()
  expect(writes.at(-1)).toEqual({ path: '/institution/reviews/42/reports', body: { reason: '订单信息错误' } })
})

test('平台筛选举报、审核下架并恢复展示', async ({ page }) => {
  const writes = await openReviews(page, true)
  await button(page, '待处理举报').click()
  await expect(page.getByText('MoMo')).toHaveCount(0)
  await button(page, '下架评价').click()
  await expect(page.getByText(/同时通过/)).toBeVisible()
  await page.getByLabel('审核说明').fill('订单不符')
  await button(page, '确认下架评价').click()
  await expect(page.getByText('没有匹配的评价')).toBeVisible()
  expect(writes[0]).toEqual({ path: '/admin/reviews/41', body: { action: 'HIDE', note: '订单不符' } })
  await button(page, '查看全部评价').click()
  await page.getByLabel('评价状态').selectOption('HIDDEN')
  await page.getByLabel('关键词').fill('干净')
  await button(page, '搜索评价').click()
  await expect(page).toHaveURL(/keyword=/)
  await button(page, '恢复展示').click()
  await page.getByLabel('审核说明').fill('核实属实')
  await button(page, '确认恢复展示').click()
  await expect(page.getByText('评价已恢复展示。')).toBeVisible()
  expect(writes[1].body.action).toBe('RESTORE')
})
