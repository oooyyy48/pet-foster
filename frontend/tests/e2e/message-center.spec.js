import { randomInt, randomUUID } from 'node:crypto'
import { test, expect } from '@playwright/test'

const password = 'Chat-Test-' + randomUUID()
const phone = () => '139' + String(randomInt(100000000)).padStart(8, '0')
const image = { name: 'photo.png', mimeType: 'image/png',
  buffer: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/ZH8AAAAASUVORK5CYII=', 'base64') }
const base = '/api/v1'
const auth = token => ({ Authorization: 'Bearer ' + token })
test.skip(process.env.E2E_REAL_API !== '1', 'Requires isolated MySQL and Spring Boot')
test('customer, staff, manager and administrator share live chat and notification updates', async ({ browser, request }, info) => {
  test.setTimeout(90000)
  async function api(method, path, token, data) {
    const result = await request.fetch(base + path, { method, headers: token ? auth(token) : {}, data })
    const json = await result.json()
    expect(json.code, path + ' ' + json.message).toBe('OK')
    return json.data
  }
  const login = (phone, secret = password) => api('POST', '/auth/login', null, { phone, password: secret })
  async function create(role, nickname) {
    const number = phone()
    await api('POST', '/auth/register', null, { phone: number, password, role, nickname })
    return (await login(number)).accessToken
  }
  const owner = await create('INSTITUTION', '松间店长')
  const client = await create('CUSTOMER', '糯米家长')
  const admin = (await login(process.env.E2E_ADMIN_PHONE, process.env.E2E_ADMIN_PASSWORD)).accessToken
  const proof = await request.post(base + '/media', { headers: auth(owner), multipart: { file: image, purpose: 'INSTITUTION_DOCUMENT' } })
  const review = await api('POST', '/institution/review-submissions', owner, {
    profile: { name: '松间宠物旅舍', description: '独立联调', cityCode: '310101', address: '联调路', longitude: '121.47', latitude: '31.23',
      coordinateSystem: 'GCJ02', timeZone: 'Asia/Shanghai', contactName: '联调机构', contactPhone: phone(), openingHours: { MON: '09:00-18:00' } },
    documents: [{ fileId: (await proof.json()).data.id, documentType: 'BUSINESS_LICENSE' }],
  })
  await api('PATCH', '/admin/institutions/reviews/' + review.id, admin, { decision: 'APPROVED', note: '消息中心联调' })
  const { institutionId } = await api('GET', '/me', owner)
  const number = phone()
  const { temporaryPassword, staff } = await api('POST', '/institution/staff', owner, { phone: number, nickname: '林店员' })
  await api('POST', '/me/password', (await login(number, temporaryPassword)).accessToken,
    { currentPassword: temporaryPassword, newPassword: password, confirmPassword: password })
  const employee = (await login(number)).accessToken
  const errors = [], frames = [], pages = []
  async function open(token, path) {
    const page = await browser.newPage({ viewport: { width: 1280, height: 900 } })
    pages.push(page)
    await page.addInitScript(() => {
      window.WebSocket = class extends WebSocket {
        constructor(...args) {
          super(...args)
          if (this.url.endsWith('/api/v1/ws')) window.chatSocket = this
        }
      }
    })
    page.on('pageerror', e => errors.push(e.message))
    page.on('websocket', socket => socket.on('framereceived', frame => {
      const payload = frame.payload.toString()
      if (payload.includes('CHAT_ACK')) frames.push('ack')
      if (payload.includes('CHAT_MESSAGE')) frames.push('push')
    }))
    await page.addInitScript(token => sessionStorage.setItem('paw-neighbors.session',
      JSON.stringify({ token, expiresAt: Date.now() + 300000 })), token)
    await page.goto(path)
    return page
  }
  try {
    const [customer, manager, worker, platform, mirror] = await Promise.all([
      open(client, '/institutions/' + institutionId), open(owner, '/institution/notifications'),
      open(employee, '/institution/notifications'), open(admin, '/admin/notifications'), open(client, '/account/notifications'),
    ])
    await expect(platform.locator('.mc-notices')).toBeVisible()
    await expect(platform.locator('.mc-side')).toHaveCount(0)
    await customer.getByRole('button', { name: '联系机构' }).click()
    await expect(customer.locator('.mc-connection')).toHaveText('已连接')
    await expect(worker.locator('.mc-connection')).toHaveText('已连接')
    const compose = customer.getByLabel('消息内容')
    await compose.fill('可以带自己的小毯子吗？')
    const start = Date.now()
    await compose.press('Enter')
    await expect(worker.locator('.mc-row-copy')).toContainText('糯米家长', { timeout: 4500 })
    console.log('Chat visible ms', Date.now() - start)
    expect(frames).toContain('ack')
    expect(frames).toContain('push')
    await expect(manager.locator('.mc-row-copy .mc-badge')).toHaveText('1')
    await worker.locator('.mc-row-copy').click()
    await expect(customer.locator('.mc-meta')).toContainText('已读')
    await expect(manager.locator('.mc-row-copy .mc-badge')).toHaveCount(0)
    await worker.getByLabel('消息内容').fill('欢迎带上熟悉的小毯子。')
    await expect(customer.getByText('对方正在输入…')).toBeVisible()
    const replyStart = Date.now()
    await worker.getByLabel('消息内容').press('Enter')
    await expect(customer.locator('.mc-log').getByText('欢迎带上熟悉的小毯子。')).toBeInViewport()
    console.log('Chat body visible ms', Date.now() - replyStart)
    await expect(mirror.locator('.mc-row-copy')).toContainText('欢迎带上熟悉的小毯子。')
    await customer.getByRole('button', { name: '表情', exact: true }).click()
    await customer.getByRole('button', { name: '🐾' }).click()
    await expect(compose).toHaveValue('🐾')
    await compose.press('Shift+Enter')
    await compose.dispatchEvent('keydown', { key: 'Enter', isComposing: true })
    await expect(compose).toHaveValue('🐾\n')
    await compose.fill('保留咨询草稿')
    await customer.getByLabel('选择图片').setInputFiles(image)
    await expect(worker.locator('.mc-photo img')).toBeVisible()
    await worker.getByRole('button', { name: '查看大图' }).click()
    await expect(worker.getByRole('dialog', { name: '图片预览' })).toBeVisible()
    const cid = (await api('GET', '/chat/conversations', client))[0].channelId
    const fileId = (await api('GET', '/chat/channels/' + cid + '/messages', client)).at(-1).fileId
    expect((await request.get(base + '/media/' + fileId, { headers: auth(admin) })).status()).toBe(404)
    expect((await request.get(base + '/chat/channels/' + cid + '/messages', { headers: auth(admin) })).status()).toBe(403)
    await customer.getByRole('button', { name: '撤回' }).last().click()
    await expect(worker.locator('.mc-log')).toContainText('对方撤回了一条消息')
    await expect(worker.getByRole('dialog', { name: '图片预览' })).toHaveCount(0)
    expect((await request.get(base + '/media/' + fileId, { headers: auth(owner) })).status()).toBe(404)
    expect((await request.get(base + '/media/' + fileId, { headers: auth(client) })).status()).toBe(404)
    await customer.getByLabel('搜索联系人或消息').fill('小毯子')
    await customer.locator('.mc-row-copy').first().click()
    await expect(customer.locator('.mc-target')).toBeVisible()
    await expect(compose).toHaveValue('保留咨询草稿')
    const day = offset => new Date(Date.now() + (offset * 24 + 8) * 3600000).toISOString().slice(0,10)
    const service = await api('POST', '/institution/services', owner, {
      name: '猫咪单间', petSpecies: 'CAT', nightlyPrice: '50.00', defaultCapacity: 3, description: '联调套餐',
    })
    await api('PUT', '/institution/services/' + service.id + '/capacity-days', owner, { checkIn: day(1), checkOut: day(8) })
    await api('PATCH', '/institution/services/' + service.id + '/status', owner, { status: 'ACTIVE' })
    const pet = await api('POST', '/pets', client, { name: '糯米', species: 'CAT' })
    const orders = []
    for (const offset of [1,4]) {
      const began = Date.now()
      const order = await api('POST', '/orders', client, { requestId: randomUUID(), serviceId: service.id,
        petId: pet.id, checkIn: day(offset), checkOut: day(offset + 1) })
      orders.push(order.id)
      await expect(manager.locator('.mc-notices h3').filter({ hasText: '新寄养预约' })).toHaveCount(orders.length)
      console.log('Notification visible ms', Date.now() - began)
    }
    await manager.getByLabel('通知分类').selectOption('ORDER_STATUS')
    await expect(manager.locator('.mc-notices article')).toHaveCount(2)
    const employeeUnread = (await api('GET', '/messages/unread-count', employee)).notifications
    expect(employeeUnread).toBe(2)
    await manager.getByRole('button', { name: '一键已读' }).click()
    await expect(manager.locator('.mc-notices .fresh')).toHaveCount(0)
    expect((await api('GET', '/messages/unread-count', employee)).notifications).toBe(employeeUnread)
    await expect(customer.locator('.mc-row-copy')).toHaveCount(1)
    const picker = page => page.getByRole('combobox', { name: /^切换预约/ })
    await picker(customer).click()
    const menu = customer.getByRole('listbox', { name: '聊天频道' })
    await expect(menu.getByRole('option')).toHaveCount(3)
    await expect(menu.getByRole('option', { selected: true })).toHaveAccessibleName(/日常咨询/)
    await customer.keyboard.press('Escape')
    await expect(menu).toBeHidden()
    await expect(picker(customer)).toBeFocused()
    const topics = await api('GET', '/chat/conversations/' + (await api('GET', '/chat/conversations', client))[0].id + '/channels', client)
    const orderTopic = topics.find(t => t.orderId === orders[0])
    const orderName = new RegExp('订单 #' + orderTopic.orderId + '(，|$)')
    await picker(customer).click()
    await menu.getByRole('option', { name: orderName }).click()
    await expect(picker(customer)).toBeFocused()
    await picker(customer).press('Enter')
    await expect(menu.getByRole('option', { selected: true })).toHaveAccessibleName(orderName)
    await customer.keyboard.press('Tab')
    await expect(customer.getByRole('button', { name: '查看订单' })).toBeFocused()
    await expect(compose).toHaveValue('')
    await expect(customer.locator('.mc-log')).not.toContainText('小毯子')
    await compose.fill('明天下午三点到店，麻烦帮糯米准备单间。')
    await compose.press('Enter')
    await expect(customer.locator('.mc-meta')).toContainText('已发送')
    await expect(worker.locator('.mc-row-copy .mc-badge')).toHaveText('1')
    await picker(worker).click()
    await worker.getByRole('option', { name: orderName }).click()
    await expect(customer.locator('.mc-meta')).toContainText('已读')
    await worker.getByLabel('消息内容').fill('好的，我们会提前准备好房间。到店时请带上疫苗记录和常吃的猫粮。')
    await worker.getByLabel('消息内容').press('Enter')
    await expect(customer.locator('.mc-log')).toContainText('疫苗记录')
    await customer.context().setOffline(true)
    await customer.evaluate(() => window.chatSocket.close())
    await expect(customer.locator('.mc-connection')).toContainText('重新连接中')
    await compose.fill('收到，猫粮我会分装好带过来。')
    await compose.press('Enter')
    const retry = customer.locator('.mc-meta').getByRole('button', { name: '重试' })
    await expect(retry).toBeVisible()
    await worker.getByLabel('消息内容').fill('下午三点见！')
    await worker.getByLabel('消息内容').press('Enter')
    await expect(worker.locator('.mc-meta').last()).toContainText('已发送')
    await customer.context().setOffline(false)
    await expect(customer.locator('.mc-log')).toContainText('下午三点见！', { timeout: 12000 })
    await expect(customer.locator('.mc-connection')).toHaveText('已连接')
    await expect(customer.locator('.mc-log').getByText('下午三点见！', { exact: true })).toHaveCount(1)
    const history = '/chat/channels/' + orderTopic.id + '/messages'
    expect((await api('GET', history, client)).filter(m => m.content === '下午三点见！')).toHaveLength(1)
    await expect(worker.locator('.mc-meta').last()).toContainText('已读')
    await retry.click()
    await expect(worker.locator('.mc-log')).toContainText('收到，猫粮我会分装好带过来。')
    await expect(customer.locator('.mc-meta').last()).toContainText('已读')
    await customer.evaluate(() => {
      Object.defineProperty(document, 'hidden', { configurable: true, value: true })
      document.dispatchEvent(new Event('visibilitychange'))
    })
    await worker.getByLabel('消息内容').fill('好呀，到店后我们一起核对喂食量。')
    await worker.getByLabel('消息内容').press('Enter')
    await expect(worker.locator('.mc-meta').last()).toContainText('已发送')
    await expect(mirror.locator('.mc-row-copy .mc-badge')).toHaveText('1')
    await customer.waitForTimeout(450)
    expect((await api('GET', '/messages/unread-count', client)).chat).toBe(1)
    await customer.evaluate(() => {
      delete document.hidden
      document.dispatchEvent(new Event('visibilitychange'))
    })
    await expect(worker.locator('.mc-meta').last()).toContainText('已读')
    await expect(mirror.locator('.mc-row-copy .mc-badge')).toHaveCount(0)
    await customer.emulateMedia({ reducedMotion: 'reduce' })
    for (const width of [1440,1280,1024,768,390,320]) {
      await customer.setViewportSize({ width, height: 850 })
      await expect(customer.locator('.mc-compose')).toBeVisible()
      expect(await customer.locator('.mc-frame').evaluate(e => e.scrollWidth <= e.clientWidth)).toBeTruthy()
      if ([1280,390].includes(width)) await customer.screenshot({ path: info.outputPath('chat-' + width + '.png'), animations: 'disabled' })
    }
    await compose.fill('糯'.repeat(1000))
    await compose.press('Enter')
    await expect(worker.locator('.mc-log')).toContainText('糯'.repeat(1000))
    expect(await customer.locator('.mc-log').evaluate(e => e.scrollWidth <= e.clientWidth)).toBeTruthy()
    await customer.getByRole('button', { name: '返回消息列表' }).click()
    await expect(customer.locator('.mc-side')).toBeVisible()
    await customer.keyboard.press('Escape')
    await expect(customer.locator('.mc')).toHaveCount(0)
    await customer.setViewportSize({ width: 1280, height: 900 })
    await expect(customer.getByRole('button', { name: '联系机构' })).toBeFocused()
    await customer.getByRole('button', { name: '联系机构' }).click()
    await expect(compose).toHaveValue('保留咨询草稿')
    await customer.keyboard.press('Escape')
    await expect(customer.locator('.mc')).toHaveCount(0)
    const another = topics.find(t => t.orderId === orders[1])
    const path = '/chat/channels/' + another.id + '/messages'
    for (let i = 1; i <= 63; i++) {
      await api('POST', path, client, { requestId: randomUUID(), content: '第' + i + '条预约照护记录' })
    }
    await customer.goto('/account/orders/' + orders[1] + '#order-conversation')
    await expect(picker(customer)).toHaveAccessibleName(new RegExp('订单 #' + another.orderId + '(，|$)'))
    const log = customer.locator('.mc-log')
    await expect(log.locator('[data-id]')).toHaveCount(50)
    await log.evaluate(el => { el.scrollTop = 0 })
    await expect(log.locator('[data-id]')).toHaveCount(63)
    expect(await log.evaluate(el => el.scrollTop)).toBeGreaterThan(100)
    await customer.getByLabel('搜索联系人或消息').fill('第2条预约照护记录')
    await customer.locator('.mc-row-copy').first().click()
    await expect(customer.locator('.mc-target')).toBeInViewport()
    await expect(log.locator('[data-id]')).toHaveCount(36)
    await customer.locator('.mc-jump').click()
    await expect(log.getByText('第63条预约照护记录')).toBeInViewport()
    await picker(customer).press('Home')
    await customer.keyboard.press('Enter')
    await expect(picker(customer)).toHaveAccessibleName(/日常咨询/)
    await expect(compose).toHaveValue('')
    await expect(log).toContainText('小毯子')
    await customer.getByLabel('选择图片').setInputFiles([image, { ...image, name: 'second.png' }])
    await expect(log.locator('.mc-photo img')).toHaveCount(2)
    const photos = (await api('GET', '/chat/channels/' + cid + '/messages', client)).slice(-2)
    expect(photos.every(m => m.kind === 'IMAGE' && m.fileId)).toBeTruthy()
    expect(BigInt(photos[0].fileId) < BigInt(photos[1].fileId)).toBeTruthy()
    await expect(customer.locator('.mc-row-copy')).toContainText('[图片]')
    await customer.waitForTimeout(400)
    // Observe a quiet interval longer than both the previous 3 s chat refresh and the 5 s fallback.
    await expect(customer.locator('.mc-connection')).toHaveText('已连接')
    const reads = []
    customer.on('request', req => {
      if (/\/api\/v1\/(messages\/unread-count|chat\/)/.test(req.url())) reads.push(req.method())
    })
    await customer.waitForTimeout(5500)
    expect(reads).toEqual([])
    await api('PATCH', '/institution/staff/' + staff.id + '/status', owner, { disabled: true })
    await expect(worker).toHaveURL(/login/, { timeout: 18000 })
    expect(errors).toEqual([])
  } finally { await Promise.all(pages.map(p => p.close())) }
})
