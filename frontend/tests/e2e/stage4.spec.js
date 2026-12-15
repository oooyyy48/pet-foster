import { randomInt, randomUUID } from 'node:crypto'
import { readFileSync } from 'node:fs'
import { expect, test } from '@playwright/test'

const api = '/api/v1'
const healthVideo = { name: 'health-sample.mp4', mimeType: 'video/mp4', buffer: readFileSync(new URL('../fixtures/health-sample.mp4', import.meta.url)) }
const password = 'Stage4-Test-' + randomUUID()
const phone = () => '139' + String(randomInt(100000000)).padStart(8, '0')
const png = { name: 'photo.png', mimeType: 'image/png',
  buffer: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/ZH8AAAAASUVORK5CYII=', 'base64') }
const day = (offset) => new Date(Date.now() + (24 * offset + 8) * 3600000).toISOString().slice(0, 10)

async function call(request, method, path, token, data, status = 200) {
  const response = await request.fetch(api + path, { method, data, headers: token ? { Authorization: 'Bearer ' + token } : {} })
  expect(response.status(), method + ' ' + path).toBe(status)
  return (await response.json()).data
}
async function login(page, account, role) {
  await page.goto('/login?role=' + role)
  await page.getByLabel('手机号').fill(account.phone)
  await page.getByLabel('密码', { exact: true }).fill(account.password)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page).not.toHaveURL(/\/login/)
}

async function notification(page, request, token, title, resourceId) {
  let found
  await expect.poll(async () => {
    const page = await call(request, 'GET', '/notifications', token)
    found = page.items.find((entry) => entry.title === title && entry.resourceId === resourceId)
    return found?.id
  }, { timeout: 20000 }).toBeTruthy()
  const entry = page.locator('[data-notification-id="' + found.id + '"]')
  await expect(async () => {
    await page.getByRole('button', { name: '刷新通知' }).click({ timeout: 2000 })
    await expect(entry).toBeVisible({ timeout: 1000 })
  }).toPass({ timeout: 20000 })
  return entry
}

test('fulfillment, private media, notifications, community and checked-in refunds', async ({ browser, request }, info) => {
  test.skip(process.env.E2E_REAL_API !== '1', 'Requires an isolated Spring Boot and MySQL instance')
  test.setTimeout(120000)
  const owner = { phone: phone(), password }
  const customer = { phone: phone(), password }
  const outsider = { phone: phone(), password }
  const admin = { phone: process.env.E2E_ADMIN_PHONE, password: process.env.E2E_ADMIN_PASSWORD }
  const [ownerToken, customerToken, outsiderToken] = await Promise.all(
    [[owner, 'INSTITUTION'], [customer, 'CUSTOMER'], [outsider, 'CUSTOMER']].map(async ([account, role]) => {
      await call(request, 'POST', '/auth/register', null, { ...account, role }, 201)
      return (await call(request, 'POST', '/auth/login', null, account)).accessToken
    }),
  )
  const adminToken = (await call(request, 'POST', '/auth/login', null, admin)).accessToken
  const upload = await request.post(api + '/media', {
    headers: { Authorization: 'Bearer ' + ownerToken }, multipart: { file: png, purpose: 'INSTITUTION_DOCUMENT' },
  })
  expect(upload.status()).toBe(201)
  const facility = await call(request, 'POST', '/institution/review-submissions', ownerToken, {
    profile: { name: '阶段四寄养 ' + randomUUID().slice(0, 8), description: '独立联调', cityCode: '310101', address: '联调路',
      longitude: '121.47', latitude: '31.23', coordinateSystem: 'GCJ02', timeZone: 'Asia/Shanghai', contactName: '联调机构', contactPhone: '13900000000', openingHours: { MON: '09:00-18:00' } },
    documents: [{ fileId: (await upload.json()).data.id, documentType: 'BUSINESS_LICENSE' }],
  }, 201)

  const contexts = await Promise.all([browser.newContext(), browser.newContext({ viewport: { width: 390, height: 844 } }), browser.newContext(), browser.newContext()])
  try {
    const [ownerPage, customerPage, adminPage, outsiderPage] = await Promise.all(contexts.map((context) => context.newPage()))
    await Promise.all([
      login(ownerPage, owner, 'INSTITUTION'), login(customerPage, customer, 'CUSTOMER'),
      login(adminPage, admin, 'ADMIN'), login(outsiderPage, outsider, 'CUSTOMER'),
    ])
    await ownerPage.getByRole('button', { name: /^通知/ }).click()
    await expect(ownerPage.getByRole('heading', { name: '站内通知', exact: true })).toBeVisible()
    await adminPage.goto('/admin/notifications')
    const reviewNotice = await notification(adminPage, request, adminToken, '新机构审核申请', facility.id)
    await reviewNotice.getByRole('button', { name: '查看详情' }).click()
    await expect(adminPage).toHaveURL('/admin/institution-reviews/' + facility.id)
    await adminPage.getByLabel('审核决定').selectOption('APPROVED')
    await adminPage.getByLabel('审核说明').fill('阶段四批准')
    await adminPage.getByRole('button', { name: '保存审核结果' }).click()
    await adminPage.getByRole('dialog', { name: '确认提交审核结果' }).getByRole('button', { name: '确认提交' }).click()
    await expect(adminPage.getByText('审核结果已保存。')).toBeVisible()
    const institutionNotice = await notification(ownerPage, request, ownerToken, '机构审核结果', facility.id)
    await institutionNotice.getByRole('button', { name: '查看详情' }).click()
    await expect(ownerPage.getByRole('heading', { name: '第 1 次送审 · 入驻 · 审核通过' })).toBeFocused()

    const service = await call(request, 'POST', '/institution/services', ownerToken, {
      name: '履约联调套餐', petSpecies: 'CAT', nightlyPrice: '40.00', defaultCapacity: 4, description: '联调套餐',
    }, 201)
    await call(request, 'PUT', '/institution/services/' + service.id + '/capacity-days', ownerToken, { checkIn: day(0), checkOut: day(3) })
    await call(request, 'PATCH', '/institution/services/' + service.id + '/status', ownerToken, { status: 'ACTIVE' })
    const pet = await call(request, 'POST', '/pets', customerToken, { name: '小圆', species: 'CAT' }, 201)
    await call(request, 'POST', '/wallet/demo-topups', customerToken, { requestId: randomUUID(), amount: '300.00' })

    async function paidOrder() {
      const order = await call(request, 'POST', '/orders', customerToken, {
        requestId: randomUUID(), serviceId: service.id, petId: pet.id, checkIn: day(0), checkOut: day(2),
      }, 201)
      await call(request, 'POST', '/institution/orders/' + order.id + '/accept', ownerToken)
      await call(request, 'POST', '/orders/' + order.id + '/payments/wallet', customerToken)
      return order.id
    }
    async function checkIn(id, fromWorkstation = false) {
      if (fromWorkstation) {
        await ownerPage.goto('/institution/dashboard')
        await ownerPage.getByRole('link', { name: /登记入住：小圆/ }).click()
        await expect(ownerPage).toHaveURL(`/institution/orders/${id}?fulfillment=CHECK_IN#order-actions`)
        await expect(ownerPage.getByRole('heading', { name: '预约操作' })).toBeFocused()
      } else {
        await ownerPage.goto('/institution/orders/' + id)
      }
      await ownerPage.getByRole('button', { name: '登记入住', exact: true }).click()
      await ownerPage.getByRole('button', { name: '确认登记入住' }).click()
      await expect(ownerPage.locator('.order-overview .order-status')).toHaveText('已入住')
    }
    const id = await paidOrder()
    await checkIn(id, true)
    await ownerPage.getByRole('link', { name: '返回今日履约' }).click()
    await expect(ownerPage.getByText('今天没有待登记入住的订单。')).toBeVisible()
    await ownerPage.getByRole('link', { name: /待填日报/ }).click()
    await ownerPage.getByRole('link', { name: /填写日报：小圆/ }).click()
    await expect(ownerPage.getByRole('heading', { name: '健康日报' })).toBeFocused()
    await ownerPage.getByRole('button', { name: '填写日报' }).click()
    await expect(ownerPage.getByLabel('记录日期')).toHaveAttribute('min', day(0))
    await expect(ownerPage.getByLabel('记录日期')).toHaveAttribute('max', day(0))
    await ownerPage.getByRole('group', { name: '食欲' }).getByRole('button', { name: '自定义' }).click()
    await ownerPage.getByLabel('自定义食欲').fill('食欲下降')
    await ownerPage.getByLabel('照护备注').fill('已加密观察频次')
    await ownerPage.getByLabel('标记异常并通知宠物主人').check()

    await ownerPage.getByLabel('照片或视频').setInputFiles([png, healthVideo])
    await ownerPage.getByRole('button', { name: '保存日报' }).click()
    await expect(ownerPage.getByText('健康日报已保存。')).toBeVisible()
    await expect(ownerPage.getByText('入住以来的日期均已登记。')).toBeVisible()
    const records = await call(request, 'GET', '/orders/' + id + '/health-records', customerToken)
    expect(records).toHaveLength(1)
    await ownerPage.getByRole('link', { name: '返回今日履约' }).click()
    await expect(ownerPage.getByText('今天没有待填写的健康日报。')).toBeVisible()
    await ownerPage.goto('/institution/orders/' + id)
    const duplicate = await request.post(api + '/institution/orders/' + id + '/health-records', {
      headers: { Authorization: 'Bearer ' + ownerToken }, data: { recordDate: day(0), appetiteStatus: '正常', energyStatus: '正常', stoolStatus: '正常', abnormal: false },
    })
    expect(duplicate.status()).toBe(409)
    const file = records[0].media[0]
    expect((await request.get(file.url, { headers: { Authorization: 'Bearer ' + outsiderToken } })).status()).toBe(404)

    await customerPage.goto('/account/notifications')
    const abnormal = await notification(customerPage, request, customerToken, '宠物健康状态异常', id)
    const before = await call(request, 'GET', '/notifications/unread-count', customerToken)
    const statusNotice = customerPage.locator('[data-notification-id]').filter({ hasNotText: '宠物健康状态异常' }).first()
    await statusNotice.getByRole('button', { name: '标记已读' }).click()
    await expect(statusNotice.getByText('已读', { exact: true })).toBeVisible()
    expect((await call(request, 'GET', '/notifications/unread-count', customerToken)).count).toBeLessThan(before.count)
    await abnormal.getByRole('button', { name: '查看详情' }).click()
    await expect(customerPage).toHaveURL('/account/orders/' + id + '#health-records')
    await expect(customerPage.getByRole('heading', { name: '健康日报' })).toBeFocused()
    await customerPage.getByRole('button', { name: '读取照片 1' }).click()
    await expect(customerPage.getByRole('img', { name: '照片 1' })).toBeVisible()
    await customerPage.getByRole('button', { name: '读取视频 2' }).click()
    await expect(customerPage.locator('video')).toHaveAttribute('src', /^blob:/)
    await expect.poll(() => customerPage.locator('video').evaluate((video) => video.readyState)).toBeGreaterThan(0)
    await outsiderPage.goto('/account/orders/' + id + '#health-records')
    await expect(outsiderPage.getByRole('heading', { name: '资源不存在或无法访问' })).toBeVisible()
    await expect(outsiderPage.getByText('食欲下降')).toHaveCount(0)
    if (process.env.E2E_STAGE4_SCREENSHOTS) await customerPage.screenshot({ path: info.outputPath('health-mobile.png'), fullPage: true })

    await ownerPage.getByRole('button', { name: '登记离店', exact: true }).click()
    await ownerPage.getByRole('button', { name: '确认登记离店' }).click()
    await expect(ownerPage.locator('.order-overview .order-status')).toHaveText('已完成')
    await customerPage.getByRole('button', { name: '刷新订单' }).click()
    await customerPage.getByLabel('评价内容').fill('照护记录清晰')
    await customerPage.getByRole('button', { name: '发布评价' }).click()
    await expect(customerPage.getByText('照护记录清晰', { exact: true })).toBeVisible()
    await expect(customerPage.getByRole('button', { name: '发布评价' })).toHaveCount(0)
    await ownerPage.goto('/institution/reviews')
    await ownerPage.getByRole('button', { name: '回复评价' }).click()
    await ownerPage.getByLabel('回复内容').fill('感谢反馈')
    await ownerPage.getByRole('button', { name: '发布回复' }).click()
    await expect(ownerPage.getByText('感谢反馈', { exact: true })).toBeVisible()
    await expect(ownerPage.getByRole('button', { name: '回复评价' })).toHaveCount(0)
    await customerPage.goto('/institutions/' + facility.institutionId)
    await expect(customerPage.getByText('感谢反馈', { exact: true })).toBeVisible()
    await customerPage.getByRole('button', { name: '收藏机构' }).click()
    await expect(customerPage.getByRole('button', { name: '取消收藏' })).toBeVisible()
    await customerPage.goto('/account/favorites')
    await customerPage.getByRole('button', { name: '取消收藏' }).click()
    await expect(customerPage.getByRole('heading', { name: '还没有收藏的机构' })).toBeVisible()

    await customerPage.goto('/account/orders/' + id)
    await customerPage.getByRole('button', { name: '提交投诉', exact: true }).click()
    await customerPage.getByLabel('投诉类型').selectOption('SERVICE')
    await customerPage.getByLabel('投诉说明').fill('请核对接送时间')
    await customerPage.getByRole('button', { name: '确认提交投诉' }).click()
    await customerPage.getByRole('link', { name: /查看投诉/ }).click()
    await expect(customerPage).toHaveURL(/\/account\/complaints\/\d+$/)
    const complaint = new URL(customerPage.url()).pathname.split('/').at(-1)
    await ownerPage.goto('/institution/notifications')
    const received = await notification(ownerPage, request, ownerToken, '收到新的投诉', complaint)
    await received.getByRole('button', { name: '查看详情' }).click()
    await expect(ownerPage).toHaveURL('/institution/complaints/' + complaint)
    await ownerPage.getByLabel('说明内容').fill('已核对寄养交接记录')
    await ownerPage.getByRole('button', { name: '提交说明' }).click()
    await expect(ownerPage.getByText('已核对寄养交接记录')).toBeVisible()
    await adminPage.goto('/admin/complaints?status=OPEN')
    await adminPage.getByRole('link', { name: new RegExp('工单 ' + complaint + '$') }).click()
    await adminPage.getByLabel('内部备注内容').fill('仅管理员可见的联调备注')
    await adminPage.getByRole('button', { name: '保存内部备注' }).click()
    await expect(adminPage.getByText('仅管理员可见的联调备注', { exact: true })).toBeVisible()
    if (process.env.E2E_STAGE4_SCREENSHOTS) await adminPage.screenshot({ path: info.outputPath('complaint-desktop.png'), fullPage: true })
    async function decide(status, reason) {
      await adminPage.getByLabel('处理状态').selectOption(status)
      await adminPage.getByLabel('处理理由').fill(reason)
      await adminPage.getByRole('button', { name: '保存处理结果' }).click()
      await expect(adminPage.getByText(reason, { exact: true }).first()).toBeVisible()
    }
    await decide('IN_PROGRESS', '平台开始核查')
    await expect(adminPage.getByRole('option', { name: '处理中' })).toHaveCount(0)
    await decide('RESOLVED', '双方确认交接时间')
    await customerPage.goto('/account/notifications')
    const complaintNotice = await notification(customerPage, request, customerToken, '投诉处理进展', complaint)
    await complaintNotice.getByRole('button', { name: '查看详情' }).click()
    await expect(customerPage.getByRole('heading', { name: '处理结论' })).toBeVisible()
    await expect(customerPage.getByText('已核对寄养交接记录')).toBeVisible()
    await expect(customerPage.getByText('仅管理员可见的联调备注', { exact: true })).toHaveCount(0)
    await ownerPage.goto('/institution/complaints/' + complaint)
    await expect(ownerPage.getByText('仅管理员可见的联调备注', { exact: true })).toHaveCount(0)

    const refundOrder = await paidOrder()
    await checkIn(refundOrder)
    async function applyAndOpen() {
      await customerPage.goto('/account/orders/' + refundOrder)
      await customerPage.getByRole('button', { name: '申请退款', exact: true }).click()
      await customerPage.getByLabel('申请原因').fill('提前结束寄养')
      await customerPage.getByRole('button', { name: '提交退款申请' }).click()
      await expect(customerPage.locator('.order-overview .order-status')).toHaveText('退款审核中')
      const result = await call(request, 'GET', '/orders/' + refundOrder + '/refund-requests', customerToken)
      await adminPage.goto('/admin/refunds/' + result.find((entry) => entry.status === 'PENDING').id)
    }
    await applyAndOpen()
    await ownerPage.getByRole('button', { name: '刷新订单' }).click()
    await expect(ownerPage.locator('.order-overview .order-status')).toHaveText('退款审核中')
    await ownerPage.getByRole('button', { name: '填写日报' }).click()
    await ownerPage.getByRole('button', { name: '保存日报' }).click()
    await expect(ownerPage.getByText('健康日报已保存。')).toBeVisible()
    await adminPage.getByLabel('审核决定').selectOption('REJECTED')
    await adminPage.getByLabel('审核意见').fill('请确认离店时间')
    await adminPage.getByRole('button', { name: '保存退款决定' }).click()
    await expect(adminPage.getByText('审核结果已保存。')).toBeVisible()
    await ownerPage.getByRole('button', { name: '刷新订单' }).click()
    await expect(ownerPage.locator('.order-overview .order-status')).toHaveText('已入住')
    await applyAndOpen()
    await adminPage.getByLabel('审核决定').selectOption('APPROVED')
    await adminPage.getByLabel('批准金额（元）').fill('15.00')
    const actual = new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 19)
    await adminPage.getByLabel(/实际离店时间/).fill(actual)
    await adminPage.getByLabel('审核意见').fill('已确认实际离店')
    await adminPage.getByRole('button', { name: '保存退款决定' }).click()
    await expect(adminPage.getByText('审核结果已保存。')).toBeVisible()
    const final = await call(request, 'GET', '/admin/orders/' + refundOrder, adminToken)
    expect(final.order.status).toBe('REFUNDED')
    expect(Date.parse(final.order.checkedOutAt)).toBe(Date.parse(actual + '+08:00'))
    const ledger = await call(request, 'GET', '/wallet/ledger', customerToken)
    expect(ledger.items.filter((entry) => entry.orderId === refundOrder && entry.businessType === 'ORDER_REFUND')).toMatchObject([{ amount: '15.00' }])
  } finally {
    await Promise.all(contexts.map((context) => context.close()))
  }
})
