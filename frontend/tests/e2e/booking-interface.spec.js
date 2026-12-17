import { expect, test } from '@playwright/test'

const day = offset => new Date(Date.now() + (8 + offset * 24) * 3600000).toISOString().slice(0, 10)
const money = { nightlyPrice: '80.00', cancellationRule: { beforeCheckInRatio: 1, afterCheckInRatio: .5 } }
const image = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=', 'base64')

test('date selection and quotes stay usable at all target widths', async ({ page }, info) => {
  await page.addInitScript(() => sessionStorage.setItem('paw-neighbors.session',
    JSON.stringify({ token: 'booking-fixture', expiresAt: Date.now() + 120000 })))
  let unblock
  const firstQuote = new Promise(resolve => { unblock = resolve })
  let calls = 0
  let renewal
  await page.route('**/api/v1/**', async route => {
    const { pathname, searchParams } = new URL(route.request().url())
    let data = null
    if (pathname.includes('/media/')) {
      await route.fulfill({ body: image, contentType: 'image/png' })
      return
    }
    if (pathname === '/api/v1/me') data = { id: '100', nickname: '小林', role: 'CUSTOMER' }
    if (pathname.endsWith('unread-count')) data = { count: 0 }
    if (pathname === '/api/v1/services/1') data = {
      ...money, institutionId: '1', name: '猫咪独立房', petSpecies: 'CAT',
      environmentImages: ['/api/v1/services/1/media/101'], foodImages: ['/api/v1/services/1/media/102'],
    }
    if (pathname === '/api/v1/institutions/1') data = { name: '云栖猫舍', timeZone: 'Asia/Shanghai' }
    if (pathname === '/api/v1/pets') data = { total: 1, items: [{ id: '8', species: 'CAT', name: '团团', breed: '狸花',
      specialCareNotes: '请将晚饭分两次喂。' }] }
    if (pathname.endsWith('/availability')) {
      const start = Date.parse(searchParams.get('checkIn'))
      data = { days: Array.from({ length: 14 }, (_, i) => ({ stayDate: new Date(start + i * 86400000).toISOString().slice(0, 10),
        open: i !== 1, available: i === 2 ? 0 : 2 })) }
    }
    if (pathname.endsWith('/orders/quote')) {
      const input = route.request().postDataJSON()
      calls++
      if (calls === 1) await firstQuote
      const nights = (Date.parse(input.checkOut) - Date.parse(input.checkIn)) / 86400000
      data = { ...input, ...money, nights, totalAmount: (80 * nights).toFixed(2), timeZone: 'Asia/Shanghai', quoteRevision: '1'.repeat(64) }
    }
    if (pathname === '/api/v1/orders' && route.request().method() === 'POST') {
      renewal = route.request().postDataJSON()
      data = { id: '42', totalAmount: '80.00' }
    }
    await route.fulfill({ json: { code: 'OK', data } }).catch(error => {
      // Chromium can close an intercepted request when the previous quote is aborted.
      if (!/closed|cancel|interception/i.test(error.message)) throw error
    })
  })
  await page.goto('/account/booking/1')
  await page.getByRole('button', { name: /查看环境与饮食图片/ }).click()
  const packageImages = page.getByRole('dialog', { name: '猫咪独立房 环境与饮食图片' })
  await expect(packageImages.getByRole('img', { name: '猫咪独立房 环境照片 1' })).toBeVisible()
  if (process.env.E2E_PACKAGE_SCREENSHOTS) {
    await page.screenshot({ path: process.env.E2E_PACKAGE_SCREENSHOTS + '/booking-package-gallery.png' })
  }
  await page.keyboard.press('Escape')
  await expect(packageImages).toBeHidden()
  const pet = page.getByRole('radio', { name: '团团' })
  await pet.focus()
  await page.keyboard.press('Space')
  await expect(pet).toBeChecked()
  await expect(page.getByRole('button', { name: `${day(1)}，未开放` })).toBeDisabled()
  await expect(page.getByRole('button', { name: `${day(2)}，剩余 0 个名额` })).toBeDisabled()
  const arrival = page.getByRole('button', { name: `${day(3)}，剩余 2 个名额` })
  await arrival.focus()
  await page.keyboard.press('Enter')
  await expect(page.getByText('选择离店日')).toBeVisible()
  await page.getByRole('button', { name: '后两周' }).click()
  await page.getByRole('button', { name: `${day(14)}，剩余 2 个名额` }).click()
  await expect.poll(() => calls).toBe(1)
  await page.getByLabel('离店日期').fill(day(15))
  await expect(page.getByRole('button', { name: '提交预约' })).toBeVisible()
  unblock()
  await expect(page.locator('.booking-submit')).toContainText('¥960.00')
  for (const width of [360, 390, 768, 1440]) {
    await page.setViewportSize({ width, height: 860 })
    await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    const submit = page.getByRole('button', { name: '提交预约' })
    const bottom = page.getByRole('navigation', { name: '用户工作区快捷导航' })
    if (await bottom.isVisible()) expect((await submit.boundingBox()).y + (await submit.boundingBox()).height)
      .toBeLessThanOrEqual((await bottom.boundingBox()).y)
    if (process.env.E2E_BOOKING_SCREENSHOTS) await page.screenshot({ path: info.outputPath(`booking-${width}.png`) })
  }
  await page.goto(`/account/booking/1?previousOrderId=41&petId=8&checkIn=${day(3)}`)
  await expect(page.getByRole('heading', { name: '申请续住' })).toBeVisible()
  await expect(page.getByRole('radio', { name: '团团' })).toBeDisabled()
  await expect(page.getByLabel('入住日期')).toHaveAttribute('readonly', '')
  await page.getByLabel('离店日期').fill(day(4))
  await page.getByRole('button', { name: '提交预约' }).click()
  await expect.poll(() => renewal?.previousOrderId).toBe('41')
  expect(renewal.checkIn).toBe(day(3))
})
