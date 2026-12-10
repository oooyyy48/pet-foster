import { expect, test } from '@playwright/test'

const base = {
  customerAccountId: '21', serviceName: '猫咪标准寄养', nights: 4, nightlyPrice: '80.00', petCount: 1,
  timeZone: 'Asia/Shanghai', createdAt: '2026-12-01T01:00:00Z',
}
const roster = () => [
  { ...base, id: '51', orderNo: 'PF-2026-0051', institutionId: '7', institutionName: '南山猫舍', customerName: '林小满',
    petName: '年糕', checkIn: '2026-12-01', checkOut: '2026-12-05', totalAmount: '320.00', status: 'AWAITING_PAYMENT',
    payDeadlineAt: '2026-12-02T02:00:00Z', exceptions: ['PAYMENT_OVERDUE'] },
  { ...base, id: '52', orderNo: 'PF-2026-0052', institutionId: '9', institutionName: '桥边猫舍', customerName: '周予',
    petName: '墨点', checkIn: '2026-12-08', checkOut: '2026-12-12', totalAmount: '320.00', status: 'CONFIRMED',
    paidAt: '2026-12-03T02:00:00Z', exceptions: ['CHECK_IN_OVERDUE'] },
  { ...base, id: '53', orderNo: 'PF-2026-0053', institutionId: '9', institutionName: '桥边猫舍', customerName: '周予',
    petName: '墨点', checkIn: '2026-12-20', checkOut: '2026-12-24', totalAmount: '320.00', status: 'CONFIRMED',
    paidAt: '2026-12-05T02:00:00Z', exceptions: [] },
  { ...base, id: '54', orderNo: 'PF-2026-0054', institutionId: '7', institutionName: '南山猫舍', customerName: '林小满',
    petName: '年糕', checkIn: '2026-12-04', checkOut: '2026-12-07', totalAmount: '240.00', status: 'CHECKED_IN',
    paidAt: '2026-12-01T03:00:00Z', checkedInAt: '2026-12-04T06:00:00Z', exceptions: ['CHECK_OUT_OVERDUE'] },
]

async function mockOrders(page, options = {}) {
  const state = { items: roster(), calls: [], failNext: Boolean(options.failFirst) }
  await page.addInitScript(() => {
    sessionStorage.setItem('paw-neighbors.session', JSON.stringify({ token: 'orders-test', expiresAt: Date.now() + 120_000 }))
  })
  await page.route('**/api/v1/**', (route) => {
    const request = route.request()
    const url = new URL(request.url())
    const path = url.pathname.replace('/api/v1', '')
    const ok = (data) => route.fulfill({ json: { code: 'OK', data } })
    if (path === '/me') return ok({ id: '1', role: 'ADMIN', siteOwner: true, nickname: '平台管理员' })
    if (path.endsWith('/unread-count')) return ok({ count: 0 })
    const detailMatch = path.match(/^\/admin\/orders\/(\d+)$/)
    if (detailMatch && request.method() === 'GET') {
      const order = state.items.find((item) => item.id === detailMatch[1])
      return order ? ok({
        order,
        pet: { id: 'p1', name: order.petName, species: 'CAT' },
        cancellationRule: { version: 1, beforeCheckInRatio: 0.5, afterCheckInRatio: 0 },
        timeline: [{ fromStatus: 'CONFIRMED', toStatus: order.status, actorType: 'SYSTEM', reasonCode: 'PAID',
          reason: '模拟钱包支付', createdAt: '2026-12-02T02:00:00Z' }],
        careSnapshot: null,
      }) : route.fulfill({ status: 404, json: { code: 'NOT_FOUND', message: '订单不存在' } })
    }
    if (path === '/admin/orders' && request.method() === 'GET') {
      if (state.failNext) {
        state.failNext = false
        return route.fulfill({ status: 503, json: { code: 'UNAVAILABLE', message: '服务暂时不可用。' } })
      }
      const params = url.searchParams
      state.calls.push(Object.fromEntries(params))
      const orderNo = params.get('orderNo') || ''
      const institutionId = params.get('institutionId') || ''
      const status = params.get('status') || ''
      const exception = params.get('exception') || ''
      const filtered = state.items.filter((item) => (!orderNo || item.orderNo.includes(orderNo))
        && (!institutionId || item.institutionId === institutionId)
        && (!status || item.status === status)
        && (!exception || item.exceptions.includes(exception)))
      const number = Number(params.get('page') || 1)
      return ok({ items: filtered, page: number, pageSize: 20, total: filtered.length })
    }
    return ok(null)
  })
  return state
}

test('lists platform orders with hierarchy, exception chips and count', async ({ page }, testInfo) => {
  const state = await mockOrders(page)
  await page.setViewportSize({ width: 1440, height: 960 })
  await page.goto('/admin/orders')
  await expect(page.getByRole('heading', { name: '平台订单' })).toBeVisible()
  await expect(page.locator('.admin-order-card')).toHaveCount(4)
  await expect(page.locator('.admin-total')).toContainText('共 4 笔')
  const first = page.locator('.admin-order-card').first()
  await expect(first).toContainText('南山猫舍')
  await expect(first).toContainText('年糕')
  await expect(first).toContainText('PF-2026-0051')
  await expect(first.getByRole('link')).toHaveCount(1)
  await expect(first.getByRole('link')).toContainText('处理异常')
  await page.screenshot({ path: testInfo.outputPath('admin-orders-desktop.png'), fullPage: true })

  await page.getByRole('button', { name: '支付逾期', exact: true }).click()
  await expect(page).toHaveURL(/exception=PAYMENT_OVERDUE/)
  await expect(page.locator('.admin-order-card')).toHaveCount(1)
  await expect(page.getByRole('button', { name: '支付逾期', exact: true })).toHaveAttribute('aria-pressed', 'true')
  expect(state.calls.at(-1)).toMatchObject({ exception: 'PAYMENT_OVERDUE', page: '1' })

  await page.getByRole('button', { name: '全部订单', exact: true }).click()
  await expect(page.locator('.admin-order-card')).toHaveCount(4)
})

test('filters by order number and recovers from an empty result', async ({ page }) => {
  await mockOrders(page)
  await page.goto('/admin/orders')
  await page.getByLabel('订单号', { exact: true }).fill('PF-2026-0053')
  await page.getByRole('button', { name: '筛选订单' }).click()
  await expect(page.locator('.admin-order-card')).toHaveCount(1)
  await expect(page.locator('.admin-order-card')).toContainText('PF-2026-0053')

  await page.getByLabel('订单号', { exact: true }).fill('NO-SUCH-ORDER')
  await page.getByRole('button', { name: '筛选订单' }).click()
  await expect(page.getByText('没有匹配的订单')).toBeVisible()
  await page.locator('.admin-state').getByRole('link', { name: '清空筛选' }).click()
  await expect(page.locator('.admin-order-card')).toHaveCount(4)
})

test('shows an error state and recovers on retry', async ({ page }) => {
  const state = await mockOrders(page)
  await page.goto('/admin/orders')
  await expect(page.locator('.admin-order-card')).toHaveCount(4)
  state.failNext = true
  await page.getByRole('button', { name: '刷新', exact: true }).click()
  await expect(page.getByText('订单列表读取失败')).toBeVisible()
  await page.getByRole('button', { name: '重新加载' }).click()
  await expect(page.locator('.admin-order-card')).toHaveCount(4)
})

test('shows an order hero with status, exception and amount on the admin detail page', async ({ page }, testInfo) => {
  await mockOrders(page)
  await page.goto('/admin/orders/51')
  const hero = page.locator('.admin-order-hero')
  await expect(hero).toBeVisible()
  await expect(hero.getByRole('heading', { name: '南山猫舍' })).toBeVisible()
  await expect(hero).toContainText('待支付')
  await expect(hero).toContainText('支付逾期')
  await expect(hero).toContainText('320.00')
  await expect(hero).toContainText('2026-12-01 至 2026-12-05 · 4 晚')
  await expect(page.getByRole('link', { name: '返回平台订单' })).toBeVisible()
  await page.screenshot({ path: testInfo.outputPath('admin-order-detail.png'), fullPage: true })
  await expect(page.getByRole('button', { name: '关闭逾期订单' })).toBeVisible()
})

test('keeps the platform order list usable on a phone viewport', async ({ page }, testInfo) => {
  await mockOrders(page)
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/admin/orders')
  await expect(page.locator('.admin-order-card')).toHaveCount(4)
  await page.screenshot({ path: testInfo.outputPath('admin-orders-mobile.png'), fullPage: true })
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
  expect(overflow).toBeLessThanOrEqual(0)
})
