import { expect, test } from '@playwright/test'
import { writeFile } from 'node:fs/promises'

const empty = { items: [], page: 1, pageSize: 20, total: 0 }
const pet = (id) => ({ id: String(id), name: `团子 ${id}`, species: 'CAT', status: 'ACTIVE' })
const order = (id) => ({
  id: String(id), orderNo: `PF-${id}`, petName: `团子 ${id}`, serviceName: '单间照护',
  institutionId: '1', institutionName: '爪爪小屋', serviceId: '1', petId: String(id),
  status: 'CONFIRMED', timeZone: 'Asia/Shanghai',
  checkIn: '2026-12-10', checkOut: '2026-12-11', nights: 1, nightlyPrice: '45.00', totalAmount: '45.00',
})
const list = (items) => ({ ...empty, items, total: items.length })
const payload = (data) => ({ json: { code: 'OK', data } })
const routes = '/api/v1'

async function fixture(page, role = 'CUSTOMER') {
  const handlers = new Map()
  await page.addInitScript(() => {
    sessionStorage.setItem('paw-neighbors.session', JSON.stringify({ token: 'page-entrance-fixture', expiresAt: Date.now() + 120_000 }))
    const nativeAnimate = Element.prototype.animate
    window.pageEntranceLog = []
    Element.prototype.animate = function (frames, timing) {
      const animation = nativeAnimate.call(this, frames, timing)
      if (this.matches('[data-page-enter]')) {
        window.pageEntranceLog.push({
          animation, timing, frames,
          group: this.dataset.pageEnter, path: location.pathname,
          inMain: !!this.closest('#main-content'), tag: this.tagName,
          text: this.textContent.trim().slice(0, 120),
        })
        if (window.freezePageEntrance) {
          animation.pause()
          animation.currentTime = 0
        }
      }
      return animation
    }
  })
  await page.route('**/api/v1/**', async (request) => {
    const url = new URL(request.request().url())
    const path = url.pathname.slice(routes.length)
    if (handlers.has(path)) return handlers.get(path)(request, url)
    if (path === '/me') return request.fulfill(payload({ id: '1', role, siteOwner: true, nickname: '动效测试' }))
    if (path === '/institution/profile') return request.fulfill(payload({ status: 'APPROVED' }))
    if (path === '/institution/services') return request.fulfill(payload(list([{ id: '1', name: '单间照护', status: 'ACTIVE', petSpecies: 'CAT', nightlyPrice: '45.00' }])))
    if (path === '/pets') return request.fulfill(payload(list(Array.from({ length: 8 }, (_, i) => pet(i + 1)))))
    if (path === '/orders' || path === '/institution/orders') return request.fulfill(payload(list([order(1), order(2)])))
    if (/^\/orders\/\d+$/.test(path)) return request.fulfill(payload({ order: order(path.split('/').at(-1)), timeline: [] }))
    if (path.endsWith('/unread-count')) return request.fulfill(payload({ count: 0 }))
    if (path.endsWith('/runs') || path.endsWith('/knowledge') || path.endsWith('/favorites')) return request.fulfill(payload(empty))
    return request.fulfill(payload(null))
  })
  return handlers
}

function holdResponse() {
  let release
  const waiting = new Promise(resolve => { release = resolve })
  return { wait: () => waiting, release }
}

const summary = (page) => page.evaluate(() => window.pageEntranceLog.map(({ animation, ...entry }) => ({
  ...entry, state: animation.playState,
})))
const clear = (page) => page.evaluate(() => { window.pageEntranceLog.length = 0 })
const navigate = (page, path) => page.evaluate(target => document.querySelector('#app').__vue_app__.config.globalProperties.$router.push(target)
  .then(() => undefined), path)
const title = (page, name) => page.getByRole('main').getByRole('heading', { name, exact: true })
const customerNav = (page, mobile = false) => page.getByRole('navigation', {
  name: mobile ? '用户工作区快捷导航' : '用户工作区导航', exact: true,
})
const nextPaint = (page) => page.evaluate(() => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve))))

test('customer navigation stages first content, caps stagger and keeps the chrome stable', async ({ page }) => {
  const handlers = await fixture(page)
  const orders = holdResponse()
  await page.goto('/account')
  await expect(title(page, '我的寄养')).toBeVisible()
  await expect(page.locator('.care-feature')).toBeVisible()
  expect(await summary(page)).toEqual([])
  const nav = await customerNav(page).elementHandle()
  handlers.set('/orders', async request => {
    await orders.wait()
    return request.fulfill(payload(list([order(1), order(2)])))
  })

  await customerNav(page).getByRole('link', { name: '预约' }).click()
  await expect(page.getByText('正在读取…')).toBeVisible()
  expect((await summary(page)).map(entry => entry.group)).toEqual(['shell', 'shell', 'shell'])
  orders.release()
  await expect.poll(async () => (await summary(page)).filter(entry => entry.group === 'row').map(entry => entry.timing.delay))
    .toEqual([0, 24])

  await customerNav(page).getByRole('link', { name: '宠物' }).click()
  await expect(title(page, '我的宠物')).toBeVisible()
  await expect(page.locator('.pet-cards > li')).toHaveCount(8)
  const pets = (await summary(page)).filter(entry => entry.path === '/account/pets')
  expect(pets.filter(entry => entry.group === 'row').map(entry => entry.timing.delay)).toEqual([0, 24, 48, 72, 96, 120])
  for (const entry of pets) {
    expect(entry.inMain).toBe(true)
    expect(entry.timing).toMatchObject({ duration: 220, easing: 'cubic-bezier(0.16, 1, 0.3, 1)' })
    expect(entry.frames[0]).toEqual({ opacity: 0.78, translate: '0 8px' })
  }
  expect(await nav.evaluate(node => node === document.querySelector('.customer-primary-nav') && !node.getAnimations({ subtree: true }).some(animation => animation.id === 'route-page-enter'))).toBe(true)

  const addPet = page.getByRole('button', { name: '新增宠物' })
  await addPet.focus()
  await expect(addPet).toBeFocused()
  expect(await page.locator('#main-content').evaluate(main => main.getAnimations({ subtree: true }).filter(animation => animation.id === 'route-page-enter').length)).toBe(0)
  const count = (await summary(page)).length
  await page.keyboard.press('Enter')
  await expect(page.getByRole('dialog')).toBeVisible()
  expect(await summary(page)).toHaveLength(count)

  await page.reload()
  await expect(page.locator('.pet-cards > li')).toHaveCount(8)
  expect(await summary(page)).toEqual([])
})

test('a cancelled visit cannot animate late data, and an error does not rearm on retry', async ({ page }) => {
  const handlers = await fixture(page)
  const first = holdResponse()
  const started = holdResponse()
  await page.goto('/account')
  await expect(page.locator('.care-feature')).toBeVisible()
  handlers.set('/orders', async request => {
    started.release()
    await first.wait()
    return request.fulfill(payload(list([order(1)])))
  })
  await navigate(page, '/account/orders')
  await started.wait()
  await expect(page.getByText('正在读取…')).toBeVisible()
  await navigate(page, '/account/pets')
  await expect(page.locator('.pet-cards')).toBeVisible()
  first.release()
  await nextPaint(page)
  expect((await summary(page)).filter(entry => entry.path === '/account/orders' && entry.group === 'row')).toEqual([])

  handlers.set('/orders', (request) => request.fulfill({ status: 503, json: { code: 'FAILED', message: '模拟读取失败' } }))
  await clear(page)
  await navigate(page, '/account/orders')
  await expect(page.getByRole('alert')).toContainText('模拟读取失败')
  handlers.set('/orders', request => request.fulfill(payload(list([order(2)]))))
  await page.getByRole('button', { name: '重试' }).click()
  await expect(page.locator('.customer-order-card')).toHaveCount(1)
  expect((await summary(page)).map(entry => entry.group)).toEqual(['shell', 'shell', 'shell'])
})

test('changing filters while the first result is pending cannot turn the filter result into an entrance', async ({ page }) => {
  const handlers = await fixture(page)
  const first = holdResponse()
  await page.goto('/account')
  await expect(page.locator('.care-feature')).toBeVisible()
  handlers.set('/orders', async (request, url) => {
    if (url.searchParams.get('group') === 'all') await first.wait()
    return request.fulfill(payload(list([order(1)])))
  })
  await navigate(page, '/account/orders')
  await expect(page.getByText('正在读取…')).toBeVisible()
  await page.getByRole('link', { name: '即将入住' }).click()
  await expect(page.locator('.customer-order-card')).toHaveCount(1)
  first.release()
  expect((await summary(page)).map(entry => entry.group)).toEqual(['shell', 'shell', 'shell'])
})

test('query, pagination, hash and duplicate navigations do not animate; detail and history visits do', async ({ page }) => {
  const handlers = await fixture(page)
  handlers.set('/orders', (request, url) => request.fulfill(payload({
    ...list([order(1), order(2)]), total: 4, pageSize: 2, page: Number(url.searchParams.get('page')) || 1,
  })))
  await page.goto('/account/orders')
  await expect(page.locator('.customer-order-card')).toHaveCount(2)
  await page.getByRole('link', { name: '即将入住' }).click()
  await expect(page).toHaveURL(/group=upcoming/)
  await page.getByRole('link', { name: '下一页' }).click()
  await expect(page).toHaveURL(/page=2/)
  expect(await summary(page)).toEqual([])

  await navigate(page, '/account/orders/1')
  await expect(page.locator('.order-overview')).toContainText('团子 1')
  await expect.poll(async () => (await summary(page)).filter(entry => entry.group === 'body').length).toBeGreaterThan(0)
  await clear(page)
  await navigate(page, '/account/orders/1#order-actions')
  await navigate(page, '/account/orders/1#order-actions')
  await nextPaint(page)
  expect(await summary(page)).toEqual([])

  await navigate(page, '/account/orders/2')
  await expect(page.locator('.order-overview')).toContainText('团子 2')
  await expect.poll(async () => (await summary(page)).some(entry => entry.path === '/account/orders/2')).toBe(true)
  await clear(page)
  await page.goBack()
  await expect(page.locator('.order-overview')).toContainText('团子 1')
  await expect.poll(async () => (await summary(page)).some(entry => entry.path === '/account/orders/1')).toBe(true)
  await clear(page)
  await page.goForward()
  await expect(page.locator('.order-overview')).toContainText('团子 2')
  await expect.poll(async () => (await summary(page)).some(entry => entry.path === '/account/orders/2')).toBe(true)
})

test('institution tables animate only the active responsive rows', async ({ page }) => {
  await fixture(page, 'INSTITUTION')
  await page.goto('/institution/dashboard')
  await expect(title(page, '机构工作台')).toBeVisible()
  await navigate(page, '/institution/orders')
  await expect.poll(async () => (await summary(page)).filter(entry => entry.group === 'row').map(entry => entry.tag)).toEqual(['TR', 'TR'])

  await page.setViewportSize({ width: 390, height: 844 })
  await navigate(page, '/institution/services')
  await expect(title(page, '寄养套餐')).toBeVisible()
  await clear(page)
  await navigate(page, '/institution/orders')
  await expect.poll(async () => (await summary(page)).filter(entry => entry.group === 'row').map(entry => entry.tag)).toEqual(['LI', 'LI'])
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
})

test('automatic queue selection does not animate provisional rows or replay the institution dashboard', async ({ page }) => {
  const handlers = await fixture(page, 'INSTITUTION')
  handlers.set('/institution/dashboard/fulfillment', (request, url) => request.fulfill(payload({
    today: '2026-12-11', generatedAt: '2026-12-11T00:00:00Z', timeZone: 'Asia/Shanghai',
    counts: { checkIns: 1, dailyRecords: 0, checkOuts: 1, awaitingConfirmation: 0, awaitingPayment: 0, overdueCheckOuts: 1 },
    orders: list([order(url.searchParams.get('queue') === 'CHECK_OUT' ? 2 : 1)]),
  })))
  await page.goto('/institution/orders')
  await expect(title(page, '寄养预约')).toBeVisible()
  await navigate(page, '/institution/dashboard')
  await expect(page).toHaveURL('/institution/dashboard?queue=CHECK_OUT')
  await expect(page.locator('.fulfillment-rows')).toContainText('团子 2')
  const played = await summary(page)
  expect(played.filter(entry => entry.group === 'shell' && entry.text.includes('机构工作台'))).toHaveLength(1)
  expect(played.filter(entry => entry.group === 'body')).toHaveLength(1)
  expect(played.filter(entry => entry.group === 'row')).toHaveLength(0)
})

test('refreshing finance rows retains an open detail and does not replay the entrance', async ({ page }) => {
  const handlers = await fixture(page)
  let amount = '45.00'
  handlers.set('/wallet/ledger', (request) => request.fulfill(payload(list([{
    id: '1', businessType: 'ORDER_SETTLEMENT', status: 'COMPLETED', direction: 'CREDIT', amount,
    paidAmount: amount, refundedAmount: '0.00', commissionAmount: '5.00', institutionAmount: '40.00',
    createdAt: '2026-12-11T00:00:00Z',
  }]))))
  await page.goto('/account')
  await expect(title(page, '我的寄养')).toBeVisible()
  await navigate(page, '/account/wallet')
  const row = page.locator('.finance-row')
  await expect(row).toHaveCount(1)
  await expect.poll(async () => (await summary(page)).filter(entry => entry.group === 'row').length).toBe(1)
  await row.getByText('结算明细').click()
  const details = row.locator('details')
  await expect(details).toHaveAttribute('open', '')
  await clear(page)
  amount = '47.00'
  await page.locator('.finance-ledger').getByRole('button', { name: '刷新', exact: true }).click()
  await expect(details).toContainText('47.00')
  await expect(details).toHaveAttribute('open', '')
  expect(await summary(page)).toEqual([])
})

test('admin nested routes play a single sequence without swapping the workspace', async ({ page }) => {
  await fixture(page, 'ADMIN')
  await page.goto('/admin/dashboard')
  await expect(title(page, '管理看板')).toBeVisible()
  const sidebar = await page.getByRole('navigation', { name: '工作区导航' }).elementHandle()
  await navigate(page, '/admin/assistant/runs')
  await expect(title(page, '客服运行记录')).toBeVisible()
  await expect(page.getByText('没有符合条件的记录')).toBeVisible()
  expect((await summary(page)).map(entry => [entry.inMain, entry.group])).toEqual([[true, 'shell'], [true, 'shell']])
  await clear(page)
  await navigate(page, '/admin/assistant/knowledge')
  await expect(title(page, '客服知识库')).toBeVisible()
  expect((await summary(page)).map(entry => entry.group)).toEqual(['shell', 'shell'])
  expect(await sidebar.evaluate(node => node === document.querySelector('nav[aria-label="工作区导航"]'))).toBe(true)
})

test('reduced motion leaves async content visible without playing the route effect', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await fixture(page)
  await page.goto('/account')
  await customerNav(page, true).getByRole('link', { name: '预约' }).click()
  await expect(page.locator('.customer-order-card')).toHaveCount(2)
  await customerNav(page, true).getByRole('link', { name: '宠物' }).click()
  await expect(page.locator('.pet-cards > li')).toHaveCount(8)
  expect(await summary(page)).toEqual([])
  await expect(page.locator('.pet-cards > li').first()).toHaveCSS('translate', 'none')
})

for (const [label, width, reducedMotion] of [
  ['desktop', 1280, 'no-preference'],
  ['mobile', 390, 'no-preference'],
  ['mobile-reduced', 390, 'reduce'],
]) {
  test(`staged results and empty states stay readable on ${label}`, async ({ page }, info) => {
    const captures = process.env.E2E_PAGE_ENTRANCE_SCREENSHOTS
    const screenshot = (step) => captures && page.screenshot({ path: info.outputPath(`${step}.png`) })
    await page.setViewportSize({ width, height: 844 })
    await page.emulateMedia({ reducedMotion })
    const handlers = await fixture(page)
    const orders = holdResponse()
    const pets = holdResponse()
    await page.goto('/account')
    await expect(page.locator('.care-feature')).toBeVisible()
    await screenshot('01-before')
    if (captures) await page.evaluate(() => { window.freezePageEntrance = true })

    handlers.set('/orders', async (request) => {
      await orders.wait()
      return request.fulfill(payload(list([order(1), order(2)])))
    })
    handlers.set('/pets', async (request) => {
      await pets.wait()
      return request.fulfill(payload(empty))
    })
    await customerNav(page, width === 390).getByRole('link', { name: '预约' }).click()
    await expect(page.getByText('正在读取…')).toBeVisible()
    await screenshot('02-shell-first')
    if (captures) await page.evaluate(() => window.pageEntranceLog.forEach(({ animation }) => { animation.currentTime = 150 }))
    await screenshot('03-shell-middle')
    orders.release()
    await expect(page.locator('.customer-order-card')).toHaveCount(2)
    await screenshot('04-content-first')
    if (captures) {
      const sample = (time) => page.evaluate(value => window.pageEntranceLog.forEach(({ animation, group }) => {
        animation.currentTime = group === 'row' ? value : 340
      }), time)
      await sample(36)
      await screenshot('05-content-stagger')
      await sample(232)
      await screenshot('06-content-last')
      await page.evaluate(() => window.pageEntranceLog.forEach(({ animation }) => { animation.finish() }))
      await screenshot('07-settled')
      await writeFile(info.outputPath('report.json'), JSON.stringify({
        viewport: { width, height: 844 }, reducedMotion, rowSamplesMs: [0, 36, 232],
        timings: (await summary(page)).map(({ group, timing }) => ({ group, ...timing })),
        limitations: ['Mocked session and data', 'Deterministically sampled frames, not wall-clock performance measurements'],
      }, null, 2))
    }

    await clear(page)
    await customerNav(page, width === 390).getByRole('link', { name: '宠物' }).click()
    await expect(page.getByText('正在读取…')).toBeVisible()
    pets.release()
    await expect(page.getByRole('heading', { name: '暂无宠物资料' })).toBeVisible()
    await screenshot('08-pets-empty')
    expect((await summary(page)).map(entry => entry.group)).toEqual(reducedMotion === 'reduce' ? [] : ['shell', 'shell'])
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  })
}
