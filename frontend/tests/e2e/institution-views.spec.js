import { expect, test } from '@playwright/test'

const profile = {
  id: '73', name: '河畔寄养', status: 'APPROVED', timeZone: 'Asia/Shanghai',
  contactName: '林店长', contactPhone: '13800000000', description: '独立活动区',
  cityCode: '310101', address: '人民路 8 号', coordinateSystem: 'GCJ02', longitude: 121.48, latitude: 31.23,
  openingHours: { MON: '09:00-18:00', TUE: '09:00-24:00', WED: 'CLOSED', THU: 'CLOSED', FRI: 'CLOSED', SAT: 'CLOSED', SUN: 'CLOSED' },
}
const image = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=', 'base64')

async function fixture(page, role, handler) {
  if (role) await page.addInitScript(() => {
    sessionStorage.setItem('paw-neighbors.session', JSON.stringify({ token: 'views-test', expiresAt: Date.now() + 120_000 }))
  })
  await page.route('**/api/v1/**', route => {
    const path = new URL(route.request().url()).pathname.slice('/api/v1'.length)
    const reply = data => route.fulfill({ json: { code: 'OK', data } })
    if (path === '/me') return reply({ id: '1', nickname: '测试账号', role, siteOwner: true })
    if (path.endsWith('unread-count')) return reply({ count: 0 })
    if (path.includes('/media/')) return route.fulfill({ body: image, contentType: 'image/png' })
    if (path.endsWith('/reviews')) return reply({ items: [], total: 0, page: 1, pageSize: 20 })
    return handler(path, route, reply)
  })
}

test('public gallery, local service filter and confirmed dates work together on mobile', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await fixture(page, null, (path, route, reply) => {
    if (path.endsWith('/availability')) return reply({ bookable: false, days: [
      { stayDate: '2027-02-02', open: true, available: 3 }, { stayDate: '2027-02-03', open: false, available: 0 },
    ] })
    return reply({ ...profile, ratingCount: 0, environmentImages: ['/api/v1/institutions/73/media/8', '/api/v1/institutions/73/media/9'],
      services: [
        { id: '5', name: '独立房', petSpecies: 'CAT', nightlyPrice: '99.00',
          environmentImages: ['/api/v1/services/5/media/51', '/api/v1/services/5/media/52'],
          foodImages: ['/api/v1/services/5/media/53', '/api/v1/services/5/media/54'] },
        { id: '6', name: '庭院房', petSpecies: 'DOG', nightlyPrice: '65.00' },
      ] })
  })
  await page.goto('/institutions/73')
  await expect(page.getByRole('img', { name: '河畔寄养 环境照片 1' })).toBeVisible()
  await page.getByRole('button', { name: '放大查看环境照片' }).click()
  const viewer = page.getByRole('dialog')
  await page.keyboard.press('ArrowRight')
  await expect(viewer.getByRole('img', { name: '河畔寄养 环境照片 2' })).toBeVisible()
  await page.keyboard.press('Escape')
  await expect(viewer).toBeHidden()
  await page.getByRole('button', { name: '查看独立房环境照片第 1 张' }).click()
  const packageViewer = page.getByRole('dialog', { name: '独立房 环境与饮食图片' })
  await expect(packageViewer).toBeVisible()
  await expect(packageViewer.getByRole('img', { name: '独立房 环境照片 1' })).toBeVisible()
  if (process.env.E2E_PACKAGE_SCREENSHOTS) {
    await page.screenshot({ path: process.env.E2E_PACKAGE_SCREENSHOTS + '/institution-package-gallery-mobile.png' })
  }
  await packageViewer.getByRole('button', { name: /饮食图片/ }).click()
  await expect(packageViewer.getByRole('img', { name: '独立房 饮食图片 1' })).toBeVisible()
  await page.keyboard.press('ArrowRight')
  await expect(packageViewer.getByRole('img', { name: '独立房 饮食图片 2' })).toBeVisible()
  await page.keyboard.press('Escape')
  await expect(packageViewer).toBeHidden()
  const search = page.getByLabel('搜索寄养服务')
  await search.fill('没有')
  await page.getByRole('button', { name: '清除搜索' }).click()
  await expect(page.getByRole('link', { name: '预约准备' })).toHaveCount(2)
  await search.fill('猫')
  await page.getByLabel('入住日期').fill('2027-02-02')
  await page.getByRole('button', { name: '查看可用量' }).click()
  await expect(page.getByText('请选择入住和离店日期。')).toBeVisible()
  await page.getByLabel('离店日期').fill('2027-02-04')
  await page.getByRole('button', { name: '查看可用量' }).click()
  await expect(page.getByText('2027-02-03 · 未开放')).toBeVisible()
  await expect(page.getByRole('link', { name: '预约准备' })).toHaveAttribute('href', '/account/booking/5?checkIn=2027-02-02&checkOut=2027-02-04')
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth)).toBe(true)
})

test('profile edits preserve approved location and save previewed photos separately', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 960 })
  let saved, media
  await fixture(page, 'INSTITUTION', (path, route, reply) => {
    if (path === '/institution/profile') {
      if (route.request().method() === 'PUT') saved = route.request().postDataJSON()
      return reply({ ...profile, ...saved })
    }
    if (path === '/media') return reply({ id: '98' })
    if (path.endsWith('/environment-media')) {
      media = route.request().postDataJSON()
      return reply({ environmentImages: ['/media/98'] })
    }
    return reply(null)
  })
  await page.goto('/institution/profile')
  await expect(page.getByLabel('时区', { exact: true })).toHaveAttribute('readonly', '')
  const basics = page.locator('#profile-basics')
  const hours = page.locator('#profile-hours')
  await expect(basics).not.toHaveCSS('background-color', 'rgba(0, 0, 0, 0)')
  await expect.poll(async () => (await hours.boundingBox()).x > (await basics.boundingBox()).x).toBe(true)
  await page.setViewportSize({ width: 390, height: 844 })
  await expect.poll(async () => (await hours.boundingBox()).y > (await basics.boundingBox()).y).toBe(true)
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth)).toBe(true)
  await page.getByLabel('机构介绍').fill('猫咪单间')
  await page.getByRole('button', { name: '工作日营业' }).click()
  await expect(page.getByText('每周营业 5 天')).toBeVisible()
  await page.getByRole('button', { name: '保存资料' }).click()
  await expect(page.getByText('机构资料已保存。')).toBeVisible()
  expect(saved).toMatchObject({ address: profile.address, longitude: '121.48', latitude: '31.23', timeZone: profile.timeZone,
    description: '猫咪单间', openingHours: { TUE: '09:00-24:00', WED: '09:00-18:00', SAT: 'CLOSED' } })
  await page.getByLabel('添加环境照片').setInputFiles({ name: 'room.png', mimeType: 'image/png', buffer: image })
  await expect(page.getByRole('img', { name: 'room.png' })).toBeVisible()
  expect(media).toBeUndefined()
  await page.getByRole('button', { name: '保存环境照片' }).click()
  await expect(page.getByText('环境照片已保存。')).toBeVisible()
  expect(media).toEqual({ fileIds: ['98'] })
})

test('package images upload on save, preview both groups and retry without re-uploading', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 1000 })
  const uploads = []
  const saves = []
  let successfulUploads = 0
  let failMeal = true
  const service = {
    id: '9', name: '独栋猫屋', petSpecies: 'CAT', nightlyPrice: '88.00', defaultCapacity: 2, description: '含独立活动区',
    status: 'INACTIVE', bookableDays: 0, cancellationRuleOverride: null,
    environmentImages: ['/api/v1/media/91'], foodImages: ['/api/v1/media/92'],
  }
  const uploadedImages = (fileIds) => fileIds.map(id => '/api/v1/media/' + id)
  await fixture(page, 'INSTITUTION', async (path, route, reply) => {
    if (path === '/institution/profile') return reply({ ...profile, status: 'APPROVED' })
    if (path === '/institution/services/9' && route.request().method() === 'GET') return reply(service)
    if (path === '/institution/services/9' && route.request().method() === 'PUT') {
      const body = route.request().postDataJSON()
      saves.push(body)
      return reply({
        ...service, ...body,
        environmentImages: uploadedImages(body.environmentFileIds),
        foodImages: uploadedImages(body.foodFileIds),
      })
    }
    if (path === '/media' && route.request().method() === 'POST') {
      const body = route.request().postDataBuffer().toString('utf8')
      const file = /filename="([^"]+)"/.exec(body)?.[1]
      uploads.push({ file, body })
      if (file === 'meal.png' && failMeal) {
        failMeal = false
        return route.fulfill({ status: 503, json: { code: 'UPLOAD_FAILED', message: '图片上传失败，请重试。' } })
      }
      successfulUploads += 1
      return reply({ id: String(100 + successfulUploads) })
    }
    return reply(null)
  })
  await page.goto('/institution/services/9/edit')
  await expect(page.getByRole('heading', { name: '环境与饮食' })).toBeVisible()
  await expect(page.locator('.pkg-photo-heading').filter({ hasText: '环境照片' })).toContainText('1 / 6')
  await expect(page.locator('.pkg-photo-heading').filter({ hasText: '饮食图片' })).toContainText('1 / 6')
  await page.getByLabel('添加环境照片').setInputFiles({ name: 'room.png', mimeType: 'image/png', buffer: image })
  await page.getByLabel('添加饮食图片').setInputFiles({ name: 'meal.png', mimeType: 'image/png', buffer: image })
  await expect(page.locator('.pkg-photo-heading').filter({ hasText: '环境照片' })).toContainText('2 / 6')
  await expect(page.locator('.pkg-photo-heading').filter({ hasText: '饮食图片' })).toContainText('2 / 6')
  await expect(page.locator('.pkg-preview-media')).toContainText('环境照片')
  await expect(page.locator('.pkg-preview-media')).toContainText('饮食图片')
  expect(uploads).toHaveLength(0)
  expect(saves).toHaveLength(0)
  if (process.env.E2E_PACKAGE_SCREENSHOTS) {
    await page.screenshot({ path: process.env.E2E_PACKAGE_SCREENSHOTS + '/package-edit-desktop.png', fullPage: true })
  }

  await page.getByRole('button', { name: '保存套餐' }).click()
  await expect(page.getByText('图片上传失败，请重试。')).toBeVisible()
  await expect.poll(() => uploads.length).toBe(2)
  expect(saves).toHaveLength(0)
  await page.getByRole('button', { name: '保存套餐' }).click()
  await expect(page.getByText('套餐已保存。')).toBeVisible()
  await expect.poll(() => saves.length).toBe(1)
  expect(saves[0]).toMatchObject({ environmentFileIds: ['91', '101'], foodFileIds: ['92', '102'] })
  expect(uploads.map(item => item.file)).toEqual(['room.png', 'meal.png', 'meal.png'])
  expect(uploads.every(item => item.body.includes('SERVICE_PACKAGE_IMAGE'))).toBe(true)

  await page.getByRole('button', { name: '移除环境照片 1' }).click()
  await page.getByRole('button', { name: '保存套餐' }).click()
  await expect.poll(() => saves.length).toBe(2)
  expect(saves[1].environmentFileIds).toEqual(['101'])
  await expect(page.locator('.pkg-photo-heading').filter({ hasText: '环境照片' })).toContainText('1 / 6')
})

test('package image groups stack in the narrow editor', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await fixture(page, 'INSTITUTION', (path, route, reply) => {
    if (path === '/institution/profile') return reply({ ...profile, status: 'APPROVED' })
    if (path === '/institution/services/9') return reply({
      id: '9', name: '独栋猫屋', petSpecies: 'CAT', nightlyPrice: '88.00', defaultCapacity: 2,
      description: '含独立活动区', status: 'INACTIVE', bookableDays: 0, cancellationRuleOverride: null,
      environmentImages: ['/api/v1/media/91'], foodImages: ['/api/v1/media/92'],
    })
    return reply(null)
  })
  await page.goto('/institution/services/9/edit')
  await expect(page.getByRole('heading', { name: '环境与饮食' })).toBeVisible()
  const groups = page.locator('.pkg-photo-group')
  await expect(groups).toHaveCount(2)
  const first = await groups.nth(0).boundingBox()
  const second = await groups.nth(1).boundingBox()
  expect(second.y).toBeGreaterThan(first.y + first.height - 1)
  const form = await page.locator('.pkg-editor > fieldset').boundingBox()
  const preview = await page.locator('.pkg-preview').boundingBox()
  expect(preview.y).toBeGreaterThan(form.y + form.height - 1)
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth)).toBe(true)
  if (process.env.E2E_PACKAGE_SCREENSHOTS) {
    await page.screenshot({ path: process.env.E2E_PACKAGE_SCREENSHOTS + '/package-edit-mobile.png', fullPage: true })
  }
})

test('admin navigation reopens the submitted profile without changing the decision draft', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await fixture(page, 'ADMIN', (path, route, reply) => reply({
    id: '8', submissionNo: 1, reviewType: 'ONBOARDING', status: 'PENDING',
    submittedAt: '2026-06-01T06:00:00Z', profileSnapshot: profile, documents: [],
  }))
  await page.goto('/admin/institution-reviews/8')
  await page.getByLabel('审核说明').fill('核实营业时间')
  await page.getByRole('button', { name: /送审快照/ }).click()
  await expect(page.getByText('每周营业 2 天')).toBeHidden()
  await page.getByRole('button', { name: '机构资料', exact: true }).click()
  await expect(page.locator('#review-profile')).toBeFocused()
  await expect(page.getByText('每周营业 2 天')).toBeVisible()
  await expect(page.getByText('本次送审未附带资质材料。')).toBeVisible()
  await expect(page.getByLabel('审核说明')).toHaveValue('核实营业时间')
})
