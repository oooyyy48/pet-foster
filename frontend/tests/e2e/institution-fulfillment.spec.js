import { expect, test } from '@playwright/test'

const zone = 'Asia/Shanghai'
const today = '2026-12-05'
const row = (id, checkOut = today) => ({
  id: String(id), orderNo: `PF-${id}`, petName: id === 17 ? '布丁' : '小满',
  serviceName: '猫咪独立照护', checkIn: '2026-12-03', checkOut,
})

async function start(page, { staff = false, empty = false } = {}) {
  await page.addInitScript(() => {
    sessionStorage.setItem('paw-neighbors.session', JSON.stringify({ token: 'fulfillment-fixture', expiresAt: Date.now() + 120_000 }))
  })
  let failure = false
  await page.route('**/api/v1/**', (route) => {
    const { pathname, searchParams } = new URL(route.request().url())
    let data = null
    if (pathname === '/api/v1/me') data = { id: '100', role: 'INSTITUTION', nickname: '小爪照护',
      ...(staff ? { institutionRole: 'STAFF', permissions: ['FULFILLMENT'] } : { institutionRole: 'MANAGER' }) }
    if (pathname === '/api/v1/institution/profile') data = { status: 'APPROVED' }
    if (pathname.endsWith('/unread-count')) data = { count: 0 }
    if (pathname.endsWith('/dashboard/fulfillment')) {
      if (failure) return route.fulfill({ status: 503, json: { code: 'FAILED', message: '稍后重试' } })
      const queue = searchParams.get('queue')
      const pageNumber = Number(searchParams.get('page'))
      const counts = { checkIns: 1, dailyRecords: 11, checkOuts: 2, awaitingConfirmation: 3, awaitingPayment: 1, overdueCheckOuts: 1 }
      if (empty) for (const key in counts) counts[key] = 0
      const list = empty ? [] : queue === 'DAILY_RECORD'
        ? Array.from({ length: 11 }, (_, index) => row(index + 7))
        : queue === 'CHECK_OUT' ? [row(34, '2026-12-04'), row(35)]
          : queue === 'CHECK_IN' ? [row(1)] : []
      data = { today, timeZone: zone, generatedAt: '2026-12-05T03:15:00Z', counts, queue,
        orders: { items: list.slice((pageNumber - 1) * 10, pageNumber * 10), page: pageNumber, pageSize: 10, total: list.length } }
    }
    if (pathname.endsWith('/institution/orders')) data = { items: [], page: 1, pageSize: 20, total: 0 }
    if (/\/institution\/orders\/\d+$/.test(pathname)) {
      const id = pathname.split('/').at(-1)
      data = { order: { ...row(Number(id)), timeZone: zone, status: 'CHECKED_IN', checkedInAt: '2026-12-04T05:00:00Z',
        institutionId: '1', totalAmount: '40.00', nightlyPrice: '40.00', nights: 1 }, timeline: [] }
    }
    if (pathname.endsWith('/health-records')) data = []
    return route.fulfill({ json: { code: 'OK', data } })
  })
  return { fail: (value) => { failure = value } }
}

test('fulfillment keeps the selected queue and page when opening an action and returning', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await start(page)
  await page.goto('/institution/dashboard')
  await expect(page.getByRole('button', { name: '打开功能菜单' })).toHaveAttribute('aria-expanded', 'false')
  await expect(page).toHaveURL('/institution/dashboard?queue=CHECK_OUT')
  const queue = page.getByRole('navigation', { name: '履约队列' })
  await queue.getByRole('link', { name: /待填日报/ }).focus()
  await page.keyboard.press('Enter')
  await expect(queue.getByRole('link', { name: /待填日报/ })).toHaveAttribute('aria-current', 'true')
  await page.getByRole('link', { name: '下一页' }).click()
  await expect(page).toHaveURL('/institution/dashboard?queue=DAILY_RECORD&page=2')
  await page.getByRole('link', { name: '填写日报：布丁，PF-17' }).click()
  await expect(page).toHaveURL('/institution/orders/17?fulfillment=DAILY_RECORD&taskPage=2#health-records')
  await expect(page.getByRole('heading', { name: '健康日报' })).toBeFocused()
  await page.getByRole('link', { name: '返回今日履约' }).click()
  await expect(page.getByRole('link', { name: '填写日报：布丁，PF-17' })).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
})

test('checkout shows overdue before due today; a failed refresh retains records', async ({ page }, info) => {
  const fixture = await start(page)
  await page.goto('/institution/dashboard?queue=CHECK_OUT')
  await expect(page.getByText('离店逾期')).toBeVisible()
  const links = page.getByRole('link', { name: /登记离店：/ })
  await expect(links.first()).toHaveAccessibleName('登记离店：小满，PF-34')
  await expect(links.first()).toHaveAttribute('href', '/institution/orders/34?fulfillment=CHECK_OUT#order-actions')
  if (process.env.E2E_FULFILLMENT_SCREENSHOTS) {
    await page.screenshot({ path: info.outputPath('fulfillment-desktop.png') })
    await page.setViewportSize({ width: 390, height: 844 })
    await page.reload()
    await expect(page.getByRole('button', { name: '打开功能菜单' })).toHaveAttribute('aria-expanded', 'false')
    await expect(links).toHaveCount(2)
    await page.screenshot({ path: info.outputPath('fulfillment-mobile.png') })
  }
  fixture.fail(true)
  await page.getByRole('button', { name: '刷新待办' }).click()
  await expect(page.getByRole('alert')).toContainText('暂显示上次读取')
  await expect(links).toHaveCount(2)
  fixture.fail(false)
  await page.getByRole('button', { name: '刷新待办' }).click()
  await expect(page.getByRole('alert')).toHaveCount(0)
  await links.first().click()
  await expect(page.getByRole('heading', { name: '预约操作' })).toBeFocused()
  await expect(page.getByRole('button', { name: '登记离店', exact: true })).toBeVisible()
})

test('task counts exclude payments and the chart opens and focuses the corresponding queue', async ({ page }, info) => {
  await start(page)
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/institution/dashboard?queue=CHECK_OUT&from=2026-12-01&to=2026-12-05')
  await expect(page.getByRole('img', { name: '共 17 项待办' })).toBeVisible()
  await expect(page.getByRole('link', { name: /待支付预约/ })).toHaveAttribute('href', '/institution/orders?status=AWAITING_PAYMENT')
  await expect(page.getByRole('main').getByRole('link', { name: '订单报表' })).toHaveAttribute('href', '/institution/reports?from=2026-12-01&to=2026-12-05')
  const daily = page.getByRole('button', { name: /查看待填日报，11 项/ })
  await daily.focus()
  await expect(page.locator('.ring')).toContainText('65%')
  await daily.press('Enter')
  await expect(page).toHaveURL('/institution/dashboard?queue=DAILY_RECORD')
  await expect(page.getByRole('link', { name: /填写日报：/ })).toHaveCount(10)
  await expect(page.locator('#task-title')).toBeFocused()
  await expect(page.locator('#task-title')).toBeInViewport()
  await page.locator('h1').hover()
  for (const width of [1440, 1024, 820, 768, 390, 320]) {
    await page.setViewportSize({ width, height: 900 })
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    if (process.env.E2E_FULFILLMENT_SCREENSHOTS) {
      await page.screenshot({ path: info.outputPath(`daily-${width}.png`), animations: 'disabled' })
    }
  }
})

test('empty dashboard supports booking search and respects staff menu permissions', async ({ page }, info) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await start(page, { staff: true, empty: true })
  await page.goto('/institution/dashboard')
  await expect(page.getByRole('img', { name: '共 0 项待办' })).toBeVisible()
  await expect(page.getByText('今天没有待登记入住的订单。')).toBeVisible()
  await expect(page.getByRole('link', { name: '查看全部预约' })).toHaveAttribute('href', '/institution/orders')
  await expect(page.getByRole('navigation', { name: '机构经营' })).toHaveCount(0)
  if (process.env.E2E_FULFILLMENT_SCREENSHOTS) {
    await page.screenshot({ path: info.outputPath('empty.png') })
  }
  await page.keyboard.press('Control+k')
  const search = page.getByRole('dialog', { name: '搜索机构功能' })
  await expect(search.getByRole('link', { name: /寄养预约/ })).toBeVisible()
  await expect(search.getByRole('link', { name: /钱包|报表/ })).toHaveCount(0)
  await search.getByRole('searchbox').fill('钱包')
  await expect(search.getByRole('status')).toContainText('没有匹配的功能')
  await page.keyboard.press('Escape')
  await expect(page.getByRole('button', { name: '搜索机构功能' })).toBeFocused()
  const input = page.getByRole('searchbox', { name: '订单号、宠物或客户' })
  await input.fill('  PF-34  ')
  await input.press('Enter')
  await expect(page).toHaveURL('/institution/orders?keyword=PF-34')
  await expect(input).toHaveValue('PF-34')
})
