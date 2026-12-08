import { randomInt, randomUUID } from 'node:crypto'
import { expect, test } from '@playwright/test'

const api = '/api/v1'
const adminAccount = { phone: process.env.E2E_ADMIN_PHONE, password: process.env.E2E_ADMIN_PASSWORD }
const password = 'Stage3-Test-' + randomUUID()
const phone = () => '139' + String(randomInt(100000000)).padStart(8, '0')
const sample = { name: 'qualification.png', mimeType: 'image/png',
  buffer: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/ZH8AAAAASUVORK5CYII=', 'base64') }
const day = (offset) => new Date(Date.now() + (offset * 24 + 8) * 3600000).toISOString().slice(0, 10)
const auth = (token) => ({ Authorization: 'Bearer ' + token })

async function send(request, method, path, data, token, status = 200) {
  const response = await request.fetch(api + path, { method, data, headers: token ? auth(token) : {} })
  expect(response.status(), method + ' ' + path).toBe(status)
  const body = await response.json()
  expect(body.code).toBe('OK')
  return body.data
}

async function login(page, account, role) {
  await page.goto('/login?role=' + role)
  await page.getByLabel('手机号').fill(account.phone)
  await page.getByLabel('密码', { exact: true }).fill(account.password)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page).not.toHaveURL(/\/login/)
}

for (const width of [390, 1280]) {
  test('booking, payment, refund and finance against MySQL at ' + width + 'px', async ({ browser, request }, info) => {
    test.skip(process.env.E2E_REAL_API !== '1', 'Requires an isolated Spring Boot and MySQL instance')
    test.setTimeout(150000)
    const ownerAccount = { phone: phone(), password }
    const customerAccount = { phone: phone(), password }
    const otherAccount = { phone: phone(), password }
    for (const [account, role] of [[ownerAccount, 'INSTITUTION'], [customerAccount, 'CUSTOMER'], [otherAccount, 'CUSTOMER']]) {
      await send(request, 'POST', '/auth/register', { ...account, role }, undefined, 201)
    }
    const [ownerToken, customerToken, adminToken] = await Promise.all([ownerAccount, customerAccount, adminAccount].map(async (account) =>
      (await send(request, 'POST', '/auth/login', account)).accessToken))
    const upload = await request.post(api + '/media', { headers: auth(ownerToken), multipart: { purpose: 'INSTITUTION_DOCUMENT', file: sample } })
    expect(upload.status()).toBe(201)
    const fileId = (await upload.json()).data.id
    const facility = await send(request, 'POST', '/institution/review-submissions', {
      profile: { name: '阶段三寄养 ' + randomUUID().slice(0, 8), description: '独立联调', cityCode: '310101', address: '联调路',
        longitude: '121.47', latitude: '31.23', coordinateSystem: 'GCJ02', timeZone: 'Asia/Shanghai', contactName: '联调机构', contactPhone: '13900000000', openingHours: { MON: '09:00-18:00' } },
      documents: [{ fileId, documentType: 'BUSINESS_LICENSE' }],
    }, ownerToken, 201)
    await send(request, 'PATCH', '/admin/institutions/reviews/' + facility.id, { decision: 'APPROVED', note: '同意' }, adminToken)
    const serviceFields = { name: '阶段三猫咪寄养', petSpecies: 'CAT', nightlyPrice: '45.00', defaultCapacity: 4, description: '联调套餐' }
    const service = await send(request, 'POST', '/institution/services', serviceFields, ownerToken, 201)
    const servicePath = '/institution/services/' + service.id
    await send(request, 'PATCH', servicePath + '/status', { status: 'ACTIVE' }, ownerToken)
    await send(request, 'PUT', servicePath + '/capacity-days', { checkIn: day(2), checkOut: day(10) }, ownerToken)
    const pet = await send(request, 'POST', '/pets', { name: '小圆', species: 'CAT' }, customerToken, 201)
    const secondPet = await send(request, 'POST', '/pets', { name: '小点', species: 'CAT' }, customerToken, 201)

    const viewport = { width, height: 900 }
    const contexts = await Promise.all(Array.from({ length: 3 }, () => browser.newContext({ viewport })))
    try {
      const [customer, owner, admin] = await Promise.all(contexts.map((context) => context.newPage()))
      await Promise.all([
        login(customer, customerAccount, 'CUSTOMER'),
        login(owner, ownerAccount, 'INSTITUTION'),
        login(admin, adminAccount, 'ADMIN'),
      ])
      const booking = '/account/booking/' + service.id
      const quote = async (selected, start = 2) => {
        await customer.goto(booking + '?checkIn=' + day(start) + '&checkOut=' + day(start + 1))
        await customer.locator(`input[name="booking-pet"][value="${selected}"]`).check()
        await expect(customer.getByRole('button', { name: '提交预约' })).toBeVisible()
      }

      await quote(pet.id)
      await customer.getByLabel('离店日期').fill(day(4))
      await expect(customer.getByRole('button', { name: '提交预约' })).toHaveCount(0)
      await quote(secondPet.id)
      await send(request, 'DELETE', '/pets/' + secondPet.id, undefined, customerToken)
      await customer.getByRole('button', { name: '提交预约' }).click()
      await expect(customer.getByRole('heading', { name: '操作未完成' })).toBeVisible()
      await expect(customer.getByRole('radio', { name: '小点' })).toHaveCount(0)

      await quote(pet.id, 3)
      await send(request, 'PUT', servicePath + '/capacity-days', { checkIn: day(3), checkOut: day(4), capacity: 0 }, ownerToken)
      await customer.getByRole('button', { name: '提交预约' }).click()
      await expect(customer.getByText('所选日期容量不足或未开放')).toBeVisible()
      await expect(customer.getByRole('button', { name: '提交预约' })).toHaveCount(0)

      await quote(pet.id)
      await send(request, 'PUT', servicePath, { ...serviceFields, nightlyPrice: '50.00' }, ownerToken)
      await customer.getByRole('button', { name: '提交预约' }).click()
      await expect(customer.getByText('价格或退款规则已更新，请核对后再次提交。')).toBeVisible()
      expect((await send(request, 'GET', '/orders', undefined, customerToken)).total).toBe(0)
      const submissions = []
      await customer.route('**/api/v1/orders', async (route) => {
        if (route.request().method() !== 'POST') return route.continue()
        submissions.push(route.request().postDataJSON())
        if (submissions.length === 1) {
          expect((await route.fetch()).status()).toBe(201)
          await route.abort()
        } else await route.continue()
      })
      await customer.getByRole('button', { name: '提交预约' }).click()
      await customer.getByRole('button', { name: '重试同一笔预约' }).click()
      await expect(customer.locator('.order-status')).toHaveText('待机构确认')
      expect(submissions).toHaveLength(2)
      expect(submissions[0]).toEqual(submissions[1])
      const customerPath = new URL(customer.url()).pathname
      const orderId = customerPath.split('/').at(-1)
      const ownerPath = '/institution/orders/' + orderId
      await expect(customer.locator('.order-status')).toHaveText('待机构确认')
      const firstOrders = await send(request, 'GET', '/orders', undefined, customerToken)
      expect(firstOrders.total).toBe(1)
      const orderNo = firstOrders.items[0].orderNo
      expect((await send(request, 'GET', '/orders?keyword=' + orderNo, undefined, customerToken)).total).toBe(1)
      const otherToken = (await send(request, 'POST', '/auth/login', otherAccount)).accessToken
      expect((await send(request, 'GET', '/orders?keyword=' + orderNo, undefined, otherToken)).total).toBe(0)

      await owner.goto('/institution/orders?status=PENDING_CONFIRMATION')
      if (width === 390) {
        for (const target of [360, 390, 768, 1440]) {
          await owner.setViewportSize({ width: target, height: 900 })
          await expect(owner.getByRole('link', { name: '处理接单', exact: true })).toBeVisible()
          expect(await owner.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
          if (process.env.E2E_BOOKING_SCREENSHOTS) await owner.screenshot({ path: info.outputPath(`institution-orders-${target}.png`) })
        }
        await owner.setViewportSize(viewport)
      }
      await owner.getByRole('link', { name: '处理接单', exact: true }).click()
      await owner.getByRole('button', { name: '接单', exact: true }).click()
      await owner.getByRole('button', { name: '确认接单' }).click()
      await expect(owner.locator('.order-status')).toHaveText('待支付')
      await customer.getByRole('button', { name: '刷新订单' }).click()
      await expect(customer.locator('.order-countdown')).toBeVisible()
      const pay = async () => {
        await customer.getByRole('button', { name: '使用模拟钱包支付' }).click()
        await customer.getByRole('button', { name: '确认支付' }).click()
      }
      await pay()
      await expect(customer.getByText('模拟钱包余额不足')).toBeVisible()
      await expect(customer.locator('.order-status')).toHaveText('待支付')

      await customer.getByRole('link', { name: '模拟充值' }).click()
      await customer.getByLabel('充值金额（元）').fill('100.00')
      await customer.getByRole('radio', { name: '模拟支付宝' }).check()
      await customer.getByRole('button', { name: '确认模拟充值' }).click()
      await expect(customer.getByRole('region', { name: '模拟钱包余额' })).toContainText('¥100.00')
      await customer.getByRole('link', { name: '返回预约详情' }).click()
      await pay()
      await expect(customer.locator('.order-status')).toHaveText('已确认')
      await expect(customer.getByText('模拟钱包余额 ¥50.00')).toBeVisible()
      await send(request, 'POST', '/orders/' + orderId + '/payments/wallet', undefined, customerToken)
      if (process.env.E2E_STAGE3_SCREENSHOTS) {
        await customer.screenshot({ path: info.outputPath('order-mobile.png'), fullPage: true })
      }
      const apply = async (reason) => {
        await customer.getByRole('button', { name: '申请退款', exact: true }).click()
        await customer.getByLabel('申请原因').fill(reason)
        await customer.getByRole('button', { name: '提交退款申请' }).click()
        await expect(customer.locator('.order-status')).toHaveText('退款审核中')
        const refunds = await send(request, 'GET', '/orders/' + orderId + '/refund-requests', undefined, customerToken)
        return refunds.find((refund) => refund.status === 'PENDING')
      }
      const review = async (refund, decision) => {
        await admin.goto('/admin/refunds')
        await admin.getByRole('link', { name: refund.refundNo }).click()
        await admin.getByLabel('审核决定').selectOption(decision)
        if (decision === 'APPROVED') {
          await expect(admin.getByLabel('批准金额（元）')).toHaveValue('50.00')
          await admin.getByLabel('批准金额（元）').fill('35.00')
        }
        await admin.getByLabel('审核意见').fill(decision === 'APPROVED' ? '按申请原因部分退款' : '请补充说明')
        await admin.getByRole('button', { name: '保存退款决定' }).click()
        await expect(admin.getByText('审核结果已保存。')).toBeVisible()
      }
      await review(await apply('临时调整行程'), 'REJECTED')
      await customer.getByRole('button', { name: '刷新订单' }).click()
      await expect(customer.locator('.order-status')).toHaveText('已确认')
      await expect(customer.getByText(/审核意见 · 请补充说明/)).toBeVisible()
      await review(await apply('补充行程取消情况'), 'APPROVED')
      await customer.getByRole('button', { name: '刷新订单' }).click()
      await expect(customer.locator('.order-status')).toHaveText('已退款')
      await expect(customer.getByText(/已到账/).filter({ hasText: '¥35.00' })).toBeVisible()
      await customer.goto('/account/wallet')
      await expect(customer.getByRole('region', { name: '模拟钱包余额' })).toContainText('¥85.00')
      const customerRows = customer.getByRole('list', { name: '流水' })
      await expect(customerRows.getByText('订单支付')).toBeVisible()
      await expect(customerRows.getByText('订单退款')).toBeVisible()
      await customer.getByLabel('机构', { exact: true }).selectOption(facility.institutionId)
      await customer.getByLabel('开始日期').fill(day(0))
      await customer.getByLabel('结束日期').fill(day(0))
      await customer.getByRole('button', { name: '筛选', exact: true }).click()
      await expect(customerRows.getByRole('listitem')).toHaveCount(2)
      await expect(customerRows.getByRole('listitem').first()).toContainText('订单退款')

      if ((await send(request, 'GET', '/me', undefined, adminToken)).siteOwner) {
        await owner.goto('/institution/wallet')
        await expect(owner.getByRole('region', { name: '机构余额' })).toContainText('¥13.80')
        await owner.getByText('结算明细', { exact: true }).click()
        await expect(owner.getByText('平台抽成', { exact: true })).toBeVisible()
        const submitWithdrawal = async () => {
          await owner.getByRole('button', { name: '申请模拟提现' }).click()
          await owner.getByLabel('金额（元）', { exact: true }).fill('5.00')
          await owner.getByRole('button', { name: '确认申请' }).click()
          await expect(owner.getByText(/对应金额已冻结/)).toBeVisible()
        }
        const decideWithdrawal = async (approve) => {
          await admin.goto('/admin/finance/withdrawals')
          await admin.getByLabel('机构', { exact: true }).selectOption(facility.institutionId)
          await admin.getByRole('button', { name: '筛选', exact: true }).click()
          await admin.getByRole('button', { name: '审核提现' }).click()
          await admin.getByLabel('审核说明').fill(approve ? '模拟到账' : '退回冻结金额')
          await admin.getByRole('button', { name: approve ? '批准模拟到账' : '驳回并解冻' }).click()
          await expect(admin.getByText(approve ? '已批准，提现标记为模拟到账。' : '已驳回并解冻机构余额。')).toBeVisible()
        }
        await submitWithdrawal()
        await decideWithdrawal(false)
        await owner.reload()
        await expect(owner.getByRole('region', { name: '机构余额' })).toContainText('¥13.80')
        await submitWithdrawal()
        await decideWithdrawal(true)
        await owner.reload()
        await expect(owner.getByRole('region', { name: '机构余额' })).toContainText('¥8.80')
        await expect(owner.getByRole('list', { name: '流水' }).getByText('模拟提现到账')).toBeVisible()
        if (width <= 800) await admin.getByRole('button', { name: '打开功能菜单' }).click()
        await admin.getByRole('link', { name: '平台收益', exact: true }).click()
        await admin.getByLabel('机构', { exact: true }).selectOption(facility.institutionId)
        await admin.getByRole('button', { name: '筛选', exact: true }).click()
        await expect(admin.getByRole('region', { name: '筛选范围内的模拟收益' })).toContainText('¥1.20')
        if (process.env.E2E_STAGE3_SCREENSHOTS) {
          await owner.screenshot({ path: info.outputPath('institution-wallet.png'), fullPage: true })
          await admin.screenshot({ path: info.outputPath('platform-revenue.png'), fullPage: true })
          await customer.screenshot({ path: info.outputPath('customer-wallet.png'), fullPage: true })
        }
      }

      const create = (offset) => send(request, 'POST', '/orders', {
        requestId: randomUUID(), serviceId: service.id, petId: pet.id, checkIn: day(offset), checkOut: day(offset + 1),
      }, customerToken, 201)
      const rejected = await create(4)
      await owner.goto(ownerPath.replace(orderId, rejected.id))
      await owner.getByRole('button', { name: '拒单', exact: true }).click()
      await owner.getByLabel('拒单原因').fill('机构临时调整')
      await owner.getByRole('button', { name: '确认拒单' }).click()
      await expect(owner.locator('.order-status')).toHaveText('已拒单')
      const cancelled = await create(5)
      await customer.goto('/account/orders/' + cancelled.id)
      await customer.getByRole('button', { name: '取消预约', exact: true }).click()
      await customer.getByRole('button', { name: '确认取消预约' }).click()
      await expect(customer.locator('.order-status')).toHaveText('已取消')

      if (process.env.E2E_STAGE3_TIMEOUT === '1') {
        const setting = (await send(request, 'GET', '/admin/settings', undefined, adminToken)).find((entry) => entry.key === 'ORDER_PAYMENT_TIMEOUT_MINUTES')
        expect(setting.value).toBe(1)
        const expiring = await create(6)
        await send(request, 'POST', '/institution/orders/' + expiring.id + '/accept', undefined, ownerToken)
        await customer.goto('/account/orders/' + expiring.id)
        await expect(customer.locator('.order-countdown')).toBeVisible()
        await expect(customer.getByText('支付超时关闭')).toBeVisible({ timeout: 75000 })
        await expect(customer.locator('.order-status')).toHaveText('已取消')
        await expect(customer.getByRole('button', { name: '使用模拟钱包支付' })).toHaveCount(0)
      }
    } finally {
      await Promise.all(contexts.map((context) => context.close()))
    }
  })
}
