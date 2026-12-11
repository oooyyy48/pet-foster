import { expect, test } from '@playwright/test'

const roster = () => [
  { id: '11', phone: '13900000001', nickname: '林小满', email: 'lin@example.com', role: 'CUSTOMER', status: 'ACTIVE',
    createdAt: '2026-11-01T02:00:00Z', lastLoginAt: '2026-12-09T08:00:00Z' },
  { id: '12', phone: '13900000002', nickname: '南山猫舍', email: '', role: 'INSTITUTION', status: 'DISABLED',
    createdAt: '2026-10-20T02:00:00Z', lastLoginAt: null },
  { id: '13', phone: '13900000003', nickname: '值班管理员', email: 'ops@example.com', role: 'ADMIN', status: 'ACTIVE',
    createdAt: '2026-09-12T02:00:00Z', lastLoginAt: '2026-12-08T02:00:00Z' },
  { id: '1', phone: '13900000009', nickname: '站点所有者', email: 'owner@example.com', role: 'ADMIN', status: 'ACTIVE',
    createdAt: '2026-08-01T02:00:00Z', lastLoginAt: '2026-12-10T01:00:00Z' },
]

async function mockAccounts(page, options = {}) {
  const state = {
    items: roster(),
    calls: [],
    statusBodies: [],
    created: null,
    permission: null,
    failNext: Boolean(options.failFirst),
  }
  await page.addInitScript(() => {
    sessionStorage.setItem('paw-neighbors.session', JSON.stringify({ token: 'accounts-test', expiresAt: Date.now() + 120_000 }))
  })
  await page.route('**/api/v1/**', (route) => {
    const request = route.request()
    const url = new URL(request.url())
    const path = url.pathname.replace('/api/v1', '')
    const method = request.method()
    const ok = (data, status = 200) => route.fulfill({ status, json: { code: 'OK', data } })
    if (path === '/me') return ok({ id: '1', role: 'ADMIN', siteOwner: options.siteOwner ?? true, nickname: '站点所有者' })
    if (path.endsWith('/unread-count')) return ok({ count: 0 })
    if (path === '/admin/accounts' && method === 'GET') {
      if (state.failNext) {
        state.failNext = false
        return route.fulfill({ status: 503, json: { code: 'UNAVAILABLE', message: '服务暂时不可用。' } })
      }
      const params = url.searchParams
      state.calls.push(Object.fromEntries(params))
      const keyword = params.get('keyword') || ''
      const role = params.get('role') || ''
      const status = params.get('status') || ''
      const filtered = state.items.filter((item) => (!keyword || item.phone.includes(keyword) || (item.nickname || '').includes(keyword))
        && (!role || item.role === role) && (!status || item.status === status))
      const number = Number(params.get('page') || 1)
      const pageSize = 20
      return ok({ items: filtered.slice((number - 1) * pageSize, number * pageSize), page: number, pageSize, total: filtered.length })
    }
    const statusMatch = path.match(/^\/admin\/accounts\/([^/]+)\/status$/)
    if (statusMatch && method === 'PATCH') {
      const body = request.postDataJSON()
      state.statusBodies.push({ id: statusMatch[1], ...body })
      const item = state.items.find((entry) => entry.id === statusMatch[1])
      if (item) item.status = body.status
      return ok(body.status)
    }
    if (path === '/admin/accounts/administrators' && method === 'POST') {
      state.created = request.postDataJSON()
      state.items.push({ id: '99', phone: state.created.phone, nickname: state.created.nickname, role: 'ADMIN', status: 'ACTIVE',
        createdAt: '2026-12-10T02:00:00Z', lastLoginAt: null })
      return ok({ id: '99' })
    }
    if (path.includes('/operation-permissions/') && method === 'PATCH') {
      state.permission = { path, body: request.postDataJSON() }
      return ok(null)
    }
    return ok(null)
  })
  return state
}

test('lists accounts with filters, count and expandable detail', async ({ page }, testInfo) => {
  const state = await mockAccounts(page)
  await page.setViewportSize({ width: 1440, height: 960 })
  await page.goto('/admin/accounts')
  await expect(page.getByRole('heading', { name: '账号管理' })).toBeVisible()
  await expect(page.locator('.account-card')).toHaveCount(4)
  await expect(page.getByText('共 4 个账号')).toBeVisible()
  await page.screenshot({ path: testInfo.outputPath('accounts-desktop.png'), fullPage: true })

  await page.getByRole('button', { name: '已停用', exact: true }).click()
  await expect(page).toHaveURL(/status=DISABLED/)
  await expect(page.locator('.account-card')).toHaveCount(1)
  await expect(page.locator('.account-card')).toContainText('南山猫舍')

  await page.getByRole('button', { name: '全部账号' }).click()
  await expect(page.locator('.account-card')).toHaveCount(4)
  await page.getByLabel('手机号或昵称').fill('13900000001')
  await page.getByRole('button', { name: '筛选账号' }).click()
  await expect(page.locator('.account-card')).toHaveCount(1)
  expect(state.calls.at(-1)).toMatchObject({ keyword: '13900000001', page: '1' })

  const toggle = page.locator('.detail-toggle')
  await expect(toggle).toHaveAttribute('aria-expanded', 'false')
  await toggle.click()
  await expect(toggle).toHaveAttribute('aria-expanded', 'true')
  await expect(page.locator('.account-facts')).toContainText('lin@example.com')
  await expect(toggle).toContainText('收起')
  await page.waitForTimeout(400)
  await page.screenshot({ path: testInfo.outputPath('accounts-expanded.png'), fullPage: true })
})

test('slides the status indicator between filters and highlights disabled accounts in red', async ({ page }, testInfo) => {
  await mockAccounts(page)
  await page.goto('/admin/accounts')
  const filters = page.getByRole('group', { name: '账号状态' })
  const indicator = filters.locator('.status-tab-indicator')
  const all = filters.getByRole('button', { name: '全部账号' })
  const active = filters.getByRole('button', { name: '已启用' })
  const disabled = filters.getByRole('button', { name: '已停用' })
  const matchIndicator = async (button) => {
    await expect(button).toHaveAttribute('aria-pressed', 'true')
    await expect.poll(async () => {
      const [pill, tab] = await Promise.all([indicator.boundingBox(), button.boundingBox()])
      return Math.max(Math.abs(pill.x - tab.x), Math.abs(pill.width - tab.width))
    }).toBeLessThan(1)
  }

  await matchIndicator(all)
  await indicator.evaluate((element) => {
    element.addEventListener('transitionrun', (event) => {
      if (event.propertyName === 'transform') element.dataset.slid = 'true'
    }, { once: true })
  })
  await active.focus()
  await active.press('Enter')
  await expect(page).toHaveURL(/status=ACTIVE/)
  await expect(indicator).toHaveAttribute('data-slid', 'true')
  await matchIndicator(active)

  await disabled.click()
  await matchIndicator(disabled)
  const disabledPill = page.locator('.status-pill[data-status="DISABLED"]')
  await expect(disabled).toHaveCSS('color', 'rgb(145, 47, 38)')
  await expect(disabledPill).toHaveCSS('color', 'rgb(145, 47, 38)')
  await expect(disabledPill).toHaveCSS('background-color', 'rgb(252, 238, 233)')
  await page.screenshot({ path: testInfo.outputPath('accounts-disabled-filter.png') })

  await page.goBack()
  await matchIndicator(active)
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await expect(indicator).toHaveCSS('transition-duration', '0s')
  await all.click()
  await matchIndicator(all)
})

test('confirms a status change in a dialog with a reason and reports success', async ({ page }, testInfo) => {
  const state = await mockAccounts(page)
  await page.goto('/admin/accounts?keyword=13900000001')
  const row = page.locator('.account-card')
  await expect(row).toHaveCount(1)
  await row.getByRole('button', { name: '停用', exact: true }).click()

  const dialog = page.getByRole('dialog')
  await expect(dialog).toBeVisible()
  await expect(dialog.getByRole('heading', { name: '停用账号' })).toBeVisible()
  await page.screenshot({ path: testInfo.outputPath('accounts-dialog.png') })
  await dialog.getByRole('button', { name: '确认停用' }).click()
  await expect(dialog.getByRole('alert')).toContainText('请填写账号状态变更原因。')

  await dialog.getByLabel('变更原因').fill('账号存在异常登录')
  await dialog.getByRole('button', { name: '确认停用' }).click()
  await expect(page.getByText('账号已停用。')).toBeVisible()
  expect(state.statusBodies[0]).toEqual({ id: '11', status: 'DISABLED', reason: '账号存在异常登录' })
  await expect(row.locator('.status-pill')).toHaveText('已停用')
})

test('shows empty and error states and recovers from both', async ({ page }) => {
  const state = await mockAccounts(page)
  await page.goto('/admin/accounts')
  await page.getByLabel('手机号或昵称').fill('不存在的账号')
  await page.getByRole('button', { name: '筛选账号' }).click()
  await expect(page.getByText('暂无匹配账号')).toBeVisible()
  await page.locator('.accounts-state').getByRole('button', { name: '清除筛选' }).click()
  await expect(page.locator('.account-card')).toHaveCount(4)

  state.failNext = true
  await page.getByRole('button', { name: '刷新', exact: true }).click()
  await expect(page.getByText('账号列表读取失败')).toBeVisible()
  await page.getByRole('button', { name: '重新加载' }).click()
  await expect(page.locator('.account-card')).toHaveCount(4)
})

test('creates an administrator from the inline panel', async ({ page }) => {
  const state = await mockAccounts(page)
  await page.goto('/admin/accounts')
  await page.getByRole('button', { name: '创建管理员' }).click()
  const panel = page.locator('#create-admin-panel')
  await expect(panel).toBeVisible()
  await panel.getByLabel('手机号', { exact: true }).fill('13900000123')
  await panel.getByLabel('昵称（选填）').fill('夜班管理员')
  await panel.getByLabel('密码').fill('StrongPass-123')
  await panel.getByLabel('创建原因').fill('新增值班管理员')
  await panel.getByRole('button', { name: '创建账号' }).click()
  await expect(page.getByText('管理员账号已创建。')).toBeVisible()
  expect(state.created).toMatchObject({ phone: '13900000123', nickname: '夜班管理员', reason: '新增值班管理员' })
})

test('grants an operation permission from the dialog', async ({ page }) => {
  const state = await mockAccounts(page)
  await page.goto('/admin/accounts?keyword=13900000003')
  await page.getByRole('button', { name: '审批权限' }).click()
  const dialog = page.getByRole('dialog')
  await expect(dialog.getByRole('heading', { name: '审批权限' })).toBeVisible()
  await dialog.getByLabel('权限').selectOption('REFUND_REVIEW')
  await dialog.getByLabel('变更').selectOption('false')
  await dialog.getByLabel('原因').fill('轮岗结束收回退款审核')
  await dialog.getByRole('button', { name: '保存权限' }).click()
  await expect(page.getByText('审批权限已更新。')).toBeVisible()
  expect(state.permission.path).toContain('/13/operation-permissions/REFUND_REVIEW')
  expect(state.permission.body).toEqual({ enabled: false, reason: '轮岗结束收回退款审核' })
})

test('stays readable and expandable on a phone viewport', async ({ page }, testInfo) => {
  await mockAccounts(page)
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/admin/accounts')
  await expect(page.locator('.account-card')).toHaveCount(4)
  await page.screenshot({ path: testInfo.outputPath('accounts-mobile.png'), fullPage: true })
  const overflow = () => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
  expect(await overflow()).toBeLessThanOrEqual(0)
  await page.locator('.detail-toggle').first().click()
  await expect(page.locator('.detail-toggle').first()).toHaveAttribute('aria-expanded', 'true')
  await page.waitForTimeout(400)
  await page.screenshot({ path: testInfo.outputPath('accounts-mobile-expanded.png'), fullPage: true })
  expect(await overflow()).toBeLessThanOrEqual(0)
})
