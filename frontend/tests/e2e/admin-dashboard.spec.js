import { expect, test } from '@playwright/test'

const metrics = {
  createdOrders: 9, completedOrders: 6, payments: 7, refunds: 1,
  paidAmount: '580.00', refundedAmount: '60.00', netAmount: '520.00', topupAmount: '800.00',
}
const sampleOverview = {
  pendingInstitutions: 11, pendingRefunds: 6, openComplaints: 3,
  customers: 1636, institutionAccounts: 128, administrators: 7, disabledAccounts: 16,
  approvedInstitutions: 87, rejectedInstitutions: 8,
}

async function mockDashboard(page, { empty = false, exceptionsOnly = false, siteOwner = false } = {}) {
  const calls = { overview: 0, report: [], complaints: [], orders: [], institutions: [], events: [], exports: [] }
  const state = { failOverview: false, failReport: false, waitForReport: null, firstCreated: null }
  const noQueues = empty || exceptionsOnly
  const overview = noQueues ? { ...sampleOverview, pendingInstitutions: 0, pendingRefunds: 0, openComplaints: 0 } : sampleOverview
  const entry = (id, label, status, queuedAt, waitSeconds) => ({ id, label, status, queuedAt, waitSeconds })
  const todos = noQueues ? { institutionReviews: [], refunds: [], complaints: [] } : {
    institutionReviews: [
      entry('34', '南街寄养中心', 'PENDING', '2026-12-03T00:45:00Z', 180000),
      entry('37', '邻里小屋', 'PENDING', '2026-12-04T02:45:00Z', 86400),
      entry('39', '桥边猫舍', 'PENDING', '2026-12-05T00:45:00Z', 7200),
    ],
    refunds: [entry('52', 'RF-52', 'PENDING', '2026-12-05T02:20:00Z', 1500)],
    complaints: [entry('21', 'HEALTH', 'IN_PROGRESS', '2026-12-04T02:45:00Z', 86400)],
  }
  const orderExceptions = empty
    ? { PAYMENT_OVERDUE: 0, CHECK_IN_OVERDUE: 0, CHECK_OUT_OVERDUE: 0 }
    : { PAYMENT_OVERDUE: 2, CHECK_IN_OVERDUE: 4, CHECK_OUT_OVERDUE: 1 }
  const daily = empty
    ? Object.fromEntries(Object.entries(metrics).map(([key, value]) => [key, typeof value === 'string' ? '0.00' : 0]))
    : metrics
  await page.addInitScript(() => {
    sessionStorage.setItem('paw-neighbors.session', JSON.stringify({ token: 'operator-test', expiresAt: Date.now() + 120_000 }))
  })
  await page.route('**/api/v1/**', async request => {
    const { pathname, searchParams } = new URL(request.request().url())
    const ok = data => request.fulfill({ json: { code: 'OK', data } })
    const unavailable = () => request.fulfill({ status: 503, json: { code: 'UNAVAILABLE', message: '稍后再试' } })
    if (pathname.endsWith('/me')) return ok({ id: 1, role: 'ADMIN', siteOwner, nickname: '平台管理员' })
    if (pathname.endsWith('/unread-count')) return ok({ count: 0 })
    if (pathname.endsWith('/dashboard/overview')) {
      calls.overview++
      return state.failOverview ? unavailable() : ok({
        overview, generatedAt: '2026-12-05T02:45:00Z', timeZone: 'Asia/Shanghai', todos, orderExceptions,
      })
    }
    if (pathname.endsWith('/dashboard/report')) {
      calls.report.push(Object.fromEntries(searchParams))
      if (state.waitForReport) await state.waitForReport
      const from = searchParams.get('from') || (searchParams.get('days') === '30' ? '2026-11-06' : '2026-11-29')
      const to = searchParams.get('to') || '2026-12-05'
      const days = []
      for (let time = Date.parse(from); time <= Date.parse(to); time += 86_400_000) {
        const metrics = days.length === 0 && state.firstCreated !== null ? { ...daily, createdOrders: state.firstCreated } : daily
        days.push({ date: new Date(time).toISOString().slice(0, 10), metrics })
      }
      const totals = Object.fromEntries(Object.entries(daily).map(([key, value]) => {
        const sum = days.reduce((n, day) => n + Number(day.metrics[key]), 0)
        return [key, typeof value === 'string' ? sum.toFixed(2) : sum]
      }))
      const institution = searchParams.get('institutionId')
        ? { id: searchParams.get('institutionId'), name: '南街寄养中心' } : null
      const comparison = searchParams.has('compare') && from < '2026-12-05' ? {
        currentFrom: from, currentTo: to === '2026-12-05' ? '2026-12-04' : to,
        previousFrom: '2026-11-23', previousTo: '2026-11-28',
        currentTotals: { ...totals, createdOrders: 54, completedOrders: 36 },
        previousTotals: { ...totals, createdOrders: 36, completedOrders: 0 },
      } : null
      return state.failReport ? unavailable() : ok({
        from, to, generatedAt: '2026-12-05T02:46:00Z', timeZone: 'Asia/Shanghai', currency: 'CNY', totals, days, institution, comparison,
      })
    }
    if (pathname.endsWith('/dashboard/report/institutions')) {
      const keyword = searchParams.get('keyword') || ''
      calls.institutions.push(keyword)
      return ok([{ id: '34', name: '南街寄养中心' }, { id: '37', name: '邻里小屋' }].filter(item => !keyword || item.name.includes(keyword) || item.id === keyword))
    }
    if (pathname.endsWith('/dashboard/report/events')) {
      calls.events.push(Object.fromEntries(searchParams))
      const page = Number(searchParams.get('page') || 1)
      return ok({ items: [{ id: `${page}`, orderId: '58', orderNo: `P2-${page}`, serviceName: '标准寄养', occurredAt: '2026-12-05T02:00:00Z', amount: null }], total: 21, page, pageSize: 20 })
    }
    if (pathname.endsWith('/dashboard/report/export')) {
      calls.exports.push(Object.fromEntries(searchParams))
      return request.fulfill({
        contentType: 'text/csv;charset=UTF-8', body: 'period,date\r\nCURRENT,2026-12-05\r\n',
        headers: { 'Content-Disposition': 'attachment; filename="dashboard-sample.csv"' },
      })
    }
    if (pathname.endsWith('/admin/complaints')) {
      calls.complaints.push(Object.fromEntries(searchParams))
      const statuses = searchParams.has('unresolved') ? ['OPEN', 'IN_PROGRESS'] : ['RESOLVED']
      return ok({ items: statuses.map((status, i) => ({ id: i + 1, status, category: 'SERVICE', createdAt: '2026-12-05T01:00:00Z' })), total: 21, page: Number(searchParams.get('page') || 1), pageSize: 20 })
    }
    if (pathname.endsWith('/admin/complaints/21')) {
      return ok({ complaint: { id: '21', orderId: '58', status: 'IN_PROGRESS', category: 'HEALTH', createdAt: '2026-12-04T02:45:00Z' }, history: [] })
    }
    if (pathname.endsWith('/admin/orders')) calls.orders.push(Object.fromEntries(searchParams))
    return ok({ items: [], total: 0, page: 1, pageSize: 20 })
  })
  return { calls, state }
}

test('date presets and custom ranges affect only trends; table, chart and history follow the applied period', async ({ page }) => {
  const { calls } = await mockDashboard(page)
  await page.goto('/admin/dashboard')
  const queue = page.getByRole('region', { name: '当前待办' })
  const trend = page.getByRole('region', { name: '区间趋势' })
  await expect(queue.getByRole('link', { name: /待审退款 6/ })).toBeInViewport()
  await expect(trend.getByText(/今日数据未满一日/)).toBeVisible()
  await expect(trend.getByRole('img', { name: /按日订单趋势/ })).toBeVisible()

  await trend.getByRole('button', { name: '最近 30 日' }).click()
  await expect(page).toHaveURL('/admin/dashboard?days=30')
  await expect(trend.getByText(/2026-11-06 至 2026-12-05/)).toBeVisible()
  await expect(queue.getByRole('link', { name: /待审退款 6/ })).toBeVisible()
  expect(calls.overview).toBe(1)
  expect(calls.report.at(-1)).toEqual({ days: '30' })
  await expect(trend.getByRole('table')).toHaveCount(0)
  await trend.getByText('每日统计明细', { exact: true }).click()
  await expect(trend.getByRole('row')).toHaveCount(31)

  await trend.getByRole('button', { name: '自定义' }).press('Enter')
  await expect(trend.getByLabel('开始日期')).toBeFocused()
  await trend.getByLabel('开始日期').fill('2026-12-03')
  await trend.getByLabel('结束日期').fill('2026-12-01')
  await trend.getByRole('button', { name: '查看区间' }).click()
  await expect(trend.getByRole('alert')).toHaveText(/最多 366/)
  await trend.getByLabel('结束日期').fill('2026-12-04')
  await trend.getByRole('button', { name: '查看区间' }).click()
  await expect(trend.getByText(/2026-12-03 至 2026-12-04/)).toBeVisible()
  await expect(trend.getByText(/今日数据未满一日/)).toHaveCount(0)
  expect(calls.report.at(-1)).toEqual({ from: '2026-12-03', to: '2026-12-04' })
  await trend.getByRole('button', { name: '模拟账务趋势' }).click()
  await expect(trend.getByText(/不代表平台收益/)).toBeVisible()
  await expect(trend.getByRole('img', { name: /模拟账务趋势/ })).toBeVisible()
  await page.goBack()
  await expect(trend.getByRole('button', { name: '最近 30 日' })).toHaveAttribute('aria-pressed', 'true')
  expect(calls.overview).toBe(1)
})

test('narrow screens surface three queue links first; unresolved complaints are filtered across pages', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  const { calls } = await mockDashboard(page)
  await page.goto('/admin/dashboard')
  const queue = page.getByRole('region', { name: '当前待办' })
  await expect(queue.getByRole('link', { name: /待审核机构/ })).toHaveAttribute('href', '/admin/institution-reviews?status=PENDING')
  await expect(queue.getByRole('link', { name: /待审退款/ })).toHaveAttribute('href', '/admin/refunds?status=PENDING')
  await expect(page.getByRole('link', { name: /平台收益/ })).toHaveCount(0)
  const complaints = queue.getByRole('link', { name: /查看未结投诉/ })
  await expect(complaints).toBeInViewport()
  await complaints.click()
  await expect(page).toHaveURL('/admin/complaints?unresolved=true')
  await expect(page.getByLabel('投诉状态')).toHaveValue('UNRESOLVED')
  await expect(page.locator('.records').getByText('处理中', { exact: true })).toBeVisible()
  await expect(page.locator('.records').getByText('已解决')).toHaveCount(0)
  await page.getByRole('link', { name: '下一页' }).click()
  await expect(page).toHaveURL(/page=2&unresolved=true/)
  expect(calls.complaints.at(-1)).toEqual({ page: '2', unresolved: 'true' })
})

test('refresh failure preserves the last successful numbers and either section can retry independently', async ({ page }) => {
  const { state, calls } = await mockDashboard(page)
  await page.goto('/admin/dashboard')
  const refresh = page.getByRole('button', { name: '刷新数据' })
  await expect(refresh).toBeEnabled()
  state.failOverview = true
  state.failReport = true
  await refresh.click()
  await expect(page.getByText(/待办刷新失败/)).toBeVisible()
  await expect(page.getByText(/趋势刷新失败/)).toBeVisible()
  await expect(page.getByRole('link', { name: /待审退款 6/ })).toBeVisible()
  await expect(page.locator('.admin-dash-queue time')).toHaveAttribute('datetime', '2026-12-05T02:45:00Z')
  await expect(page.locator('.admin-dash-trend time')).toHaveAttribute('datetime', '2026-12-05T02:46:00Z')
  state.failReport = false
  await page.getByRole('button', { name: '重试趋势' }).click()
  await expect.poll(() => calls.report.length).toBe(3)
  await expect(refresh).toBeEnabled()
  await expect(page.getByText(/趋势刷新失败/)).toHaveCount(0)
  await expect(page.getByText(/待办刷新失败/)).toBeVisible()
  expect(calls.overview).toBe(2)
})

test('zero counts and unavailable trends remain distinct while the other section works', async ({ page }) => {
  const { state } = await mockDashboard(page, { empty: true })
  state.failReport = true
  await page.goto('/admin/dashboard')
  const trend = page.getByRole('region', { name: '区间趋势' })
  await expect(page.getByText('当前没有待处理事项。')).toBeVisible()
  await expect(trend.getByRole('heading', { name: '读取失败' })).toBeVisible()
  state.failReport = false
  await trend.getByRole('button', { name: '重试' }).click()
  await expect(trend.getByText('所选区间没有新建或完成订单。')).toBeVisible()
  await expect(trend.getByRole('img')).toHaveCount(0)
})

test('oldest queue records expose age, go to existing details, and keep the correct return filter', async ({ page }) => {
  const { state } = await mockDashboard(page)
  await page.goto('/admin/dashboard')
  const queue = page.getByRole('region', { name: '当前待办' })
  const oldest = queue.locator('summary').filter({ hasText: '查看最早待办' })
  await expect(queue.getByRole('link', { name: '南街寄养中心' })).toHaveCount(0)
  await oldest.press('Enter')
  const reviewPreview = queue.getByRole('region', { name: '待审核机构' })
  await expect(reviewPreview.getByRole('link')).toHaveText(['南街寄养中心', '邻里小屋', '桥边猫舍'])
  await expect(reviewPreview.getByText('已等待 2 天 2 小时')).toBeVisible()
  await expect(reviewPreview.getByRole('link').first()).toHaveAttribute('href', '/admin/institution-reviews/34?status=PENDING')
  await expect(queue.getByRole('link', { name: 'RF-52' })).toHaveAttribute('href', '/admin/refunds/52?status=PENDING')
  await expect(queue.getByText('处理中 · 未结 1 天')).toBeVisible()

  state.failOverview = true
  await page.getByRole('button', { name: '刷新数据' }).click()
  await expect(queue.getByText(/待办刷新失败/)).toBeVisible()
  await expect(reviewPreview.getByRole('link').first()).toBeVisible()
  await queue.getByRole('link', { name: '宠物照护 · 工单 21' }).click()
  await expect(page).toHaveURL('/admin/complaints/21?unresolved=true')
  await expect(page.getByRole('heading', { name: '投诉详情' })).toBeVisible()
  await expect(page.getByLabel('处理理由')).toBeVisible()
  await page.getByRole('link', { name: '返回投诉列表' }).click()
  await expect(page.getByLabel('投诉状态')).toHaveValue('UNRESOLVED')
})

test('exception counts lead to the matching order queue even when other queues are empty', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  const { calls } = await mockDashboard(page, { exceptionsOnly: true })
  await page.goto('/admin/dashboard')
  const queue = page.getByRole('region', { name: '当前待办' })
  await expect(queue.getByText('当前没有待处理事项。', { exact: true })).toHaveCount(0)
  await expect(queue.getByRole('link', { name: '支付逾期 2 单' })).toHaveAttribute('href', '/admin/orders?exception=PAYMENT_OVERDUE')
  await expect(queue.getByRole('link', { name: '逾期未入住 4 单' })).toHaveAttribute('href', '/admin/orders?exception=CHECK_IN_OVERDUE')
  const lateCheckout = queue.getByRole('link', { name: '逾期未离店 1 单' })
  await expect(lateCheckout).toBeInViewport()
  await lateCheckout.click()
  await expect(page.getByLabel('异常类别')).toHaveValue('CHECK_OUT_OVERDUE')
  await expect.poll(() => calls.orders.at(-1)?.exception).toBe('CHECK_OUT_OVERDUE')
})

test('institution search and complete-day comparison leave the global snapshot untouched', async ({ page }) => {
  const { calls } = await mockDashboard(page)
  await page.goto('/admin/dashboard')
  const trend = page.getByRole('region', { name: '区间趋势' })
  await trend.getByText('机构范围：全部机构', { exact: true }).click()
  await trend.getByLabel('按机构名称或 ID 查找').fill('南街')
  await trend.getByRole('button', { name: '搜索', exact: true }).click()
  await expect(trend.getByRole('button', { name: /邻里小屋/ })).toHaveCount(0)
  await trend.getByRole('button', { name: /南街寄养中心/ }).click()
  await expect(trend.getByText('机构范围：南街寄养中心', { exact: true })).toBeVisible()
  await trend.getByRole('button', { name: '对比上一等长区间' }).click()
  await expect(trend.getByText(/本期 2026-11-29 至 2026-12-04/)).toBeVisible()
  await expect(trend.getByText('+50.0%', { exact: true })).toBeVisible()
  await expect(trend.getByText(/上期非正/)).toBeVisible()
  await expect(trend.getByRole('button', { name: '导出 CSV' })).toHaveCount(0)
  await expect(trend.getByRole('button', { name: '对比上一等长区间' })).toHaveAttribute('aria-pressed', 'true')
  await trend.getByRole('button', { name: '最近 30 日' }).click()
  await expect.poll(() => calls.report.at(-1)).toEqual({ days: '30', institutionId: '34', compare: 'true' })
  expect(calls.institutions).toContain('南街')
  expect(calls.overview).toBe(1)
})

test('chart points and the keyboard alternative open event-based records, and the owner can export the same filters', async ({ page }) => {
  const { calls } = await mockDashboard(page, { siteOwner: true })
  await page.goto('/admin/dashboard?institutionId=34&compare=true')
  const trend = page.getByRole('region', { name: '区间趋势' })
  const chart = trend.locator('.report-chart canvas').first()
  // Find the center of a completed-order bar on the real rendered canvas.
  const findPoint = () => chart.evaluate(canvas => {
    const ctx = canvas.getContext('2d')
    const { width, height } = canvas
    const y = Math.floor(height * .68)
    const { data } = ctx.getImageData(0, y, width, 1)
    for (let x = width / 10 | 0; x < width; x++) {
      const i = x * 4
      if (data[i] === 178 && data[i + 1] === 106 && data[i + 2] === 53 && data[i + 3] === 255) {
        return { x: x * canvas.clientWidth / width, y: y * canvas.clientHeight / height }
      }
    }
    return null
  })
  let point
  await expect.poll(async () => { point = await findPoint(); return point !== null }).toBe(true)
  await chart.click({ position: point })
  await expect(trend.getByRole('link', { name: 'P2-1' })).toHaveAttribute('href', '/admin/orders/58')
  expect(calls.events.at(-1)).toMatchObject({ metric: 'COMPLETED', institutionId: '34', page: '1' })
  await trend.getByLabel('记录日期').fill('2026-12-04')
  await trend.getByLabel('事件类型').selectOption('REFUND')
  await trend.getByRole('button', { name: '查看记录' }).press('Enter')
  await expect.poll(() => calls.events.at(-1)).toEqual({ date: '2026-12-04', metric: 'REFUND', institutionId: '34', page: '1' })
  await trend.getByRole('button', { name: '下一页' }).click()
  await expect(trend.getByRole('link', { name: 'P2-2' })).toBeVisible()
  const file = page.waitForEvent('download')
  await trend.getByRole('button', { name: '导出 CSV' }).click()
  expect((await file).suggestedFilename()).toBe('dashboard-sample.csv')
  expect(calls.exports.at(-1)).toEqual({
    from: '2026-11-29', to: '2026-12-05', institutionId: '34', compare: 'true', comparisonThrough: '2026-12-04',
  })
})

test('chart legends toggle focus without removing data, and a pending date change retains the chart canvas', async ({ page }) => {
  const { state, calls } = await mockDashboard(page)
  await page.goto('/admin/dashboard')
  const trend = page.getByRole('region', { name: '区间趋势' })
  const key = trend.getByRole('button', { name: '完成订单', exact: true })
  await key.press('Enter')
  await expect(key).toHaveAttribute('aria-pressed', 'true')
  await expect(trend.getByText('已聚焦完成订单')).toBeVisible()
  await key.press('Enter')
  await expect(key).toHaveAttribute('aria-pressed', 'false')
  await expect(trend.getByText('已聚焦完成订单')).toHaveCount(0)

  const priorCanvas = await trend.locator('.report-chart canvas').first().elementHandle()
  let finish
  state.waitForReport = new Promise(resolve => { finish = resolve })
  await trend.getByRole('button', { name: '最近 30 日' }).click()
  await expect(trend.getByText(/正在更新趋势/)).toBeVisible()
  await expect(trend.getByText(/2026-11-29 至 2026-12-05/)).toBeVisible()
  expect(await priorCanvas.evaluate(canvas => canvas.isConnected)).toBe(true)
  finish()
  await expect(trend.getByText(/2026-11-06 至 2026-12-05/)).toBeVisible()
  expect(await priorCanvas.evaluate(canvas => canvas.isConnected)).toBe(true)
  expect(calls.overview).toBe(1)

  const roles = page.getByRole('region', { name: '账号角色构成' })
  await expect(roles.getByRole('img')).toHaveAccessibleName(/用户账号：1,636 个/)
  const institution = roles.getByRole('button', { name: '机构账号', exact: true })
  await institution.press('Enter')
  await expect(institution).toHaveAttribute('aria-pressed', 'true')
  await expect(roles.getByRole('status')).toContainText('机构账号：128 个')
  await expect(roles.getByRole('button', { name: '停用账号' })).toHaveCount(0)
  const canvas = roles.locator('canvas').first()
  const bounds = await canvas.boundingBox()
  await canvas.click({ position: { x: bounds.width / 2 + 70, y: bounds.height / 2 } })
  await expect(roles.getByRole('status')).toContainText('用户账号：1,636 个')
})

test('hover mutes unrelated series and refreshed bars interpolate in the same canvas', async ({ page }) => {
  const { state } = await mockDashboard(page)
  await page.goto('/admin/dashboard')
  const trend = page.getByRole('region', { name: '区间趋势' })
  const canvas = trend.locator('.report-chart canvas').first()
  const shape = () => canvas.evaluate(canvas => {
    const { width, height } = canvas
    const pixels = canvas.getContext('2d').getImageData(0, 0, width, height).data
    let green = 0, orange = 0, x = 0, y = 0
    for (let row = 34; row < height - 29; row++) for (let col = 49; col < width / 3; col++) {
      const i = (row * width + col) * 4
      if (pixels[i + 3] !== 255) continue
      if (pixels[i] === 65 && pixels[i + 1] === 104 && pixels[i + 2] === 75) green++
      if (pixels[i] === 178 && pixels[i + 1] === 106 && pixels[i + 2] === 53) {
        orange++
        if (!x && row > height * .7) { x = col + 3; y = row }
      }
    }
    return { green, orange, x, y }
  })
  let initial
  await expect.poll(async () => { initial = await shape(); return initial.orange }).toBeGreaterThan(1500)
  await expect.poll(async () => { initial = await shape(); return initial.x }).toBeGreaterThan(0)
  await canvas.hover({ position: { x: initial.x, y: initial.y } })
  await expect.poll(async () => (await shape()).green).toBeLessThan(initial.green * .6)
  await trend.getByRole('heading', { name: '区间趋势' }).hover()
  await expect.poll(async () => (await shape()).green).toBeGreaterThan(initial.green * .95)

  await page.waitForTimeout(500)
  const before = (await shape()).green
  const original = await canvas.elementHandle()
  state.firstCreated = 1
  const samples = page.evaluate(() => new Promise(resolve => {
    const points = []
    const start = performance.now()
    function next(time) {
      const canvas = document.querySelector('.report-chart canvas')
      const { width, height } = canvas
      const pixels = canvas.getContext('2d').getImageData(0, 0, width, height).data
      let paint = 0
      for (let row = 34; row < height - 29; row++) for (let col = 49; col < width / 3; col++) {
        const i = (row * width + col) * 4
        if (pixels[i] === 65 && pixels[i + 1] === 104 && pixels[i + 2] === 75 && pixels[i + 3] === 255) paint++
      }
      points.push(paint)
      if (time - start >= 850) resolve(points)
      else requestAnimationFrame(next)
    }
    requestAnimationFrame(next)
  }))
  await page.getByRole('button', { name: '刷新数据' }).click()
  const frames = await samples
  const final = frames.at(-1)
  expect(final).toBeLessThan(before * .87)
  expect(frames.some(frame => frame < before * .98 && frame > final * 1.04)).toBe(true)
  expect(await original.evaluate(node => node.isConnected)).toBe(true)
})

for (const reducedMotion of ['no-preference', 'reduce']) {
  test(`bar, line and pie render entrance geometry with motion preference: ${reducedMotion}`, async ({ page }) => {
    await page.emulateMedia({ reducedMotion })
    await mockDashboard(page)
    await page.addInitScript(() => {
      const track = selector => new Promise(resolve => {
        const samples = []
        let start
        function sample(time) {
          const canvas = document.querySelector(selector)
          if (canvas?.width) {
            start ??= time
            if (time - start >= [105, 260, 600, 800][samples.length]) {
              const pixels = canvas.getContext('2d').getImageData(0, 0, canvas.width, canvas.height).data
              let painted = 0
              for (let i = 0; i < pixels.length; i += 4) {
                if (pixels[i] === 65 && pixels[i + 1] === 104 && pixels[i + 2] === 75 && pixels[i + 3] === 255) painted++
              }
              samples.push(painted)
            }
          }
          if (samples.length === 4) resolve(samples)
          else requestAnimationFrame(sample)
        }
        requestAnimationFrame(sample)
      })
      window.reportMotionSamples = [track('.report-chart canvas'), track('.report-role-canvas canvas')]
    })
    await page.goto('/admin/dashboard')
    const [bar, pie] = await page.evaluate(() => Promise.all(window.reportMotionSamples))
    for (const [early, middle, final, settled] of [bar, pie]) {
      expect(final).toBeGreaterThan(100)
      expect(final).toBeGreaterThan(settled * .98)
      if (reducedMotion === 'reduce') expect(early).toBeGreaterThan(final * .94)
      else {
        expect(early).toBeLessThan(final * .87)
        expect(middle).toBeGreaterThan(early)
      }
    }
    await page.goto('/admin/dashboard?days=30')
    const [line] = await page.evaluate(() => Promise.all(window.reportMotionSamples))
    expect(line[2]).toBeGreaterThan(100)
    // Thin antialiased lines can cover slightly different pixels after clipping settles.
    expect(line[2]).toBeGreaterThan(line[3] * .90)
    if (reducedMotion === 'reduce') expect(line[0]).toBeGreaterThan(line[2] * .94)
    else {
      expect(line[0]).toBeLessThan(line[2] * .88)
      expect(line[1]).toBeGreaterThan(line[0])
    }
  })
}
