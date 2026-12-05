import { expect, test } from '@playwright/test'

test('mobile menus and deep anchors support keyboard and history', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/#about')
  await expect(page.getByRole('heading', { name: '从找到寄养，到接它回家' })).toBeFocused()
  const menu = page.getByRole('button', { name: '菜单' })
  await menu.click()
  await page.keyboard.press('Escape')
  await expect(menu).toBeFocused()
  await menu.click()
  await page.getByRole('link', { name: '使用流程' }).click()
  await expect(page.getByRole('heading', { name: '使用流程' })).toBeFocused()
  await page.goBack()
  await expect(page.getByRole('heading', { name: '从找到寄养，到接它回家' })).toBeFocused()
  const bounds = await page.evaluate(() => ({
    viewport: document.documentElement.clientWidth,
    document: document.documentElement.scrollWidth,
  }))
  expect(bounds.document).toBe(bounds.viewport)
})

test('unknown URL renders a 404 with a route back to the homepage', async ({ page }) => {
  await page.goto('/a-missing-page')
  await expect(page.getByRole('heading', { name: '页面不存在' })).toBeVisible()
  await page.getByRole('link', { name: '返回首页', exact: true }).click()
  await expect(page).toHaveURL('/')
})

test('a direct institution anchor stays visible after the desktop galleries pin', async ({ page }) => {
  await page.goto('/#join')
  await expect(page.locator('.doginn-gallery-pinned')).toHaveCount(1)
  await expect(page.getByRole('heading', { name: /现在就加入我们/ })).toBeInViewport()
  await expect(page.getByRole('link', { name: '申请入驻' })).toBeInViewport()
})

test('a direct footer link stays visible after the desktop galleries pin', async ({ page }) => {
  await page.goto('/#contact')
  await expect(page.locator('.doginn-gallery-pinned')).toHaveCount(1)
  await expect(page.getByRole('contentinfo').getByRole('link', { name: '三端特色功能' })).toBeInViewport()
})

test('desktop intro plays to completion and horizontal steps leave room for the footer', async ({ page }) => {
  await page.goto('/')
  const intro = page.getByRole('dialog', { name: '爪爪邻居开场动画' })
  const skip = page.getByRole('button', { name: '跳过动画' })
  await expect(intro).toBeFocused()
  await expect(skip).toHaveCount(0)
  await expect(page.locator('#main-content')).toHaveJSProperty('inert', true)
  await page.keyboard.press('Escape')
  await expect(intro).toBeVisible()
  await expect(intro).toHaveCount(0)
  await expect(page.locator('#home-heading')).toBeFocused()
  await expect(page.locator('#main-content')).toHaveJSProperty('inert', false)
  await page.getByRole('link', { name: '使用流程' }).click()
  await expect(page.getByRole('heading', { name: '使用流程' })).toBeFocused()
  await expect(page.locator('.desktop-motion')).toHaveCount(1)
  await page.getByRole('button', { name: '下一步' }).click()
  await expect(page.getByText('第 2 步，共 3 步')).toBeVisible()
  await expect(page.locator('.flow-section li').nth(1)).toBeInViewport({ ratio: .9 })
  await page.getByRole('button', { name: '下一步' }).click()
  await expect(page.getByText('第 3 步，共 3 步')).toBeVisible()
  await page.getByRole('link', { name: '机构入驻', exact: true }).first().click()
  await expect(page.getByRole('heading', { name: /现在就加入我们/ })).toBeFocused()
  await page.locator('footer').scrollIntoViewIfNeeded()
  await expect(page.getByRole('link', { name: '管理员登录' })).toBeInViewport()
  await page.getByRole('link', { name: '管理员登录' }).click()
  await expect(page.locator('.pin-spacer, html.lenis')).toHaveCount(0)
  await page.getByRole('link', { name: '爪爪邻居首页' }).click()
  await expect(page.locator('#home-heading')).toBeVisible()
  await expect(intro).toHaveCount(0)
})

test('touch flow scrolls horizontally and reduced motion plays local examples without it', async ({ browser }) => {
  const touch = await browser.newContext({ viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true })
  const reduced = await browser.newContext({ viewport: { width: 390, height: 844 }, reducedMotion: 'reduce' })
  try {
    const page = await touch.newPage()
    await page.goto('/#how-it-works')
    await expect(page.locator('.pin-spacer')).toHaveCount(0)
    await page.getByRole('button', { name: '下一步' }).click()
    await expect(page.getByText('第 2 步，共 3 步')).toBeVisible()
    await page.getByRole('button', { name: '下一步' }).click()
    await expect(page.getByText('第 3 步，共 3 步')).toBeVisible()

    const accessible = await reduced.newPage()
    await accessible.route('**/api/v1/**', (route) => route.abort())
    await accessible.goto('/#ai-assistant')
    await expect(accessible.getByRole('dialog', { name: '爪爪邻居开场动画' })).toHaveCount(0)
    await expect(accessible.getByRole('button', { name: '下一步' })).toHaveCount(0)
    await expect(accessible.getByRole('heading', { name: '入住后查看健康记录' })).toBeVisible()
    await expect(accessible.getByText('第一次送猫咪寄养，入住前要准备什么？')).toBeVisible()
    await accessible.getByRole('button', { name: '预约进度' }).click()
    await accessible.getByRole('button', { name: '取消与退款' }).click()
    await accessible.getByRole('button', { name: '重播示例' }).click()
    await expect(accessible.getByText('请在订单详情查看申请退款入口。', { exact: false })).toBeVisible()
  } finally {
    await Promise.all([touch.close(), reduced.close()])
  }
})
