import { expect, test } from '@playwright/test'

const manager = {
  id: '1', nickname: '机构负责人', role: 'INSTITUTION', institutionRole: 'MANAGER',
  permissions: ['FULFILLMENT', 'MANAGE_INSTITUTION', 'MANAGE_STAFF'],
}
const ago = days => new Date(Date.now() - days * 86_400_000).toISOString()
const day = offset => new Date(Date.now() + offset * 86_400_000).toISOString().slice(0, 10)
const people = [
  { id: '7', nickname: '周一一', phone: '13800000007', orders: 4, lastOrderAt: ago(0), firstOrderAt: ago(200),
    activeOrders: 2, pendingOrders: 1, inCareOrders: 1, completedOrders: 2, completedAmount: '1280.00', pets: ['团子', '可乐'] },
  { id: '8', nickname: '林夏', phone: '13900000008', orders: 1, lastOrderAt: ago(3), firstOrderAt: ago(3),
    activeOrders: 1, pendingOrders: 0, inCareOrders: 0, completedOrders: 0, completedAmount: '0.00', pets: ['豆包'] },
  { id: '9', nickname: null, phone: '13700000009', orders: 2, lastOrderAt: ago(40), firstOrderAt: ago(90),
    activeOrders: 0, pendingOrders: 0, inCareOrders: 0, completedOrders: 2, completedAmount: '360.00', pets: [] },
]
const order = (id, status, extra = {}) => ({
  id, orderNo: 'PF2026' + id, status, petName: '团子', serviceName: '猫咪标准间', checkIn: day(-1), checkOut: day(2),
  nights: 3, totalAmount: '240.00', timeZone: 'Asia/Shanghai', createdAt: ago(1), ...extra,
})
const history = [
  order('101', 'PENDING_CONFIRMATION', { confirmationDeadlineAt: new Date(Date.now() + 3_600_000).toISOString(), checkIn: day(3), checkOut: day(5) }),
  order('102', 'CHECKED_IN', { petName: '可乐', checkedInAt: ago(1) }),
  order('103', 'COMPLETED', { checkIn: day(-60), checkOut: day(-57) }),
  order('104', 'CANCELLED', { checkIn: day(-120), checkOut: day(-118) }),
]
const ok = (route, data) => route.fulfill({ status: 200, json: { code: 'OK', data } })
const page20 = items => ({ items, total: items.length, page: 1, pageSize: 20 })

async function session(page) {
  await page.addInitScript(() => {
    if (!sessionStorage.getItem('test.initialized')) {
      sessionStorage.setItem('test.initialized', '1')
      sessionStorage.setItem('paw-neighbors.session', JSON.stringify({ token: 'test', expiresAt: Date.now() + 120_000 }))
    }
  })
  const seen = []
  await page.route('**/api/v1/**', async (route) => {
    const url = new URL(route.request().url())
    const path = url.pathname.replace('/api/v1', '')
    seen.push(path + url.search)
    if (path === '/me') return ok(route, manager)
    if (path === '/institution/profile') return ok(route, { status: 'APPROVED', timeZone: 'Asia/Shanghai' })
    if (path.endsWith('/unread-count')) return ok(route, { count: 0 })
    if (path === '/institution/customers/summary') return ok(route, { customers: 3, followUp: 1, active: 2, returning: 2, inCare: 1 })
    if (path === '/institution/customers') {
      const keyword = url.searchParams.get('keyword') || ''
      const segment = url.searchParams.get('segment') || 'ALL'
      const rows = people.filter(row => !keyword || [row.nickname, row.phone, ...row.pets].some(text => text?.includes(keyword)))
        .filter(row => segment === 'ALL' || (segment === 'FOLLOW_UP' ? row.pendingOrders > 0
          : segment === 'ACTIVE' ? row.activeOrders > 0 : row.orders > 1))
      return ok(route, page20(rows))
    }
    if (path === '/institution/customers/7') return ok(route, people[0])
    if (path === '/institution/customers/7/orders') return ok(route, page20(history))
    return ok(route, null)
  })
  return seen
}

test('institution owner finds a customer, follows up their pending booking and reads the history', async ({ page }, testInfo) => {
  const seen = await session(page)
  await page.goto('/institution/customers')

  const tiles = page.getByRole('navigation', { name: '客户分组' })
  await expect(tiles.getByRole('link', { name: /全部客户\s*3/ })).toHaveAttribute('aria-current', 'page')
  await expect(tiles.getByRole('link', { name: /待确认\s*1/ })).toBeVisible()
  await expect(tiles.getByText('其中 1 只宠物在店')).toBeVisible()
  await expect(tiles.getByText('占全部客户 67%')).toBeVisible()

  const rows = page.locator('.cx-row')
  await expect(rows).toHaveCount(3)
  await expect(rows.first()).toContainText('1 笔待确认')
  await expect(rows.first()).toContainText('1 只在店')
  await expect(rows.first()).toContainText('¥1,280.00')
  await expect(rows.first()).toContainText('今天')
  await expect(rows.nth(1)).toContainText('1 笔进行中')
  await expect(rows.nth(2)).toContainText('宠物主人')
  await expect(rows.nth(2)).toContainText('回头客')
  if (process.env.E2E_CUSTOMER_SCREENSHOTS) await page.screenshot({ path: testInfo.outputPath('customers-desktop.png'), fullPage: true })

  // Search runs as the owner types and keeps the segment in the URL.
  const search = page.getByRole('searchbox', { name: '搜索客户' })
  await search.fill('豆包')
  await expect(page).toHaveURL(/keyword=%E8%B1%86%E5%8C%85/)
  await expect(rows).toHaveCount(1)
  await expect(rows.first()).toContainText('林夏')
  await expect(page.getByText('找到 1 位与「豆包」相关的客户')).toBeVisible()
  await search.fill('不存在的人')
  await expect(page.getByRole('heading', { name: '没有找到「不存在的人」' })).toBeVisible()
  await page.getByRole('button', { name: '清空搜索' }).first().click()
  await expect(page).toHaveURL(/\/institution\/customers$/)
  await expect(rows).toHaveCount(3)

  await tiles.getByRole('link', { name: /待确认/ }).click()
  await expect(page).toHaveURL(/segment=FOLLOW_UP/)
  await expect(rows).toHaveCount(1)
  expect(seen).toContain('/institution/customers?page=1&segment=FOLLOW_UP')

  await page.getByRole('link', { name: /13800000007/ }).click()
  await expect(page.getByRole('heading', { name: '周一一', level: 1 })).toBeVisible()
  await expect(page.getByRole('link', { name: '拨打' })).toHaveAttribute('href', 'tel:13800000007')
  const follow = page.getByRole('region', { name: '进行中的预约' })
  await expect(follow.getByRole('link', { name: '处理接单' })).toHaveAttribute('href', '/institution/orders/101#order-actions')
  await expect(follow.getByText(/请在 .+ 前接单/)).toBeVisible()
  await expect(follow.locator('li').first()).toContainText('团子 · 猫咪标准间')
  await expect(page.getByRole('heading', { name: '历史订单' })).toBeVisible()
  await expect(page.locator('.records > li')).toHaveCount(4)
  await expect(page.locator('.cx-stats')).toContainText('¥1,280.00')
  if (process.env.E2E_CUSTOMER_SCREENSHOTS) await page.screenshot({ path: testInfo.outputPath('customer-profile-desktop.png'), fullPage: true })

  await page.getByRole('navigation', { name: '位置' }).getByRole('link', { name: '机构客户' }).click()
  await expect(page).toHaveURL(/segment=FOLLOW_UP/)

  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/institution/customers/7')
  await expect(page.locator('.records > li')).toHaveCount(4)
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
  expect(overflow).toBeLessThanOrEqual(0)
  if (process.env.E2E_CUSTOMER_SCREENSHOTS) await page.screenshot({ path: testInfo.outputPath('customer-profile-mobile.png'), fullPage: true })
  await page.goto('/institution/customers')
  await expect(rows).toHaveCount(3)
  if (process.env.E2E_CUSTOMER_SCREENSHOTS) await page.screenshot({ path: testInfo.outputPath('customers-mobile.png'), fullPage: true })
})
