import { AxiosError, CanceledError } from 'axios'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { configureSession, downloadHttp, http } from '@/shared/api/http'
import { ApiError } from '@/shared/api/api-error'

function adapter(data, status = 200, inspect = () => {}) {
  return async (config) => {
    inspect(config)
    const response = { data, status, config, headers: { 'x-request-id': 'test-reply' } }
    if (status >= 400) throw new AxiosError('HTTP request failed', 'ERR_BAD_REQUEST', config, null, response)
    return response
  }
}

afterEach(() => configureSession(undefined))

describe('shared API clients', () => {
  it('unwraps JSON while preserving decimal strings and large IDs', async () => {
    const data = { id: '9007199254740993', amount: '10.20' }
    const result = await http.get('/me', { adapter: adapter({ code: 'OK', data }, 200, (config) => {
      expect(config.headers.get('X-Request-Id')).toMatch(/^[a-zA-Z0-9._-]{1,64}$/)
    }) })
    expect(result).toEqual(data)
  })

  it('maps protected 401 to the version that sent the token and keeps public 401 local', async () => {
    const invalidate = vi.fn()
    configureSession({
      current: () => ({ token: 'test-token', version: 7, signal: new AbortController().signal }),
      invalidate,
    })
    await expect(http.get('/me', { adapter: adapter({ code: 'UNAUTHENTICATED' }, 401, (config) => {
      expect(config.headers.get('Authorization')).toBe('Bearer test-token')
    }) })).rejects.toMatchObject({ code: 'UNAUTHENTICATED', requestId: 'test-reply' })
    await expect(http.post('/auth/login', {}, { authRequired: false, adapter: adapter({ code: 'BAD_CREDENTIALS' }, 401, (config) => {
      expect(config.headers.get('Authorization')).toBeUndefined()
    }) })).rejects.toMatchObject({ code: 'BAD_CREDENTIALS' })
    expect(invalidate.mock.calls).toEqual([[7]])
  })

  it('keeps Blob headers and decodes JSON error attachments', async () => {
    const file = new Blob(['test'], { type: 'text/csv' })
    await expect(downloadHttp.get('/report', { adapter: adapter(file) })).resolves.toMatchObject({
      blob: file, requestId: 'test-reply',
    })
    const error = new Blob(['{"code":"NOT_FOUND","message":"资源不存在"}'], { type: 'application/json' })
    await expect(downloadHttp.get('/report', { adapter: adapter(error, 404) })).rejects.toMatchObject({
      code: 'NOT_FOUND', message: '资源不存在', status: 404,
    })
    await expect(downloadHttp.get('/report', { adapter: adapter(new Blob(['html'], { type: 'text/html' })) }))
      .rejects.toBeInstanceOf(ApiError)
  })

  it('combines page and session cancellation', async () => {
    const page = new AbortController()
    const session = new AbortController()
    configureSession({ current: () => ({ token: 'test-token', version: 1, signal: session.signal }) })
    const response = http.get('/me', {
      signal: page.signal,
      adapter: async (config) => {
        page.abort()
        expect(config.signal.aborted).toBe(true)
        throw new CanceledError()
      },
    })
    await expect(response).rejects.toBeInstanceOf(CanceledError)
  })
})
