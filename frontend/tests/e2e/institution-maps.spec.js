import { expect, test } from '@playwright/test'
import { stubAmap } from './amap-fixture'

const initialLocation = { address: '原公开地址', cityCode: '310101', longitude: 121.48, latitude: 31.23, coordinateSystem: 'GCJ02' }
const nextLocation = { ...initialLocation, address: '上海市黄浦区临江路 12 号', longitude: 121.49 }
const institution = { id: '91', name: '小猫寄养', status: 'APPROVED', timeZone: 'Asia/Shanghai', ...initialLocation }
const item = { ...institution, minNightlyPrice: '86.50', ratingCount: 0 }
const review = { id: '20', submissionNo: 2, submittedAt: '2026-07-01T06:00:00Z', reviewType: 'LOCATION_CHANGE',
  status: 'PENDING', profileSnapshot: { ...institution, ...nextLocation }, previousLocation: initialLocation, documents: [] }

async function mockApi(page, role, handler) {
  if (role) await page.addInitScript(() => {
    sessionStorage.setItem('paw-neighbors.session', JSON.stringify({ token: 'maps-test-session', expiresAt: Date.now() + 120_000 }))
  })
  await page.route('**/api/v1/**', (route) => {
    const url = new URL(route.request().url())
    const path = url.pathname.replace('/api/v1', '')
    const reply = (data) => route.fulfill({ json: { code: 'OK', data } })
    if (path === '/me') return reply({ id: '1', role, nickname: '地图测试', siteOwner: true })
    if (path === '/institution/profile') return reply(institution)
    if (path.endsWith('/unread-count')) return reply({ count: 0 })
    return handler(route, path, url, reply)
  })
}

test('desktop map follows the page without recentering, preserves filters, and opens keyboard-accessible previews', async ({ page }, testInfo) => {
  const searches = []
  const future = (days) => new Date(Date.now() + days * 86_400_000).toISOString().slice(0, 10)
  const date = { checkIn: future(4), checkOut: future(5) }
  await page.setViewportSize({ width: 1440, height: 920 })
  await stubAmap(page)
  await mockApi(page, null, (_route, path, url, reply) => {
    if (path === '/institutions') {
      searches.push(url.searchParams)
      const pageNumber = Number(url.searchParams.get('page'))
      return reply({ items: [pageNumber === 2 ? { ...item, id: '92', name: '第二页寄养' } : item,
        { ...item, id: '90', name: '历史机构', coordinateSystem: 'LEGACY_UNVERIFIED' }],
      page: pageNumber, pageSize: 20, total: 22 })
    }
    return reply({ ...institution, description: '测试寄养机构', services: [], environmentImages: [] })
  })
  await page.goto('/institutions?keyword=猫&petSpecies=CAT&' + new URLSearchParams(date))
  await page.getByRole('button', { name: '显示地图' }).click()
  const marker = page.getByRole('button', { name: /小猫寄养.*86.5/ })
  await expect(marker).toBeVisible()
  const mapZoom = () => page.evaluate(() => window.__amapTest.maps[0].zoom)
  const startZoom = await mapZoom()
  await page.getByRole('button', { name: '放大地图' }).click()
  await expect.poll(mapZoom).toBe(startZoom + 1)
  await page.getByRole('button', { name: '缩小地图' }).click()
  await expect.poll(mapZoom).toBe(startZoom)
  await page.getByRole('button', { name: '回到初始视野' }).click()
  await expect(page.getByText('拖动平移，滚轮或双指缩放')).toBeVisible()
  await page.screenshot({ path: testInfo.outputPath('desktop-map.png') })
  await expect(page.locator('.institution-map-marker')).toHaveCount(1)
  await expect(page.getByRole('link', { name: '历史机构' })).toBeVisible()
  const card = page.getByRole('link', { name: '小猫寄养', exact: true })
  await card.focus()
  await expect(marker).toHaveClass(/is-highlighted/)
  await marker.focus()
  await expect(page.locator('.map-highlighted').getByRole('link', { name: '小猫寄养' })).toBeVisible()
  await marker.press('Enter')
  const preview = page.getByRole('dialog', { name: '小猫寄养' })
  await expect(preview).toBeVisible()
  await expect(preview.getByRole('link', { name: '查看完整主页与评价' })).toHaveAttribute('href', new RegExp('checkIn=' + date.checkIn))
  await preview.getByRole('button', { name: '关闭' }).click()
  await expect(marker).toBeFocused()

  await page.getByRole('link', { name: '下一页' }).click()
  await expect(page.getByRole('button', { name: /第二页寄养.*86.5/ })).toBeVisible()
  expect(await page.evaluate(() => window.__amapTest.moves.length)).toBe(2)
  await page.evaluate(() => window.__amapTest.maps[0].emit('moveend'))
  expect(searches).toHaveLength(2)
  await page.getByRole('button', { name: '搜索此区域' }).click()
  await expect(page.getByRole('button', { name: '移除筛选 地图区域' })).toBeVisible()
  await expect.poll(() => Object.fromEntries(searches.at(-1))).toMatchObject({
    page: '1', west: '121.430000', south: '31.200000', east: '121.540000', north: '31.270000',
    keyword: '猫', petSpecies: 'CAT', coordinateSystem: 'GCJ02', ...date,
  })
  await page.getByRole('button', { name: '移除筛选 地图区域' }).click()
  await expect.poll(() => searches.at(-1).get('west')).toBeNull()
})

test('mobile nearby converts GPS and replaces the area; missing map leaves the list usable', async ({ page, context }, testInfo) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await context.grantPermissions(['geolocation'])
  await context.setGeolocation({ longitude: 121.47, latitude: 31.24 })
  await stubAmap(page)
  await mockApi(page, null, (_route, _path, _url, reply) => reply({ items: [item], total: 1, page: 1, pageSize: 20 }))
  await page.goto('/institutions?west=121.42&east=121.57&south=31.1&north=31.33&coordinateSystem=GCJ02')
  await page.getByLabel('附近搜索半径').selectOption('3')
  await page.getByRole('button', { name: '查找附近' }).click()
  await expect(page).toHaveURL(/longitude=121\.480001/)
  const params = new URL(page.url()).searchParams
  expect(params.get('west')).toBeNull()
  expect(params.get('latitude')).toBe('31.230002')
  expect(params.get('radiusKm')).toBe('3')
  expect(await page.evaluate(() => window.__amapTest.gps)).toEqual({ point: [121.47, 31.24], type: 'gps' })
  await expect(page.getByRole('button', { name: /小猫寄养.*86.5/ })).toBeVisible()
  await page.screenshot({ path: testInfo.outputPath('mobile-map.png') })
  await expect(page.getByRole('link', { name: '小猫寄养' })).toBeHidden()
  await page.getByRole('button', { name: '返回列表' }).click()
  await expect(page.getByRole('link', { name: '小猫寄养' })).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(390)

  await stubAmap(page, { unavailable: true })
  await page.goto('/institutions?longitude=121.47&latitude=31.2&sort=DISTANCE')
  await expect(page.getByText(/已忽略旧链接的坐标/)).toBeVisible()
  await page.getByRole('button', { name: '显示地图' }).click()
  await expect(page.getByText('地图暂不可用。可继续使用机构列表。')).toBeVisible()
  await expect(page.getByRole('link', { name: '小猫寄养' })).toBeVisible()
})

test('institution confirms a dragged point before applying it and cannot submit an unconfirmed address edit', async ({ page }) => {
  await stubAmap(page)
  let submitted
  await mockApi(page, 'INSTITUTION', (route, path, _url, reply) => {
    if (path === '/institution/location-change-requests' && route.request().method() === 'POST') {
      submitted = route.request().postDataJSON()
      return reply(review)
    }
    return reply(path.endsWith('/latest') && submitted ? review : null)
  })
  await page.goto('/institution/profile')
  await expect(page.getByLabel('地址', { exact: true })).toHaveAttribute('readonly', '')
  await page.getByRole('button', { name: '填写新地址' }).click()
  const change = page.getByRole('region', { name: '申请改址' })
  await change.getByRole('button', { name: '在地图上选点' }).click()
  await expect(change.getByRole('button', { name: '放大地图' })).toBeVisible()
  await change.getByLabel('搜索机构地址').fill('人民路')
  await change.getByRole('button', { name: /人民路.*上海市黄浦区/ }).click()
  await expect(change.getByText('上海市黄浦区人民路 8 号')).toBeVisible()
  await page.evaluate(() => {
    const marker = window.__amapTest.maps[0].markers[0]
    marker.setPosition([121.49, 31.23])
    marker.emit('dragend')
  })
  await expect(change.getByText(nextLocation.address)).toBeVisible()
  await expect(change.getByLabel('地址', { exact: true })).toHaveValue(initialLocation.address)
  await change.getByRole('button', { name: '使用这个位置' }).click()
  await expect(change.getByLabel('地址', { exact: true })).toHaveValue(nextLocation.address)
  await change.getByLabel('地址', { exact: true }).fill('手改后的新址')
  await change.getByRole('button', { name: '提交改址申请' }).click()
  await expect(change.getByText('请核对地址和点位，再确认机构位置。')).toBeVisible()
  expect(submitted).toBeUndefined()
  await change.getByLabel('地址', { exact: true }).fill(nextLocation.address)
  await change.getByRole('button', { name: '提交改址申请' }).click()
  await expect(change.getByText('申请待审核；如有未结束的预约，需等预约结束后才能通过。', { exact: true })).toBeVisible()
  expect(submitted).toMatchObject({ ...nextLocation, longitude: '121.490000', latitude: '31.230000' })
  await expect(page.getByLabel('地址', { exact: true })).toHaveValue(initialLocation.address)
})

test('read-only review compares submitted snapshots and still decides if reverse geocoding fails', async ({ page }) => {
  await stubAmap(page, { geocoderFails: true })
  let decided
  await mockApi(page, 'ADMIN', (route, path, _url, reply) => {
    if (path === '/admin/institutions/reviews/20') {
      if (route.request().method() === 'PATCH') decided = route.request().postDataJSON()
      return reply(decided ? { ...review, status: decided.decision, reviewNote: decided.note } : review)
    }
    return reply(null)
  })
  await page.goto('/admin/institution-reviews/20')
  await expect(page.getByText(initialLocation.address, { exact: true })).toBeVisible()
  await expect(page.getByText(nextLocation.address, { exact: true })).toBeVisible()
  await page.getByRole('button', { name: '查看审核地图' }).click()
  await expect(page.locator('.review-pin')).toHaveCount(2)
  await page.getByRole('button', { name: '反查点位附近地址' }).last().click()
  await expect(page.getByText('暂时无法反查，可使用送审文字资料继续审核。')).toBeVisible()
  await page.getByLabel('审核决定').selectOption('REJECTED')
  await page.getByLabel('审核说明').fill('请核对入口')
  await page.getByRole('button', { name: '保存审核结果' }).click()
  await page.getByRole('dialog', { name: '确认提交审核结果' }).getByRole('button', { name: '确认提交' }).click()
  await expect(page.getByText('审核结果已保存。')).toBeVisible()
  expect(decided).toEqual({ decision: 'REJECTED', note: '请核对入口' })
})
