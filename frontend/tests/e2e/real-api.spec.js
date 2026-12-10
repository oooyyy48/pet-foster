import { randomInt, randomUUID } from 'node:crypto'
import { writeFile } from 'node:fs/promises'
import { expect, test } from '@playwright/test'

const api = '/api/v1'
const adminPhone = process.env.E2E_ADMIN_PHONE
const adminPassword = process.env.E2E_ADMIN_PASSWORD
const sampleFile = process.env.E2E_SAMPLE_FILE
const password = 'Stage1-Test-' + randomUUID()
const phone = () => '139' + String(randomInt(100000000)).padStart(8, '0')

const profile = {
  name: '阶段一接口测试寄养机构 ' + randomUUID().slice(0, 8),
  description: '用于独立联调库的临时档案',
  cityCode: '310101',
  address: '测试地址',
  longitude: '121.470000',
  latitude: '31.230000',
  coordinateSystem: 'GCJ02',
  timeZone: 'Asia/Shanghai',
  contactName: '测试联系人',
  contactPhone: '13900000000',
  openingHours: { MON: '09:00-18:00' },
}
const pixel = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/ZH8AAAAASUVORK5CYII=', 'base64')

test.skip(process.env.E2E_REAL_API !== '1', 'Requires an isolated Spring Boot and MySQL instance')

function auth(token) {
  return { headers: { Authorization: 'Bearer ' + token } }
}

async function read(response, status = 200, code = 'OK') {
  expect(response.status()).toBe(status)
  const body = await response.json()
  expect(body.code).toBe(code)
  return body
}

async function tokenFor(request, credentials) {
  const { data } = await read(await request.post(api + '/auth/login', { data: credentials }))
  return data.accessToken
}

async function upload(request, token, purpose) {
  const { data } = await read(await request.post(api + '/media', {
    ...auth(token),
    multipart: { purpose, file: { name: 'stage1.png', mimeType: 'image/png', buffer: pixel } },
  }), 201)
  expect(typeof data.id).toBe('string')
  return data.id
}

async function registerInBrowser(page, role) {
  const credentials = { phone: phone(), password, role }
  await page.goto(role === 'INSTITUTION'
    ? '/register?role=INSTITUTION&redirect=%2Finstitution%2Fonboarding' : '/register')
  if (role === 'INSTITUTION') await expect(page.getByRole('radio', { name: '寄养机构' })).toBeChecked()
  await page.getByLabel('手机号').fill(credentials.phone)
  await page.getByLabel('密码', { exact: true }).fill(password)
  await page.getByLabel('确认密码', { exact: true }).fill(password)
  await page.getByLabel('昵称').fill(role === 'CUSTOMER' ? '测试宠物主人' : '测试机构账号')
  await page.getByRole('button', { name: '创建账号' }).click()
  await expect(page.getByRole('status')).toHaveText('账号已创建，请登录。')
  return credentials
}

async function fillLogin(page, credentials, inputPassword = credentials.password) {
  if (credentials.role) {
    const label = { CUSTOMER: '宠物主人', INSTITUTION: '寄养机构', ADMIN: '管理员' }[credentials.role]
    await page.getByRole('radiogroup', { name: '身份' }).getByText(label, { exact: true }).click()
    await expect(page.getByRole('radio', { name: label })).toBeChecked()
  }
  await page.getByLabel('账号（手机号、邮箱或昵称）').fill(credentials.phone)
  await page.getByLabel('密码', { exact: true }).fill(inputPassword)
  await page.getByRole('button', { name: '登录', exact: true }).click()
}

test('real API covers account roles, review states, payloads and revoked sessions', async ({ browser, request }) => {
  test.setTimeout(90000)
  expect(adminPhone && adminPassword, 'Set E2E_ADMIN_PHONE and E2E_ADMIN_PASSWORD').toBeTruthy()
  const accounts = await Promise.all([browser.newContext(), browser.newContext(), browser.newContext()])
  try {
    const [customer, institution, admin] = await Promise.all(accounts.map((context) => context.newPage()))
    const customerCredentials = await registerInBrowser(customer, 'CUSTOMER')
    const institutionCredentials = await registerInBrowser(institution, 'INSTITUTION')
    const adminCredentials = { phone: adminPhone, password: adminPassword, role: 'ADMIN' }

    await customer.goto('/account/orders?source=stage1')
    await expect(customer).toHaveURL(/\/login\?redirect=/)
    await fillLogin(customer, customerCredentials, 'wrong-password')
    await expect(customer.getByRole('alert')).toContainText('账号、密码或身份不匹配')
    await expect(customer).toHaveURL(/\/login\?redirect=/)
    await fillLogin(customer, customerCredentials)
    await expect(customer).toHaveURL('/account/orders?source=stage1')
    await customer.reload()
    await expect(customer.getByRole('heading', { name: '我的预约' })).toBeVisible()
    await customer.goto('/admin/dashboard')
    await expect(customer.getByRole('heading', { name: '访问受限' })).toBeVisible()
    await customer.getByRole('link', { name: '返回工作区' }).click()
    await expect(customer).toHaveURL('/account')

    await fillLogin(institution, institutionCredentials)
    await expect(institution.getByRole('heading', { name: '尚未建立机构档案' })).toBeVisible()
    await institution.reload()
    await expect(institution.getByRole('heading', { name: '尚未建立机构档案' })).toBeVisible()

    await admin.goto('/login?redirect=%2Faccount%2Forders')
    await fillLogin(admin, adminCredentials)
    await expect(admin).toHaveURL('/admin/dashboard')
    await admin.reload()
    await expect(admin.getByRole('heading', { name: '管理看板' })).toBeVisible()

    const [customerToken, institutionToken, adminToken] = await Promise.all([
      tokenFor(request, customerCredentials), tokenFor(request, institutionCredentials), tokenFor(request, adminCredentials),
    ])
    const me = await read(await request.get(api + '/me', auth(customerToken)))
    expect(me.data.role).toBe('CUSTOMER')
    expect(typeof me.data.id).toBe('string')
    const submit = async () => {
      const fileId = await upload(request, institutionToken, 'INSTITUTION_DOCUMENT')
      return (await read(await request.post(api + '/institution/review-submissions', {
        ...auth(institutionToken), data: { profile, documents: [{ fileId, documentType: 'BUSINESS_LICENSE' }] },
      }), 201)).data.id
    }
    const decide = async (id, decision, note) => read(await request.patch(api + '/admin/institutions/reviews/' + id, {
      ...auth(adminToken), data: { decision, note },
    }))

    const first = await submit()
    await institution.reload()
    await expect(institution.getByRole('heading', { name: '待审核', exact: true })).toBeVisible()
    await decide(first, 'REJECTED', '请补充材料')
    await institution.reload()
    await expect(institution.getByRole('heading', { name: '审核驳回', exact: true })).toBeVisible()
    await expect(institution.getByText('请补充材料')).toBeVisible()
    await decide(await submit(), 'APPROVED', '测试通过')
    await institution.reload()
    await expect(institution).toHaveURL('/institution/dashboard')
    await expect(institution.getByRole('heading', { name: '机构工作台' })).toBeVisible()

    const service = await read(await request.post(api + '/institution/services', {
      ...auth(institutionToken),
      data: { name: '测试套餐', petSpecies: 'CAT', nightlyPrice: '45.00', defaultCapacity: 2, description: '测试套餐' },
    }), 201)
    const serviceDay = (offset) => new Date(Date.now() + offset * 86400000).toISOString().slice(0, 10)
    await read(await request.put(api + '/institution/services/' + service.data.id + '/capacity-days', {
      ...auth(institutionToken), data: { checkIn: serviceDay(2), checkOut: serviceDay(10) },
    }))
    await read(await request.patch(api + '/institution/services/' + service.data.id + '/status', {
      ...auth(institutionToken), data: { status: 'ACTIVE' },
    }))

    const avatarId = await upload(request, customerToken, 'AVATAR')
    const avatar = await read(await request.put(api + '/me/profile', {
      ...auth(customerToken), data: { nickname: '测试宠物主人', avatarFileId: avatarId },
    }))
    expect(avatar.data.avatarFileId).toBe(avatarId)
    const imageId = await upload(request, institutionToken, 'INSTITUTION_ENVIRONMENT')
    const environment = await read(await request.put(api + '/institution/profile/environment-media', {
      ...auth(institutionToken), data: { fileIds: [imageId] },
    }))
    expect(environment.data.environmentImages[0]).toContain('/media/' + imageId)

    const mediaRequest = institution.waitForResponse((response) =>
      new URL(response.url()).pathname === `${api}/media/${imageId}` && response.request().method() === 'GET')
    await institution.goto('/institution/profile')
    const media = await mediaRequest
    expect(media.status()).toBe(200)
    const blob = { contentType: media.headers()['content-type'], bytes: (await media.body()).length,
      tracked: !!media.headers()['x-request-id'] }
    expect(blob).toEqual({ contentType: 'image/png', bytes: pixel.length, tracked: true })
    const denied = await request.get(`${api}/media/${imageId}`, auth(customerToken))
    const failure = await read(denied, 404, 'NOT_FOUND')
    const fileError = { status: denied.status(), code: failure.code, message: failure.message,
      tracked: !!denied.headers()['x-request-id'] }
    expect(fileError).toMatchObject({ status: 404, code: 'NOT_FOUND', tracked: true })

    const topup = await read(await request.post(api + '/wallet/demo-topups', {
      ...auth(customerToken), data: { requestId: randomUUID(), amount: '10.20' },
    }))
    expect(topup.data.amount).toBe('10.20')
    const datePath = api + '/admin/orders/9223372036854775807/check-out'
    const checkout = (actualCheckoutAt) => request.post(datePath, {
      ...auth(adminToken), data: { reason: '阶段一日期绑定测试', actualCheckoutAt },
    })
    const offset = await read(await checkout('2026-12-01T09:30:00+08:00'), 404, 'NOT_FOUND')
    await read(await checkout('2026-12-01T09:30:00'), 400, 'INVALID_REQUEST')

    const pageEdge = await read(await request.get(api + '/institutions', {
      params: { keyword: profile.name, page: 100000, pageSize: 100 },
    }))
    expect(pageEdge.data).toMatchObject({ items: [], total: 1, page: 100000, pageSize: 100 })
    const pageError = await read(await request.get(api + '/institutions?page=1&pageSize=101'), 400, 'INVALID_REQUEST')
    await read(await request.get(api + '/institutions?page=0'), 400, 'INVALID_REQUEST')
    const duplicate = await read(await request.post(api + '/auth/register', {
      data: { ...customerCredentials, role: 'CUSTOMER' },
    }), 409, 'PHONE_ALREADY_REGISTERED')

    await read(await request.patch(api + '/admin/accounts/' + me.data.id + '/status', {
      ...auth(adminToken), data: { status: 'DISABLED', reason: '阶段一会话失效测试' },
    }))
    const stale = await read(await request.get(api + '/me', auth(customerToken)), 401, 'UNAUTHENTICATED')
    // A saved session is revalidated on a protected page, including in a production build.
    await customer.reload()
    await expect(customer.getByText('会话已失效，请重新登录。')).toBeVisible()
    await expect(customer).toHaveURL(/\/login\?redirect=/)
    await expect(customer.getByRole('status')).toHaveCount(1)

    const searchRequest = customer.waitForRequest((entry) => new URL(entry.url()).pathname === api + '/institutions')
    await customer.goto('/institutions?keyword=' + encodeURIComponent(profile.name))
    expect((await searchRequest).headers().authorization).toBeUndefined()
    await expect(customer.getByRole('link', { name: profile.name }).first()).toBeVisible()
    await admin.getByRole('button', { name: '退出登录' }).click()
    await admin.goto('/admin/dashboard')
    await expect(admin).toHaveURL(/\/login\?redirect=/)

    if (sampleFile) {
      const sanitize = (body, data) => ({ ...body, data })
      const sample = {
        me: sanitize(me, { id: '1001', phone: '13900000000', role: me.data.role, nickname: '测试宠物主人', email: null }),
        publicPage: pageEdge,
        invalidPage: pageError,
        businessError: duplicate,
        staleToken: stale,
        privateMedia: blob,
        privateMediaDenied: fileError,
        scalarId: { request: { avatarFileId: '1002' }, response: { code: avatar.code, avatarFileId: '1002' } },
        arrayIds: { request: { fileIds: ['1003'] }, response: { code: environment.code, environmentImages: ['/api/v1/institutions/1004/media/1003'] } },
        decimal: { request: { amount: '10.20' }, response: { code: topup.code, amount: topup.data.amount } },
        offsetDateTime: { request: { actualCheckoutAt: '2026-12-01T09:30:00+08:00' }, response: offset },
      }
      await writeFile(sampleFile, JSON.stringify(sample, null, 2) + '\n')
    }
  } finally {
    await Promise.all(accounts.map((context) => context.close()))
  }
})

test('an expired saved session redirects once and keeps public pages available', async ({ page }) => {
  await page.addInitScript(() => {
    if (!sessionStorage.getItem('e2e-seeded')) {
      sessionStorage.setItem('e2e-seeded', '1')
      sessionStorage.setItem('paw-neighbors.session', JSON.stringify({ token: 'expired-test-token', expiresAt: Date.now() - 5000 }))
    }
  })
  await page.goto('/account/orders')
  await expect(page.getByText('会话已失效，请重新登录。')).toBeVisible()
  await expect(page).toHaveURL(/\/login\?redirect=/)
  await page.goto('/institutions')
  await expect(page.getByRole('heading', { name: '查找寄养机构', exact: true })).toBeVisible()
  await expect(page.getByRole('heading', { name: '正在查找寄养机构' })).toHaveCount(0)
  await expect(page.getByText('搜索暂时不可用')).toHaveCount(0)
})
