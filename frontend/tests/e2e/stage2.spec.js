import { randomInt, randomUUID } from 'node:crypto'
import { expect, test } from '@playwright/test'
import { amapScript, stubAmap } from './amap-fixture'

const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/ZH8AAAAASUVORK5CYII=', 'base64')
const image = { name: 'phase2.png', mimeType: 'image/png', buffer: png }
const pdf = { name: 'phase2.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4\n1 0 obj\n<<>>\nendobj\n%%EOF\n') }
const password = 'Stage2-Test-' + randomUUID()
const phone = () => '139' + String(randomInt(100000000)).padStart(8, '0')
const admin = { phone: process.env.E2E_ADMIN_PHONE, password: process.env.E2E_ADMIN_PASSWORD }

async function login(page, account, redirect, identity = '宠物主人') {
  await page.goto('/login' + (redirect ? '?redirect=' + encodeURIComponent(redirect) : ''))
  await page.getByRole('radiogroup', { name: '身份' }).getByText(identity, { exact: true }).click()
  await expect(page.getByRole('radio', { name: identity })).toBeChecked()
  await page.getByLabel('账号（手机号、邮箱或昵称）').fill(account.phone)
  await page.getByLabel('密码', { exact: true }).fill(account.password)
  await page.getByRole('button', { name: '登录', exact: true }).click()
}

function date(offset) {
  const now = new Date(Date.now() + (8 + 24 * offset) * 3600000)
  return now.toISOString().slice(0, 10)
}

test('approved supply, nightly capacity and pet setup from three browser roles', async ({ browser, request }) => {
  test.skip(process.env.E2E_REAL_API !== '1', 'Requires an isolated Spring Boot and MySQL instance')
  test.setTimeout(90000)
  const name = '联调寄养 ' + randomUUID().slice(0, 8)
  const service = '猫咪独立住宿'
  const contexts = await Promise.all([browser.newContext(), browser.newContext(), browser.newContext()])
  const [owner, operator, customer] = await Promise.all(contexts.map((context) => context.newPage()))

  try {
    const ownerAccount = { phone: phone(), password }
    const customerAccount = { phone: phone(), password }
    for (const [account, role] of [[ownerAccount, 'INSTITUTION'], [customerAccount, 'CUSTOMER']]) {
      const response = await request.post('/api/v1/auth/register', { data: { ...account, role } })
      expect(response.status()).toBe(201)
    }

    await login(owner, ownerAccount, undefined, '寄养机构')
    await expect(owner.getByRole('heading', { name: '机构入驻', exact: true })).toBeVisible()
    const fields = {
      机构名称: name, 城市编码: '310101', 地址: '联调路 18 号',
      '经度（GCJ‑02）': '121.47', '纬度（GCJ‑02）': '31.23', 联系人: '测试联系人', 联系电话: '13900000000', 机构介绍: '专用联调场地',
    }
    for (const [label, value] of Object.entries(fields)) await owner.getByLabel(label, { exact: true }).fill(value)
    await owner.getByRole('button', { name: '确认手填位置' }).click()
    await owner.getByLabel('周一营业', { exact: true }).check()
    await owner.getByLabel('选择资质文件').setInputFiles([image, pdf])
    await owner.getByRole('button', { name: '提交审核' }).click()
    await expect(owner.getByRole('heading', { name: '第 1 次送审 · 入驻 · 待审核' })).toBeVisible()

    await login(operator, admin, '/admin/institution-reviews', '管理员')
    await operator.getByRole('link', { name: name + ' · 第 1 次送审' }).click()
    await expect(operator.getByRole('heading', { name: '送审快照' })).toBeVisible()
    await operator.getByRole('button', { name: '读取营业执照' }).first().click()
    await expect(operator.getByRole('img', { name: '营业执照' })).toBeVisible()
    await operator.getByRole('button', { name: '读取营业执照' }).click()
    await expect(operator.getByRole('link', { name: '打开营业执照' })).toHaveAttribute('href', /^blob:/)
    await operator.getByLabel('审核决定').selectOption('REJECTED')
    await operator.getByLabel('审核说明').fill('请更新机构介绍')
    await operator.getByRole('button', { name: '保存审核结果' }).click()
    await operator.getByRole('dialog', { name: '确认提交审核结果' }).getByRole('button', { name: '确认提交' }).click()
    await expect(operator.getByText('审核结果已保存。')).toBeVisible()
    await owner.getByRole('button', { name: '刷新审核状态' }).click()
    await expect(owner.getByText('请更新机构介绍')).toBeVisible()
    await owner.getByLabel('机构介绍').fill('已更新的机构介绍')
    await owner.getByLabel('选择资质文件').setInputFiles(image)
    await owner.getByRole('button', { name: '提交审核' }).click()
    await expect(owner.getByRole('heading', { name: '第 2 次送审 · 入驻 · 待审核' })).toBeVisible()

    await operator.getByRole('link', { name: '返回机构审核' }).click()
    await operator.getByRole('link', { name: name + ' · 第 2 次送审' }).click()
    await operator.getByLabel('审核决定').selectOption('APPROVED')
    await operator.getByLabel('审核说明').fill('资料齐备')
    await operator.getByRole('button', { name: '保存审核结果' }).click()
    await operator.getByRole('dialog', { name: '确认提交审核结果' }).getByRole('button', { name: '确认提交' }).click()
    await expect(operator.getByText('审核结果已保存。')).toBeVisible()
    await owner.getByRole('button', { name: '刷新审核状态' }).click()
    await expect(owner).toHaveURL('/institution/dashboard')
    await owner.getByRole('button', { name: '机构管理', exact: true }).click()
    await owner.getByRole('link', { name: '审核历史' }).click()
    await expect(owner.getByRole('heading', { name: '第 2 次送审 · 入驻 · 审核通过' })).toBeVisible()

    await owner.getByRole('link', { name: '机构资料', exact: true }).click()
    await owner.getByLabel('机构介绍').fill('审核通过后更新的介绍')
    await owner.getByRole('button', { name: '保存资料', exact: true }).click()
    await expect(owner.getByText('机构资料已保存。')).toBeVisible()
    await owner.getByLabel('添加环境照片').setInputFiles(image)
    await owner.getByRole('button', { name: '保存环境照片' }).click()
    await expect(owner.getByText('环境照片已保存。')).toBeVisible()

    await owner.getByRole('button', { name: '寄养运营', exact: true }).click()
    await owner.getByRole('link', { name: '寄养套餐', exact: true }).click()
    await owner.getByRole('link', { name: '新建套餐' }).click()
    await owner.getByLabel('套餐名称').fill(service)
    await owner.getByLabel('宠物类型').selectOption('CAT')
    await owner.getByLabel('每晚价格（元）').fill('46.50')
    await owner.getByLabel('默认日容量').fill('2')
    await owner.getByLabel('服务说明').fill('独立猫屋')
    await owner.getByLabel('添加环境照片').setInputFiles(image)
    await owner.getByLabel('添加饮食图片').setInputFiles(image)
    await owner.getByRole('button', { name: '创建并设置日容量' }).click()
    await expect(owner.getByRole('heading', { name: '日容量', exact: true })).toBeVisible()
    const capacityPath = new URL(owner.url()).pathname
    const setRange = async (from, to) => {
      await owner.getByLabel('起始日期', { exact: true }).fill(from)
      await owner.getByLabel('截止日期（不含）', { exact: true }).fill(to)
      await owner.getByRole('button', { name: '查看日期' }).click()
    }
    const first = date(2)
    const second = date(3)
    const end = date(4)
    await setRange(first, second)
    await owner.getByRole('button', { name: '应用容量设置' }).click()
    await expect(owner.getByText('已补开区间内尚未开放的日期。')).toBeVisible()
    await owner.getByRole('link', { name: '返回寄养套餐' }).click()
    await owner.getByRole('button', { name: '启用', exact: true }).click()
    await expect(owner.getByText('套餐已启用。')).toBeVisible()

    const plain = '/institutions?keyword=' + encodeURIComponent(name)
    const query = new URLSearchParams({ keyword: name, checkIn: first, checkOut: end, cityCode: '310101', petSpecies: 'CAT', minPrice: '46', maxPrice: '47', sort: 'PRICE' })
    const stay = '/institutions?' + query
    await customer.goto(stay)
    await expect(customer.getByRole('heading', { name: '这一页没有寄养机构' })).toBeVisible()
    await customer.goto(plain)
    await customer.getByRole('link', { name }).click()
    const quickView = customer.getByRole('dialog', { name })
    await expect(quickView.getByText('审核通过后更新的介绍')).toBeVisible()
    await expect(quickView.getByRole('img', { name: name + ' 环境照片 1' })).toBeVisible()
    await quickView.getByRole('link', { name: '查看完整主页与评价' }).click()
    await expect(customer).toHaveURL(/\/institutions\/\d+$/)
    await expect(customer.getByText('审核通过后更新的介绍')).toBeVisible()
    await expect(customer.getByRole('img', { name: name + ' 环境照片 1' })).toBeVisible()
    await customer.getByRole('button', { name: '查看' + service + '环境照片第 1 张' }).click()
    const packageImages = customer.getByRole('dialog', { name: service + ' 环境与饮食图片' })
    await expect(packageImages.getByRole('img', { name: service + ' 环境照片 1' })).toBeVisible()
    await packageImages.getByRole('button', { name: /饮食图片/ }).click()
    await expect(packageImages.getByRole('img', { name: service + ' 饮食图片 1' })).toBeVisible()
    await customer.keyboard.press('Escape')
    await expect(packageImages).toBeHidden()
    await customer.getByLabel('入住日期').fill(first)
    await customer.getByLabel('离店日期').fill(end)
    await customer.getByRole('button', { name: '查看可用量' }).click()
    await expect(customer.getByText('所选日期不可预约')).toBeVisible()
    await expect(customer.getByText(second + ' · 未开放')).toBeVisible()
    const detail = customer.url()

    await owner.goto(capacityPath)
    await setRange(second, end)
    await owner.getByLabel('更新方式').selectOption('explicit')
    await owner.getByLabel('容量', { exact: true }).fill('0')
    await owner.getByRole('button', { name: '应用容量设置' }).click()
    await expect(owner.getByText('已更新所选区间的容量。')).toBeVisible()
    await customer.goto(detail)
    await expect(customer.getByText(second + ' · 无剩余名额')).toBeVisible()
    await customer.goto(stay)
    await expect(customer.getByRole('heading', { name: '这一页没有寄养机构' })).toBeVisible()

    await owner.getByLabel('容量', { exact: true }).fill('3')
    await owner.getByRole('button', { name: '应用容量设置' }).click()
    await expect(owner.getByText('已更新所选区间的容量。')).toBeVisible()
    await customer.goto(stay)
    await expect(customer.getByRole('link', { name })).toBeVisible()

    await stubAmap(customer)
    await customer.getByRole('button', { name: '显示地图' }).click()
    await expect(customer.locator('.institution-map-marker')).toHaveCount(1)
    await expect(customer.locator('.institution-map-marker')).toHaveAttribute('title', name)
    await customer.unroute(amapScript)
    await stubAmap(customer, { unavailable: true })
    await customer.reload()
    await customer.getByRole('button', { name: '显示地图' }).click()
    await expect(customer.getByText('地图暂不可用。可继续使用机构列表。')).toBeVisible()

    await customer.getByRole('link', { name }).click()
    await expect(customer.getByRole('dialog', { name }).getByText('所选日期可预约')).toBeVisible()
    await customer.getByRole('dialog', { name }).getByRole('link', { name: '预约准备' }).click()
    await expect(customer).toHaveURL(/\/login\?redirect=/)
    const redirect = new URL(customer.url()).searchParams.get('redirect')
    await login(customer, customerAccount, redirect)
    await customer.getByRole('link', { name: '新增宠物并返回' }).click()
    await customer.getByLabel('宠物名字').fill('小满')
    await expect(customer.getByLabel('宠物类型')).toHaveValue('CAT')
    await customer.getByRole('button', { name: '保存宠物资料' }).click()
    await expect(customer).toHaveURL(url => url.pathname + url.search.replace(/&?petId=\d+/, '') === redirect)
    await expect(customer.getByRole('radio', { name: '小满' })).toBeChecked()

    await customer.goto('/account/pets')
    await customer.getByRole('button', { name: '小满', exact: true }).click()
    await customer.getByRole('button', { name: '编辑资料', exact: true }).click()
    await customer.getByLabel('品种').fill('狸花')
    await customer.getByRole('button', { name: '保存宠物资料' }).click()
    await expect(customer.getByRole('dialog').getByText('狸花', { exact: true })).toBeVisible()
    await customer.getByRole('button', { name: '归档', exact: true }).click()
    await customer.getByRole('button', { name: '确认归档' }).click()
    await expect(customer.getByRole('heading', { name: '暂无宠物资料' })).toBeVisible()
    await customer.getByLabel('显示已归档宠物').check()
    await expect(customer.getByText('猫 · 狸花 · 已归档')).toBeVisible()
    await customer.getByRole('button', { name: /的账户菜单/ }).click()
    await customer.getByRole('link', { name: '个人资料', exact: true }).click()
    await customer.getByLabel('昵称').fill('联调用户')
    await customer.locator('input[type=file]').setInputFiles(image)
    await customer.getByRole('button', { name: '保存头像', exact: true }).click()
    await expect(customer.getByText('头像已更新。')).toBeVisible()
    await customer.getByRole('button', { name: '保存个人资料' }).click()
    await expect(customer.getByRole('img', { name: '当前头像' })).toBeVisible()
  } finally {
    await Promise.all(contexts.map((context) => context.close()))
  }
})
