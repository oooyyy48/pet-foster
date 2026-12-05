import { expect, test } from '@playwright/test'

async function mockWorkspace(page, role, { siteOwner = false, profile = { status: 'APPROVED' } } = {}) {
  await page.addInitScript(() => {
    sessionStorage.setItem('paw-neighbors.session', JSON.stringify({ token: 'workspace-test', expiresAt: Date.now() + 120_000 }))
  })
  await page.route('**/api/v1/**', (request) => {
    const path = new URL(request.request().url()).pathname
    let data = null
    if (path === '/api/v1/me') data = { id: 1, role, siteOwner, nickname: '工作区测试' }
    else if (path === '/api/v1/institution/profile') data = profile
    else if (path.endsWith('/unread-count')) data = { count: 3 }
    else if (path.endsWith('/runs')) data = { items: [], total: 0, page: 1, size: 20 }
    return request.fulfill({ json: { code: 'OK', data } })
  })
}

test('admin sidebar reveals all levels, retains the active branch in the rail, and remembers width', async ({ page }) => {
  await mockWorkspace(page, 'ADMIN', { siteOwner: true })
  await page.goto('/admin/assistant/runs')
  const nav = page.getByRole('navigation', { name: '工作区导航' })
  const support = nav.getByRole('button', { name: '客服与投诉' })
  const assistant = nav.getByRole('button', { name: 'AI 客服管理' })
  const current = nav.getByRole('link', { name: '运行记录' })

  await expect(page.getByRole('link', { name: '爪爪邻居首页' }).locator('img')).toBeVisible()
  await expect(page.getByRole('link', { name: '爪爪邻居首页' })).toHaveAccessibleDescription('平台管理')
  await expect(support).toHaveAttribute('aria-expanded', 'true')
  await expect(assistant).toHaveAttribute('aria-expanded', 'true')
  await expect(current).toHaveAttribute('aria-current', 'page')
  await expect(nav.getByRole('button', { name: '财务管理' })).toBeVisible()
  await assistant.click()
  await expect(current).toHaveCount(0)
  await assistant.click()
  await expect(current).toBeVisible()

  const track = await page.evaluate(async () => {
    const workspace = document.querySelector('.workspace')
    const sidebar = workspace.querySelector('.workspace-side')
    const width = () => sidebar.getBoundingClientRect().width
    const before = width()
    workspace.querySelector('.workspace-toggle').click()
    await Promise.resolve() // Let Vue apply the rail class before resolving the CSS transition.
    width()
    const transition = workspace.getAnimations().find(animation => animation.transitionProperty === 'grid-template-columns')
    if (!transition) throw new Error('Expected an animated sidebar grid track')
    transition.pause()
    await transition.ready
    transition.currentTime = transition.effect.getTiming().duration / 2
    const between = width()
    transition.finish()
    return { before, between, after: width() }
  })
  expect(track.between).toBeLessThan(track.before)
  expect(track.between).toBeGreaterThan(track.after)
  expect(track.after).toBe(72)
  await expect(support).toHaveAttribute('aria-expanded', 'false')
  await expect(support).toHaveAttribute('aria-description', '当前：运行记录')
  await expect(support).toHaveAttribute('data-active', 'true')
  await expect(page.locator('.workspace-art-image')).toHaveCSS('opacity', '0')
  await expect(page.locator('.workspace-location-current')).toHaveText('运行记录')

  await page.reload()
  await expect(page.getByRole('button', { name: '展开功能菜单' })).toBeVisible()
  await support.click()
  await expect(current).toHaveAttribute('aria-current', 'page')
})

test('institution sidebar marks the correct leaf for a detail URL and omits motion when requested', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await mockWorkspace(page, 'INSTITUTION')
  await page.goto('/institution/services/new')
  const nav = page.getByRole('navigation', { name: '工作区导航' })
  const operations = nav.getByRole('button', { name: '寄养运营' })
  const service = nav.getByRole('link', { name: '寄养套餐' })
  const art = page.locator('.workspace-art-image')

  await expect(page.getByRole('link', { name: '爪爪邻居首页' })).toHaveAccessibleDescription('寄养机构')
  await expect(art).toHaveAttribute('src', /workspace-institution-pencil/)
  await expect(art).toHaveCSS('opacity', '0.86')
  await expect(art).toHaveCSS('transition-duration', '0s')
  await expect(art).toHaveCSS('transition-delay', '0s')
  await expect(service).toHaveAttribute('aria-current', 'location')
  await expect(page.locator('.workspace-location-current')).toHaveText('新建套餐')
  await page.getByRole('button', { name: '收起功能菜单' }).press('Enter')
  await expect(operations).toHaveAttribute('aria-description', '当前：寄养套餐')
  await expect(page.locator('.workspace')).toHaveCSS('transition-duration', '0s')
  await expect(art).toHaveCSS('opacity', '0')
  await operations.press('Enter')
  await service.click()
  await expect(page).toHaveURL('/institution/services')
  await expect(service).toHaveAttribute('aria-current', 'page')
})

for (const [role, path, title, group, leaf] of [
  ['ADMIN', 'admin', '平台管理', '订单管理', '平台订单'],
  ['INSTITUTION', 'institution', '寄养机构', '寄养运营', '寄养预约'],
]) {
  test(`${role} drawer supports keyboard, backdrop dismissal and navigation without reflowing the page`, async ({ page }) => {
    await page.setViewportSize({ width: 390, height: 820 })
    await mockWorkspace(page, role)
    await page.goto(`/${path}/dashboard`)
    const open = page.getByRole('button', { name: '打开功能菜单' })
    const drawer = page.getByRole('dialog', { name: `${title}功能菜单` })
    const close = drawer.getByRole('button', { name: '关闭功能菜单' })
    const dashboard = await page.locator('main').boundingBox()
    await open.press('Enter')
    await expect(close).toBeFocused()
    expect((await drawer.boundingBox()).height).toBe(820)
    await expect(page.locator('.workspace-content')).toHaveAttribute('inert', '')
    const art = drawer.locator('.workspace-art-image')
    await expect(art).toHaveCSS('opacity', '0.86')
    await expect(art).toHaveCSS('translate', '-50%')
    const last = drawer.getByRole('button').last()
    await drawer.getByRole('link', { name: '爪爪邻居首页' }).focus()
    await page.keyboard.press('Shift+Tab')
    await expect(last).toBeFocused()
    await page.keyboard.press('Tab')
    await expect(drawer.getByRole('link', { name: '爪爪邻居首页' })).toBeFocused()
    await page.keyboard.press('Escape')
    await expect(open).toBeFocused()

    await open.click()
    await page.locator('.workspace-backdrop').click({ position: { x: 370, y: 100 } })
    await expect(open).toBeFocused()
    expect((await page.locator('main').boundingBox()).width).toBe(dashboard.width)

    await open.click()
    await drawer.getByRole('button', { name: group, exact: true }).click()
    await drawer.getByRole('link', { name: leaf, exact: true }).click()
    await expect(page).toHaveURL(`/${path}/orders`)
    await expect(drawer).toHaveCount(0)
    await expect(page.locator('.workspace-location-current')).toHaveText(leaf)
    await open.click()
    await expect(drawer.getByRole('link', { name: leaf, exact: true })).toHaveAttribute('aria-current', 'page')
    await expect(drawer.getByRole('button', { name: '财务管理', exact: true })).toHaveCount(0)
  })
}

test('sidebar illustration yields to expanded navigation on short screens', async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 650 })
  await mockWorkspace(page, 'ADMIN', { siteOwner: true })
  await page.goto('/admin/dashboard')
  const art = page.locator('.workspace-art-image')
  const nav = page.getByRole('navigation', { name: '工作区导航' })
  const support = nav.getByRole('button', { name: '客服与投诉' })

  await expect(art).toHaveAttribute('src', /workspace-admin-pencil/)
  await expect.poll(() => art.evaluate(image => image.naturalWidth)).toBeGreaterThan(0)
  await expect(art).toHaveCSS('opacity', '0.86')
  await support.click()
  await nav.getByRole('button', { name: 'AI 客服管理' }).click()
  await expect(art).toHaveCSS('opacity', '0')
  await nav.getByRole('button', { name: '系统设置' }).click()
  const security = nav.getByRole('link', { name: '账号安全' })
  await security.focus()
  await expect(security).toBeInViewport()
  await support.click()
  await expect(art).toHaveCSS('opacity', '0.86')
})

test('institutions awaiting approval only see onboarding and review history', async ({ page }) => {
  await mockWorkspace(page, 'INSTITUTION', { profile: { status: 'PENDING' } })
  await page.goto('/institution/dashboard')
  await expect(page).toHaveURL('/institution/onboarding')
  const nav = page.getByRole('navigation', { name: '工作区导航' })
  await expect(nav.getByRole('link', { name: '机构入驻' })).toHaveAttribute('aria-current', 'page')
  await expect(nav.getByRole('link', { name: '审核历史' })).toBeVisible()
  await expect(nav.getByRole('button', { name: '寄养运营' })).toHaveCount(0)
})
