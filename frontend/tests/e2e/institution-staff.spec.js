import { expect, test } from '@playwright/test'

const manager = {
  id: '1', nickname: '机构负责人', role: 'INSTITUTION', institutionRole: 'MANAGER',
  permissions: ['FULFILLMENT', 'MANAGE_INSTITUTION', 'MANAGE_STAFF'],
}
const employee = {
  id: '2', nickname: '林小满', phone: '13912345678', role: 'INSTITUTION', institutionRole: 'STAFF',
  permissions: ['FULFILLMENT'],
}
const row = {
  id: employee.id, phone: employee.phone, nickname: employee.nickname, temporaryPasswordExpiresAt: null,
  storeDisabled: false, platformDisabled: false, lastLoginAt: '2026-12-10T11:00:00Z',
}
const password = 'example-temp-for-tests'
const expiry = '2099-01-01T10:00:00Z'
const ok = (route, data, status = 200) => route.fulfill({ status, json: { code: 'OK', data } })
const error = (route, status, code, message) => route.fulfill({ status, json: { code, message, data: null } })

async function session(page, identity, handle) {
  await page.addInitScript(() => {
    if (!sessionStorage.getItem('test.initialized')) {
      sessionStorage.setItem('test.initialized', '1')
      sessionStorage.setItem('paw-neighbors.session', JSON.stringify({ token: 'test', expiresAt: Date.now() + 120_000 }))
    }
  })
  await page.route('**/api/v1/**', async (route) => {
    const path = new URL(route.request().url()).pathname
    if (handle && await handle(route, path)) return
    if (path === '/api/v1/me') return ok(route, identity)
    if (path.endsWith('/institution/profile')) return ok(route, { status: 'APPROVED' })
    if (path.endsWith('/unread-count')) return ok(route, { count: 0 })
    if (path.endsWith('/institution/orders')) return ok(route, { items: [], total: 0, page: 1, pageSize: 20 })
    return ok(route, null)
  })
}

test('manager creates, stops, restores and resets an employee without persisting the one-time password', async ({ page }, testInfo) => {
  let staff = []
  await session(page, manager, async (route, path) => {
    const method = route.request().method()
    if (path === '/api/v1/institution/staff' && method === 'GET') {
      await ok(route, { items: staff, total: staff.length, page: 1, pageSize: 20 })
    } else if (path === '/api/v1/institution/staff' && method === 'POST') {
      const body = route.request().postDataJSON()
      if (body.phone !== row.phone) await error(route, 409, 'PHONE_ALREADY_REGISTERED', '手机号已注册')
      else {
        staff = [{ ...row, temporaryPasswordExpiresAt: expiry }]
        await ok(route, { staff: staff[0], temporaryPassword: password }, 201)
      }
    } else if (path.endsWith('/staff/2/status')) {
      staff[0] = { ...staff[0], storeDisabled: route.request().postDataJSON().disabled }
      await ok(route, staff[0])
    } else if (path.endsWith('/staff/2/password-reset')) {
      await ok(route, { staff: staff[0], temporaryPassword: password })
    } else return false
    return true
  })
  await page.goto('/institution/staff')
  await expect(page.getByRole('heading', { name: '暂无店员' })).toBeVisible()
  await page.getByRole('button', { name: '新增店员', exact: true }).click()
  await page.getByLabel('店员姓名').fill(row.nickname)
  await page.getByLabel('登录手机号').fill('13900000000')
  await page.getByRole('button', { name: '创建账号' }).click()
  await expect(page.getByRole('alert')).toHaveText('手机号已注册')
  await page.getByLabel('登录手机号').fill(row.phone)
  await page.getByRole('button', { name: '创建账号' }).click()
  const dialog = page.getByRole('dialog')
  await expect(dialog).toHaveAccessibleName('临时密码已生成')
  await expect(dialog.getByLabel('临时密码', { exact: true })).toHaveValue(password)
  await dialog.getByRole('button', { name: '完成' }).click()
  await expect(dialog).toHaveCount(0)
  await expect(page.getByText('待首次改密')).toBeVisible()
  await page.reload()
  const member = page.getByRole('button', { name: /林小满/ })
  await expect(member).toBeVisible()
  await expect(page.locator(`input[value="${password}"]`)).toHaveCount(0)
  await member.click()
  await page.screenshot({ path: testInfo.outputPath('staff-desktop.png'), animations: 'disabled' })
  await page.getByRole('button', { name: '停用店员' }).click()
  await dialog.getByRole('button', { name: '确认停用' }).click()
  await expect(page.getByText('门店停用', { exact: true })).toBeVisible()
  await expect(page.getByRole('button', { name: '重置密码' })).toBeDisabled()
  await page.getByRole('button', { name: '恢复店员' }).click()
  await dialog.getByRole('button', { name: '确认恢复' }).click()
  await expect(page.getByText('待首次改密')).toBeVisible()
  await page.getByRole('button', { name: '重置密码' }).click()
  await dialog.getByRole('button', { name: '确认重置' }).click()
  await expect(dialog).toHaveAccessibleName('临时密码已生成')
  await page.setViewportSize({ width: 390, height: 844 })
  await page.screenshot({ path: testInfo.outputPath('staff-receipt-mobile.png'), animations: 'disabled' })
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(390)
})

test('first login takes priority over a financial deep link and finishes with a fresh sign-in', async ({ page }, testInfo) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await session(page, { ...employee, permissions: [], mustChangePassword: true }, async (route, path) => {
    if (path !== '/api/v1/me/password') return false
    const body = route.request().postDataJSON()
    expect(body.newPassword).toBe(body.confirmPassword)
    await ok(route, null)
    return true
  })
  await page.goto('/institution/wallet')
  await expect(page).toHaveURL('/institution/my-account')
  await expect(page.getByRole('heading', { name: '设置新密码' })).toBeVisible()
  await page.screenshot({ path: testInfo.outputPath('staff-first-login-mobile.png'), animations: 'disabled' })
  await page.getByLabel('临时密码').fill(password)
  await page.getByLabel('新密码', { exact: true }).fill('a-long-password')
  await page.getByLabel('确认新密码').fill('not-the-same')
  await expect(page.getByRole('alert')).toHaveText('两次输入的新密码不一致。')
  await page.getByLabel('确认新密码').fill('a-long-password')
  await page.getByRole('button', { name: '保存并重新登录' }).click()
  await expect(page.getByText('密码已更新，请使用新密码登录。')).toBeVisible()
})

test('staff sees operational routes only and gets signed out after revocation', async ({ page }) => {
  let revoked = false
  await session(page, employee, async (route, path) => {
    if (!revoked || path !== '/api/v1/me') return false
    await error(route, 401, 'UNAUTHENTICATED', '请登录后重试')
    return true
  })
  await page.goto('/institution/orders')
  const nav = page.getByRole('navigation', { name: '工作区导航' })
  await expect(nav.getByRole('link', { name: '寄养预约' })).toBeVisible()
  await expect(nav.getByRole('link', { name: '账号安全' })).toBeVisible()
  await expect(nav.getByRole('button', { name: '报表与财务' })).toHaveCount(0)
  await expect(page.getByRole('button', { name: '通知' })).toBeVisible()
  await page.goto('/institution/staff')
  await expect(page).toHaveURL('/403')
  await page.goto('/institution/orders')
  await expect(nav.getByRole('link', { name: '寄养预约' })).toBeVisible()
  revoked = true
  await page.evaluate(() => window.dispatchEvent(new Event('focus')))
  await expect(page).toHaveURL(/\/login\?.*reason=expired/)
})
