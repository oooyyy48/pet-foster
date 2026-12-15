import { randomUUID } from 'node:crypto'
import { expect, test } from '@playwright/test'

const api = '/api/v1'
const assistant = '/account/assistant'
const id = '9007199254740993'
const runId = '9007199254740995'
const stamp = '2026-12-01T08:00:00Z'
const customerPassword = 'stage-six-test-password'
const paged = (items) => ({ items, page: 1, pageSize: 20, total: items.length })
const ok = (data) => ({ json: { code: 'OK', data } })
const phone = () => '19' + randomUUID().replace(/\D/g, '').slice(0, 9).padEnd(9, '0')

async function apiData(request, method, path, data, token, status = 200) {
  const response = await request.fetch(api + path, { method, data, headers: token ? { Authorization: 'Bearer ' + token } : {} })
  expect(response.status(), method + ' ' + path).toBe(status)
  return (await response.json()).data
}

async function prepareOrder(request, customer, admin, password) {
  const owner = phone()
  const staff = (await apiData(request, 'POST', '/auth/login', { phone: admin, password })).accessToken
  await apiData(request, 'POST', '/auth/register', { phone: owner, password: customerPassword, role: 'INSTITUTION' }, undefined, 201)
  const institution = (await apiData(request, 'POST', '/auth/login', { phone: owner, password: customerPassword })).accessToken
  const customerToken = (await apiData(request, 'POST', '/auth/login', { phone: customer, password: customerPassword })).accessToken
  const upload = await request.post(api + '/media', {
    headers: { Authorization: 'Bearer ' + institution },
    multipart: { purpose: 'INSTITUTION_DOCUMENT', file: { name: 'qualification.png', mimeType: 'image/png',
      buffer: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/ZH8AAAAASUVORK5CYII=', 'base64') } },
  })
  expect(upload.status()).toBe(201)
  const review = await apiData(request, 'POST', '/institution/review-submissions', {
    profile: { name: '阶段六寄养验收', description: '独立联调', cityCode: '310101', address: '联调路',
      longitude: '121.47', latitude: '31.23', coordinateSystem: 'GCJ02', timeZone: 'Asia/Shanghai', contactName: '联调机构', contactPhone: '13900000000', openingHours: { MON: '09:00-18:00' } },
    documents: [{ fileId: (await upload.json()).data.id, documentType: 'BUSINESS_LICENSE' }],
  }, institution, 201)
  await apiData(request, 'PATCH', '/admin/institutions/reviews/' + review.id, { decision: 'APPROVED', note: '阶段六联调' }, staff)
  const service = await apiData(request, 'POST', '/institution/services', {
    name: '猫咪寄养', petSpecies: 'CAT', nightlyPrice: '45.00', defaultCapacity: 2, description: '联调套餐',
  }, institution, 201)
  const servicePath = '/institution/services/' + service.id
  const date = (offset) => new Date(Date.now() + (offset * 24 + 8) * 3600000).toISOString().slice(0, 10)
  const stay = { checkIn: date(2), checkOut: date(3) }
  await apiData(request, 'PUT', servicePath + '/capacity-days', stay, institution)
  await apiData(request, 'PATCH', servicePath + '/status', { status: 'ACTIVE' }, institution)
  const pet = await apiData(request, 'POST', '/pets', { name: '验收猫咪', species: 'CAT' }, customerToken, 201)
  return apiData(request, 'POST', '/orders', {
    ...stay, requestId: randomUUID(), serviceId: service.id, petId: pet.id,
  }, customerToken, 201)
}

async function login(page, phone, password) {
  await page.getByLabel('手机号').fill(phone)
  await page.getByLabel('密码', { exact: true }).fill(password)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page).not.toHaveURL(/\/login/)
}

async function ask(page, message) {
  await page.getByLabel('咨询内容').fill(message)
  await page.getByRole('button', { name: '发送', exact: true }).click()
}

test('customer recovers a lost response and sees running, degraded, failed, busy and rate-limit states', async ({ page }) => {
  const sent = []
  const status = (value) => ({ run: { id: runId, requestId: sent.at(-1).requestId, status: value }, answer: null })
  await page.addInitScript(() => sessionStorage.setItem('paw-neighbors.session', JSON.stringify({
    token: 'test-session', expiresAt: Date.now() + 300000,
  })))
  await page.route('**/api/v1/me', (route) => route.fulfill(ok({ id: '1', role: 'CUSTOMER', nickname: '测试用户' })))
  await page.route('**/api/v1/messages/unread-count', (route) => route.fulfill(ok({ count: 0, notifications: 0, chat: 0 })))
  await page.route('**/api/v1/assistant/conversations/' + id, (route) => route.fulfill(ok({
    id, status: 'ACTIVE', createdAt: stamp,
  })))
  await page.route('**/api/v1/assistant/conversations/' + id + '/messages?*', (route) => route.fulfill(ok(paged([]))))
  await page.route('**/api/v1/assistant/conversations/' + id + '/runs/' + runId, (route) =>
    route.fulfill(ok({ ...status('DEGRADED'), answer: '请携带疫苗证明。' })))
  await page.route('**/api/v1/assistant/chat', (route) => {
    const body = route.request().postDataJSON()
    sent.push(body)
    if (sent.length === 1) return route.abort('failed')
    if (sent.length === 2) return route.fulfill(ok(status('RUNNING')))
    if (sent.length === 3) return route.fulfill(ok(status('FAILED')))
    const busy = sent.length === 4
    return route.fulfill({
      status: busy ? 409 : 429,
      json: { code: busy ? 'ASSISTANT_BUSY' : 'ASSISTANT_RATE_LIMIT', message: busy ? '此会话正在处理另一条消息' : '客服请求过于频繁，请稍后重试' },
    })
  })

  await page.goto(assistant + '/' + id)
  await ask(page, '需要疫苗证明吗？')
  await page.getByRole('button', { name: '复查本轮咨询' }).click()
  await expect(page.getByRole('status').filter({ hasText: '处理中' })).toBeVisible()
  expect(sent[1]).toEqual(sent[0])
  await expect(page.getByText('请携带疫苗证明。')).toBeVisible()
  await expect(page.getByText('已使用备用答复')).toBeVisible()
  await expect(page.getByLabel('咨询内容')).toHaveValue('')
  await ask(page, '请再查一次')
  await expect(page.getByText(/本轮处理失败/)).toBeVisible()
  await ask(page, '会话忙')
  await expect(page.getByText('此会话正在处理另一条消息')).toBeVisible()
  await ask(page, '请求限流')
  await expect(page.getByText('客服请求过于频繁，请稍后重试')).toBeVisible()
})

test('customer and administrators complete AI support flows using real APIs', async ({ browser, request }, info) => {
  test.skip(process.env.E2E_STAGE6_REAL_API !== '1', 'Requires isolated Spring Boot, MySQL and stage 6 admin accounts')
  test.setTimeout(90000)
  const admin = process.env.E2E_STAGE6_ADMIN_PHONE
  const reader = process.env.E2E_STAGE6_READER_PHONE
  const password = process.env.E2E_STAGE6_ADMIN_PASSWORD
  const readerPassword = process.env.E2E_STAGE6_READER_PASSWORD
  expect(Boolean(admin && reader && password && readerPassword), 'Set both test admin accounts and passwords').toBe(true)
  const customer = phone()
  const other = phone()
  for (const value of [customer, other]) {
    await apiData(request, 'POST', '/auth/register', { phone: value, password: customerPassword, role: 'CUSTOMER' }, undefined, 201)
  }
  const order = await prepareOrder(request, customer, admin, password)
  const otherOrder = await prepareOrder(request, customer, admin, password)
  const customerToken = (await apiData(request, 'POST', '/auth/login', { phone: customer, password: customerPassword })).accessToken
  const walletBefore = await apiData(request, 'GET', '/wallet', undefined, customerToken)

  const publisher = await browser.newPage()
  const user = await browser.newPage({ reducedMotion: 'reduce', viewport: { width: 390, height: 844 }, isMobile: true })
  const outsider = await browser.newPage()
  const auditor = await browser.newPage()
  const label = randomUUID().slice(0, 8)
  const category = '阶段六-' + label
  const keyword = `独立${label}验收证明`
  const question = `寄养要带什么${keyword}`
  const answer = '请携带独立验收用的宠物证明。'

  try {
    await publisher.goto('/admin/assistant')
    await login(publisher, admin, password)
    await publisher.getByRole('link', { name: '新建知识' }).click()
    await expect(publisher.getByRole('heading', { name: '新建客服知识' })).toBeVisible()
    await publisher.getByLabel('分类').fill(category)
    await publisher.getByLabel('问题').fill(question)
    await publisher.getByLabel('答复').fill(answer)
    await publisher.getByLabel(/关键词/).fill(keyword)
    await publisher.getByLabel('变更理由').fill('阶段六浏览器验收')
    await publisher.getByRole('button', { name: '保存知识' }).click()
    await expect(publisher.getByRole('heading', { name: '编辑客服知识' })).toBeVisible()
    const knowledgeId = new URL(publisher.url()).pathname.split('/').at(-1)
    await publisher.getByLabel('问题').fill(question + '？')
    await publisher.getByLabel('变更理由').fill('核对知识编辑')
    await publisher.getByRole('button', { name: '保存知识' }).click()
    await expect(publisher.getByText('知识已保存。')).toBeVisible()
    await publisher.getByRole('button', { name: '停用知识', exact: true }).click()
    await publisher.getByLabel('启停理由').fill('核对停用')
    await publisher.getByRole('button', { name: '确认停用' }).click()
    await expect(publisher.getByRole('button', { name: '启用知识', exact: true })).toBeVisible()
    await publisher.getByRole('button', { name: '启用知识', exact: true }).click()
    await publisher.getByLabel('启停理由').fill('核对启用')
    await publisher.getByRole('button', { name: '确认启用' }).click()
    await expect(publisher.getByRole('button', { name: '停用知识', exact: true })).toBeVisible()
    await publisher.getByRole('link', { name: '返回知识库' }).click()
    await publisher.getByLabel('分类').fill(category)
    await publisher.getByRole('button', { name: '筛选', exact: true }).click()
    await expect(publisher.getByRole('link', { name: question + '？' })).toBeVisible()
    await expect(publisher.locator('.records li')).toHaveCount(1)

    await user.goto('/#ai-assistant')
    await user.getByRole('link', { name: '咨询 AI 客服' }).click()
    await expect(user).toHaveURL(/\/login\?.*redirect=/)
    await login(user, customer, customerPassword)
    await expect(user).toHaveURL(/\/account\/assistant$/)
    await user.goto('/account/orders/' + order.id)
    await user.getByRole('button', { name: '咨询这笔订单' }).click()
    await expect(user).toHaveURL(new RegExp('/account/assistant/\\d+\\?orderId=' + order.id + '$'))
    const chatUrl = new URL(user.url())
    const chatPath = chatUrl.pathname
    const sessionId = chatPath.split('/').at(-1)
    await expect(user.getByRole('link', { name: '查看已关联的订单' })).toHaveAttribute('href', '/account/orders/' + order.id)
    await expect(user.getByLabel('咨询内容')).toHaveValue('')
    await user.route('**/api/v1/assistant/chat', async (route) => {
      expect((await route.fetch()).ok()).toBe(true)
      await route.abort('failed')
    }, { times: 1 })
    await ask(user, question)
    await user.getByRole('button', { name: '复查本轮咨询' }).click()
    await expect(user.getByText(answer, { exact: true })).toBeVisible()
    await expect(user.getByRole('button', { name: '有帮助', exact: true })).toBeVisible()
    await user.getByRole('button', { name: '有帮助', exact: true }).click()
    await expect(user.getByText('反馈已保存')).toBeVisible()
    await ask(user, '查询订单状态')
    await expect(user.getByText(/待机构确认/)).toBeVisible()
    await user.getByRole('link', { name: '查看订单详情', exact: true }).click()
    await expect(user).toHaveURL(new RegExp('/account/orders/' + order.id + '$'))
    await user.goto(chatUrl.pathname + chatUrl.search)
    await ask(user, '怎么提交投诉')
    await user.getByRole('link', { name: '查看投诉办理' }).click()
    await expect(user).toHaveURL(new RegExp('/account/orders/' + order.id + '#order-complaints$'))
    await expect(user.getByRole('heading', { name: '订单投诉' })).toBeFocused()
    await user.goto(chatUrl.pathname + chatUrl.search)
    await user.getByRole('button', { name: '清除关联' }).click()
    await ask(user, '我的预约进度')
    const picker = user.getByRole('region', { name: '选择要咨询的订单' })
    await expect(picker.getByRole('button', { name: new RegExp(order.orderNo) })).toBeVisible()
    await expect(picker.getByRole('button', { name: new RegExp(otherOrder.orderNo) })).toBeVisible()
    await user.screenshot({ path: info.outputPath('customer-order-picker.png'), fullPage: true })
    await picker.getByRole('button', { name: new RegExp(otherOrder.orderNo) }).click()
    await expect(user.getByLabel('咨询内容')).toHaveValue('我的预约进度')
    await user.getByRole('button', { name: '发送', exact: true }).click()
    await expect(user.getByRole('link', { name: '查看订单详情', exact: true }).last())
      .toHaveAttribute('href', '/account/orders/' + otherOrder.id)
    await user.reload()
    await expect(user.getByText(answer, { exact: true })).toBeVisible()
    await expect(user.getByText(question, { exact: true })).toHaveCount(1)
    await expect(user.getByRole('button', { name: '有帮助', exact: true }).first()).toHaveAttribute('aria-pressed', 'true')
    await user.getByRole('button', { name: '没解决', exact: true }).first().click()
    await user.getByLabel('反馈原因（选填）').selectOption('INACCURATE')
    await user.getByRole('button', { name: '保存反馈' }).click()
    await expect(user.getByText('反馈已保存')).toBeVisible()
    expect(await user.locator('body').evaluate((el) => el.scrollWidth)).toBeLessThanOrEqual(390)
    await user.screenshot({ path: info.outputPath('customer-mobile.png'), fullPage: true })
    await user.getByRole('button', { name: '关闭会话', exact: true }).click()
    await user.getByRole('button', { name: '确认关闭' }).click()
    await expect(user.getByText('该会话已关闭。你仍可查看对话记录。')).toBeVisible()
    const unchanged = await apiData(request, 'GET', '/orders/' + order.id, undefined, customerToken)
    expect(unchanged.order.status).toBe(order.status)
    expect(await apiData(request, 'GET', '/orders/' + order.id + '/complaints', undefined, customerToken)).toEqual([])
    expect(await apiData(request, 'GET', '/orders/' + order.id + '/refund-requests', undefined, customerToken)).toEqual([])
    expect((await apiData(request, 'GET', '/wallet', undefined, customerToken)).balance).toBe(walletBefore.balance)

    await outsider.goto('/login')
    await login(outsider, other, customerPassword)
    await outsider.goto(chatPath)
    await expect(outsider.getByRole('heading', { name: '资源不存在或无法访问' }).or(outsider.getByRole('heading', { name: '读取失败' }))).toBeVisible()
    await expect(outsider.getByText(question, { exact: true })).toHaveCount(0)

    const summary = '/admin/assistant/conversations/' + sessionId
    await publisher.goto(summary)
    await expect(publisher.getByRole('heading', { name: '会话摘要' })).toBeVisible()
    await expect(publisher.getByText(question, { exact: true })).toHaveCount(0)
    await publisher.getByLabel('查看理由').fill('验证未授权账号')
    await publisher.getByRole('button', { name: '查看消息正文' }).click()
    await expect(publisher.getByRole('alert')).toContainText('403')

    await auditor.goto(summary)
    await login(auditor, reader, readerPassword)
    await expect(auditor.getByText(question, { exact: true })).toHaveCount(0)
    await auditor.getByLabel('查看理由').fill('阶段六浏览器审计验收')
    await auditor.getByRole('button', { name: '查看消息正文' }).click()
    await expect(auditor.getByText(question, { exact: true })).toBeVisible()
    await auditor.screenshot({ path: info.outputPath('admin-desktop.png'), fullPage: true })
    await auditor.getByRole('button', { name: '隐藏消息正文' }).click()
    await expect(auditor.getByText(question, { exact: true })).toHaveCount(0)
    await auditor.getByRole('link', { name: '查看该会话的运行记录' }).click()
    await expect(auditor.getByRole('link', { name: /^运行 \d+$/ })).toHaveCount(5)
    await auditor.getByRole('link', { name: /^运行 \d+$/ }).nth(2).click()
    await expect(auditor.getByRole('heading', { name: /^客服运行 \d+$/ })).toBeVisible()
    await expect(auditor.getByText('办理指引', { exact: true }).first()).toBeVisible()
    await auditor.getByRole('link', { name: '健康状态', exact: true }).click()
    await expect(auditor.getByRole('heading', { name: '客服健康状态' })).toBeVisible()
    await expect(auditor.getByText('模型未启用', { exact: true })).toBeVisible()
    await expect(auditor.getByRole('listitem').filter({
      has: auditor.getByRole('link', { name: `知识 #${knowledgeId}`, exact: true }),
    })).toContainText('信息不准确')
    await auditor.goto('/#ai-assistant')
    await auditor.getByRole('link', { name: '咨询 AI 客服' }).click()
    await expect(auditor.getByRole('heading', { name: '访问受限' })).toBeVisible()
  } finally {
    await Promise.all([publisher, user, outsider, auditor].map((page) => page.close()))
  }
})
