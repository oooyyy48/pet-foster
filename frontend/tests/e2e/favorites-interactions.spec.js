import { expect, test } from '@playwright/test'

const institution = { id: '1', name: '云栖猫舍', address: '青石路 26 号', description: '提供独立猫房和每日照护记录。',
  timeZone: 'Asia/Shanghai', ratingAvg: '4.5', ratingCount: 2, services: [], openingHours: { MON: '09:00-18:00' } }
const items = [
  { institutionId: '1', name: institution.name, address: institution.address, summary: institution.description,
    minNightlyPrice: '98.00', ratingAvg: '4.5', ratingCount: 2, favoritedAt: '2026-11-12T08:00:00Z' },
  { institutionId: '2', name: '林间宠物之家', address: '杉林路 6 号', summary: '有独立活动空间。',
    minNightlyPrice: '72.00', ratingAvg: '4.9', ratingCount: 5, favoritedAt: '2026-11-10T08:00:00Z' },
]
const pageOf = (entries) => ({ items: entries, page: 1, pageSize: 100, total: entries.length })

async function mockFavorites(page, { readDetail = () => {}, readFavorites = () => {}, writeFavorite = () => {} } = {}) {
  await page.addInitScript(() => sessionStorage.setItem('paw-neighbors.session',
    JSON.stringify({ token: 'favorites-fixture', expiresAt: Date.now() + 120000 })))
  let favorite = true
  await page.route('**/api/v1/**', async (route) => {
    const path = new URL(route.request().url()).pathname.replace('/api/v1', '')
    let data = null
    if (path === '/me') data = { id: '100', nickname: '小林', role: 'CUSTOMER' }
    if (path.endsWith('unread-count')) data = { count: 0 }
    if (path === '/favorites') {
      await readFavorites()
      data = pageOf(favorite ? items : items.slice(1))
    }
    if (path === '/favorites/1') {
      const method = route.request().method()
      if (await writeFavorite(method) === false) {
        return route.fulfill({ status: 500, json: { code: 'SAVE_FAILED', message: '暂时无法更新收藏。' } })
      }
      favorite = method === 'PUT'
    }
    if (path === '/institutions/1') {
      await readDetail()
      data = institution
    }
    if (path.endsWith('/reviews')) data = pageOf([])
    await route.fulfill({ json: { code: 'OK', data } })
  })
}

test('favorites sort drawer supports keyboard selection, dismissal and narrow layouts', async ({ page }, info) => {
  await mockFavorites(page)
  await page.goto('/account/favorites')
  const trigger = page.getByRole('button', { name: /^排序：/ })
  const menu = page.getByRole('menu', { name: '排序方式' })
  const firstCard = page.locator('.fav-grid h2').first()
  const initial = menu.getByRole('menuitemradio', { name: '最近收藏' })
  const topRated = menu.getByRole('menuitemradio', { name: '评分最高' })
  await expect(firstCard).toHaveText(institution.name)
  await expect(trigger).toHaveAttribute('aria-expanded', 'false')
  await trigger.press('ArrowDown')
  await expect(initial).toBeFocused()
  await expect(initial).toHaveAttribute('aria-checked', 'true')
  await page.keyboard.press('ArrowDown')
  await expect(topRated).toBeFocused()
  if (process.env.E2E_FAVORITES_SCREENSHOTS) {
    await menu.screenshot({ path: info.outputPath('sort-drawer-detail.png'), animations: 'disabled' })
    await page.screenshot({ path: info.outputPath('sort-drawer-desktop.png'), animations: 'disabled' })
  }
  await page.keyboard.press('Enter')
  await expect(trigger).toHaveAccessibleName('排序：评分最高')
  await expect(trigger).toBeFocused()
  await expect(menu).toBeHidden()
  await expect(firstCard).toHaveText('林间宠物之家')

  await trigger.press('Enter')
  await expect(topRated).toBeFocused()
  await page.keyboard.press('Escape')
  await expect(trigger).toBeFocused()
  await expect(menu).toBeHidden()
  await trigger.click()
  await page.getByRole('heading', { name: '我的收藏' }).click()
  await expect(menu).toBeHidden()

  await page.setViewportSize({ width: 360, height: 840 })
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await trigger.click()
  await expect(topRated).toBeFocused()
  const panel = await menu.boundingBox()
  const bottomNav = await page.getByRole('navigation', { name: '用户工作区快捷导航' }).boundingBox()
  expect(panel.x).toBeGreaterThanOrEqual(0)
  expect(panel.x + panel.width).toBeLessThanOrEqual(360)
  expect(panel.y + panel.height).toBeLessThanOrEqual(bottomNav.y)
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(360)
  if (process.env.E2E_FAVORITES_SCREENSHOTS) {
    await page.screenshot({ path: info.outputPath('sort-drawer-mobile.png'), animations: 'disabled' })
  }
  await menu.getByRole('menuitemradio', { name: '价格从低到高' }).click()
  await expect(trigger).toHaveAccessibleName('排序：价格从低到高')
  await expect(menu).toBeHidden()
})

test('favorite card opens a loading skeleton and the detail button keeps its position across writes', async ({ page }, info) => {
  const detail = Promise.withResolvers()
  const remove = Promise.withResolvers()
  const readState = Promise.withResolvers()
  let reads = 0
  const writes = []
  await mockFavorites(page, {
    readDetail: () => detail.promise,
    readFavorites: () => { if (++reads === 2) return readState.promise },
    writeFavorite: (method) => {
      writes.push(method)
      if (writes.length === 1) return remove.promise
      if (writes.length === 3) return false
    },
  })
  await page.goto('/account/favorites')
  await page.getByRole('link', { name: '查看 云栖猫舍' }).click()
  await expect(page).toHaveURL('/institutions/1')
  const skeleton = page.getByRole('status', { name: '正在加载机构详情' })
  const heading = page.getByRole('heading', { name: institution.name, exact: true })
  await expect(skeleton).toBeVisible()
  await expect(heading).toHaveCount(0)
  if (process.env.E2E_FAVORITES_SCREENSHOTS) {
    await page.screenshot({ path: info.outputPath('detail-skeleton.png'), animations: 'disabled' })
  }
  detail.resolve()
  await expect(skeleton).toBeHidden()
  await expect(heading).toBeVisible()
  const button = page.locator('.favorite-action')
  await expect(button).toHaveAccessibleName('正在读取收藏…')
  await expect(button).toHaveAttribute('aria-busy', 'true')
  await expect(page.locator('.detail-content')).toHaveCSS('opacity', '1')
  // The detail transform finishes 40 ms after its opacity transition.
  await expect(page.locator('.detail-content')).toHaveCSS('transform', 'none')
  const bounds = await button.boundingBox()
  readState.resolve()
  await expect(button).toHaveAccessibleName('取消收藏')
  expect(await button.boundingBox()).toEqual(bounds)
  if (process.env.E2E_FAVORITES_SCREENSHOTS) {
    await page.screenshot({ path: info.outputPath('detail-loaded.png'), animations: 'disabled' })
  }

  await button.press('Enter')
  await expect(button).toHaveAttribute('aria-busy', 'true')
  await expect(button).toHaveAccessibleName('取消收藏')
  await button.press('Enter')
  expect(await button.boundingBox()).toEqual(bounds)
  remove.resolve()
  await expect(button).toHaveAccessibleName('收藏机构')
  await expect(button).toBeFocused()
  expect(await button.boundingBox()).toEqual(bounds)

  await button.click()
  await expect(button).toHaveAccessibleName('取消收藏')
  expect(await button.boundingBox()).toEqual(bounds)
  await button.click()
  await expect(page.getByRole('alert')).toContainText('暂时无法更新收藏。')
  await expect(button).toHaveAccessibleName('取消收藏')
  expect(await button.boundingBox()).toEqual(bounds)
  expect(writes).toEqual(['DELETE', 'PUT', 'DELETE'])
  expect(reads).toBe(2)
})
