import { execFileSync } from 'node:child_process'
import { randomInt, randomUUID } from 'node:crypto'
import { readFile } from 'node:fs/promises'
import { expect, test } from '@playwright/test'

const admin = { phone: process.env.E2E_ADMIN_PHONE, password: process.env.E2E_ADMIN_PASSWORD }
const password = 'Stage5-Test-' + randomUUID()
const account = () => ({ phone: '139' + String(randomInt(100000000)).padStart(8, '0'), password })
const day = (offset) => new Date(Date.now() + (24 * offset + 8) * 3600000).toISOString().slice(0, 10)
const sha = (date, hours) => date + ' ' + hours
const png = { name: 'proof.png', mimeType: 'image/png',
  buffer: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/ZH8AAAAASUVORK5CYII=', 'base64') }
const dbPort = process.env.E2E_STAGE5_DB_PORT
const setSql = (sql) => execFileSync('mysql', ['--no-defaults', '-h127.0.0.1', '-P' + dbPort, '-uroot', 'pet_foster', '-e', sql])
async function call(request, method, path, token, data, status = 200) {
  const response = await request.fetch('/api/v1' + path, { method, data, headers: token ? { Authorization: 'Bearer ' + token } : {} })
  expect(response.status(), method + ' ' + path).toBe(status)
  return (await response.json()).data
}

async function login(page, credentials, role) {
  await page.goto('/login?role=' + role)
  await page.getByLabel('手机号').fill(credentials.phone)
  await page.getByLabel('密码', { exact: true }).fill(credentials.password)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page).not.toHaveURL(/\/login/)
}

test('operational reports, account state, version conflicts and overdue order actions', async ({ browser, request }, info) => {
  test.skip(process.env.E2E_REAL_API !== '1' || !dbPort, 'Requires an isolated MySQL instance and E2E_STAGE5_DB_PORT')
  test.setTimeout(120000)
  expect(Number(dbPort)).toBeGreaterThan(3306)
  const owner = account()
  const otherOwner = account()
  const customer = account()
  const otherCustomer = account()
  const [ownerToken, otherOwnerToken, customerToken, otherCustomerToken] = await Promise.all(
    [[owner, 'INSTITUTION'], [otherOwner, 'INSTITUTION'], [customer, 'CUSTOMER'], [otherCustomer, 'CUSTOMER']].map(async ([identity, role]) => {
      await call(request, 'POST', '/auth/register', null, { ...identity, role }, 201)
      return (await call(request, 'POST', '/auth/login', null, identity)).accessToken
    }),
  )
  const adminToken = (await call(request, 'POST', '/auth/login', null, admin)).accessToken
  const originalSettings = await call(request, 'GET', '/admin/settings', adminToken)
  async function facility(token, name) {
    const upload = await request.post('/api/v1/media', { headers: { Authorization: 'Bearer ' + token }, multipart: { file: png, purpose: 'INSTITUTION_DOCUMENT' } })
    expect(upload.status()).toBe(201)
    const draft = await call(request, 'POST', '/institution/review-submissions', token, {
      profile: { name, description: '阶段五测试机构', cityCode: '310101', address: '联调路', longitude: '121.47', latitude: '31.23',
        coordinateSystem: 'GCJ02', timeZone: 'Asia/Shanghai', contactName: '联调机构', contactPhone: '13900000000', openingHours: { MON: '09:00-18:00' } },
      documents: [{ fileId: (await upload.json()).data.id, documentType: 'BUSINESS_LICENSE' }],
    }, 201)
    await call(request, 'PATCH', '/admin/institutions/reviews/' + draft.id, adminToken, { decision: 'APPROVED', note: '联调批准' })
    const service = await call(request, 'POST', '/institution/services', token, {
      name, petSpecies: 'CAT', nightlyPrice: '40.00', defaultCapacity: 25, description: '联调套餐',
    }, 201)
    const path = '/institution/services/' + service.id
    await call(request, 'PUT', path + '/capacity-days', token, { checkIn: day(1), checkOut: day(5) })
    await call(request, 'PATCH', path + '/status', token, { status: 'ACTIVE' })
    return service
  }
  const service = await facility(ownerToken, '报表联调机构')
  const otherService = await facility(otherOwnerToken, '其他机构')
  const pet = await call(request, 'POST', '/pets', customerToken, { name: '小白', species: 'CAT' }, 201)
  const otherPet = await call(request, 'POST', '/pets', otherCustomerToken, { name: '小黑', species: 'CAT' }, 201)
  const different = await call(request, 'GET', '/me', otherCustomerToken)
  await call(request, 'POST', '/wallet/demo-topups', customerToken, { requestId: randomUUID(), amount: '300.00' })
  const order = (svc = service, animal = pet, token = customerToken, offset = 1) => call(request, 'POST', '/orders', token, {
    requestId: randomUUID(), serviceId: svc.id, petId: animal.id, checkIn: day(offset), checkOut: day(offset + 1),
  }, 201)
  const accept = (id) => call(request, 'POST', '/institution/orders/' + id + '/accept', ownerToken)
  const pay = (id) => call(request, 'POST', '/orders/' + id + '/payments/wallet', customerToken)
  const cross = await order()
  await accept(cross.id)
  await pay(cross.id)
  const refund = await call(request, 'POST', '/orders/' + cross.id + '/refund-requests', customerToken, { requestId: randomUUID(), reason: '跨日联调' }, 201)
  await call(request, 'PATCH', '/admin/refunds/' + refund.id, adminToken, { decision: 'APPROVED', approvedAmount: '20.00', note: '退款联调' })
  await order(otherService, otherPet, otherCustomerToken)
  const unpaid = await order()
  const latePayment = await order()
  await accept(latePayment.id)
  const noShow = await order()
  await accept(noShow.id)
  await pay(noShow.id)
  const lateLeave = await order()
  await accept(lateLeave.id)
  await pay(lateLeave.id)
  const beforeRule = await call(request, 'GET', '/admin/orders/' + noShow.id, adminToken)
  const oldDeadline = beforeRule.order.payDeadlineAt
  const updates = [unpaid, latePayment, noShow, lateLeave, cross]
  for (const entry of updates) expect(entry.id).toMatch(/^\d+$/)
  setSql([
    "UPDATE wallet_ledger SET created_at='" + sha(day(-3), '15:59:59.500') + "' WHERE order_id=" + cross.id + " AND business_type='ORDER_PAYMENT'",
    "UPDATE wallet_ledger SET created_at='" + sha(day(-3), '16:00:00') + "' WHERE order_id=" + cross.id + " AND business_type='ORDER_REFUND'",
    "UPDATE foster_order SET pay_deadline_at=UTC_TIMESTAMP(3)-INTERVAL 1 MINUTE WHERE id=" + latePayment.id,
    "UPDATE foster_order SET check_in_date='" + day(-3) + "',check_out_date='" + day(-2) + "' WHERE id IN (" + unpaid.id + ',' + noShow.id + ',' + lateLeave.id + ')',
    "UPDATE foster_order SET status='CHECKED_IN',checked_in_at=paid_at WHERE id=" + lateLeave.id,
  ].join('; '))

  const contexts = await Promise.all([browser.newContext(), browser.newContext(), browser.newContext({ viewport: { width: 390, height: 844 } })])
  try {
    const [adminPage, ownerPage, customerPage] = await Promise.all(contexts.map((context) => context.newPage()))
    await Promise.all([login(adminPage, admin, 'ADMIN'), login(ownerPage, owner, 'INSTITUTION'), login(customerPage, customer, 'CUSTOMER')])
    await expect(ownerPage.getByRole('heading', { name: '今日履约', exact: true })).toBeVisible()
    await expect(adminPage.getByRole('heading', { name: '平台概览' })).toBeVisible()
    await ownerPage.getByRole('button', { name: '寄养运营', exact: true }).click()
    await ownerPage.getByRole('link', { name: '机构客户' }).click()
    await ownerPage.getByRole('link', { name: customer.phone }).click()
    await expect(ownerPage.getByRole('heading', { name: '客户历史订单' })).toBeVisible()
    await expect(ownerPage.locator('.records > li')).toHaveCount(5)
    await call(request, 'GET', '/institution/customers/' + different.id, ownerToken, undefined, 404)

    await ownerPage.goto('/institution/reports')
    await ownerPage.getByLabel('开始日期').fill(day(-3))
    await ownerPage.getByLabel('结束日期').fill(day(-2))
    await ownerPage.getByRole('button', { name: '查看区间' }).click()
    await expect(ownerPage).toHaveURL(new RegExp('from=' + day(-3) + '&to=' + day(-2)))
    const reportTable = ownerPage.getByRole('table', { name: '按自然日统计' })
    await expect(reportTable.getByRole('row').nth(1)).toContainText('¥40.00')
    await expect(reportTable.getByRole('row').nth(2).getByRole('cell').last()).toHaveText('−¥20.00')
    await ownerPage.getByRole('button', { name: '模拟账务趋势' }).click()
    await expect(ownerPage.getByRole('img', { name: /模拟账务趋势/ }).locator('canvas')).toBeVisible()
    const [download] = await Promise.all([ownerPage.waitForEvent('download'), ownerPage.getByRole('button', { name: '下载 CSV' }).click()])
    expect(download.suggestedFilename()).toBe('orders-' + day(-3) + '-' + day(-2) + '.csv')
    const csv = await readFile(await download.path(), 'utf8')
    expect(csv).toContain('"' + day(-3) + '","Asia/Shanghai","CNY","SIMULATED_WALLET",0,0,1,0,40.00,0.00,40.00,0.00')
    expect(csv).toContain('"' + day(-2) + '","Asia/Shanghai","CNY","SIMULATED_WALLET",0,0,0,1,0.00,20.00,-20.00,0.00')
    if (process.env.E2E_STAGE5_SCREENSHOTS) await ownerPage.screenshot({ path: info.outputPath('report-desktop.png'), fullPage: true })
    const other = await call(request, 'GET', '/institution/reports/orders?from=' + day(-3) + '&to=' + day(-2), otherOwnerToken)
    expect(other.totals.netAmount).toBe('0.00')

    await adminPage.goto('/admin/settings')
    const timeout = adminPage.locator('section').filter({ has: adminPage.getByRole('heading', { name: '支付期限', exact: true }) })
    const settings = await call(request, 'GET', '/admin/settings', adminToken)
    const old = settings.find((item) => item.key === 'ORDER_PAYMENT_TIMEOUT_MINUTES')
    await timeout.getByLabel('分钟').fill('92')
    await timeout.getByLabel('变更原因').fill('保留当前编辑')
    const timeoutPath = '/admin/settings/ORDER_PAYMENT_TIMEOUT_MINUTES'
    await call(request, 'PUT', timeoutPath, adminToken, { value: 91, version: old.version, reason: '另一管理会话' })
    await timeout.getByRole('button', { name: '保存支付期限' }).click()
    await expect(timeout.getByText(/请核对服务器版本/)).toBeVisible()
    await expect(timeout.getByLabel('分钟')).toHaveValue('92')
    await expect(timeout.getByRole('button', { name: '保存支付期限' })).toBeDisabled()
    await timeout.getByRole('checkbox').check()
    await timeout.getByRole('button', { name: '保存支付期限' }).click()
    await expect(timeout.getByText('平台参数已保存。')).toBeVisible()
    const rule = adminPage.locator('section').filter({ has: adminPage.getByRole('heading', { name: '默认退款规则' }) })
    await rule.getByLabel('入住前退款比例').fill('0.75')
    await rule.getByLabel('变更原因').fill('调整新单退款比例')
    await rule.getByRole('button', { name: '保存默认退款规则' }).click()
    await expect(rule.getByText('平台参数已保存。')).toBeVisible()
    const fresh = await order(service, pet, customerToken, 2)
    const accepted = await accept(fresh.id)
    expect(Date.parse(accepted.payDeadlineAt) - Date.now()).toBeGreaterThan(91 * 60000)
    const detail = await call(request, 'GET', '/admin/orders/' + fresh.id, adminToken)
    expect(detail.cancellationRule.beforeCheckInRatio).toBe(.75)
    const retained = await call(request, 'GET', '/admin/orders/' + noShow.id, adminToken)
    expect(retained.cancellationRule).toEqual(beforeRule.cancellationRule)
    expect(retained.order.payDeadlineAt).toBe(oldDeadline)
    for (const title of ['单次模拟充值上限', '附件上传限制']) {
      const section = adminPage.locator('section').filter({ has: adminPage.getByRole('heading', { name: title }) })
      await section.locator('input[type="number"]').first().fill(title === '附件上传限制' ? '2000000' : '999')
      await section.getByLabel('变更原因').fill('联调更新')
      await section.getByRole('button', { name: '保存' + title }).click()
      await expect(section.getByText('平台参数已保存。')).toBeVisible()
    }

    async function resolve(item, exception, label, status) {
      const filter = '/admin/orders?institutionId=' + service.institutionId + '&exception=' + exception
      await adminPage.goto(filter)
      await adminPage.getByRole('link', { name: service.name, exact: true }).filter({ hasText: service.name }).first().waitFor()
      await adminPage.locator('li').filter({ hasText: item.orderNo }).getByRole('link').click()
      await adminPage.getByRole('button', { name: label, exact: true }).click()
      await adminPage.getByLabel('处置原因').fill('阶段五联调处置')
      await adminPage.getByRole('button', { name: '确认' + label }).click()
      await expect(adminPage.locator('.order-summary .order-status')).toHaveText(status)
      if (label === '发起退款审核') await expect(adminPage.getByRole('link', { name: '查看退款申请' })).toBeVisible()
      await adminPage.getByRole('link', { name: '返回平台订单' }).click()
      await expect(adminPage.locator('li').filter({ hasText: item.orderNo })).toHaveCount(0)
    }
    await resolve(latePayment, 'PAYMENT_OVERDUE', '关闭逾期订单', '已取消')
    await resolve(unpaid, 'CHECK_IN_OVERDUE', '关闭逾期订单', '已取消')
    await resolve(noShow, 'CHECK_IN_OVERDUE', '发起退款审核', '退款审核中')
    await resolve(lateLeave, 'CHECK_OUT_OVERDUE', '登记实际离店', '已完成')

    await adminPage.goto('/admin/accounts')
    await adminPage.getByLabel('手机号或昵称').fill(customer.phone)
    await adminPage.getByRole('button', { name: '筛选账号' }).click()
    await adminPage.getByRole('button', { name: '停用', exact: true }).click()
    await adminPage.getByLabel('变更原因').fill('验证既有会话失效')
    await adminPage.getByRole('button', { name: '确认停用' }).click()
    await expect(adminPage.getByText('账号已停用。')).toBeVisible()
    await customerPage.getByRole('button', { name: /的账户菜单/ }).click()
    await customerPage.getByRole('navigation', { name: '账户菜单' }).getByRole('link', { name: '钱包', exact: true }).click()
    await expect(customerPage.getByText('会话已失效，请重新登录。')).toBeVisible()
    await adminPage.getByRole('button', { name: '启用', exact: true }).click()
    await adminPage.getByLabel('变更原因').fill('联调恢复账号')
    await adminPage.getByRole('button', { name: '确认启用' }).click()
    await expect(adminPage.getByText('账号已启用。')).toBeVisible()
  } finally {
    await Promise.all(contexts.map((context) => context.close()))
    const latest = await call(request, 'GET', '/admin/settings', adminToken)
    for (const item of latest) {
      const original = originalSettings.find(({ key }) => key === item.key)
      if (JSON.stringify(item.value) !== JSON.stringify(original.value)) {
        await call(request, 'PUT', '/admin/settings/' + item.key, adminToken, {
          version: item.version, value: original.value, reason: '联调结束恢复测试参数',
        })
      }
    }
  }
})
