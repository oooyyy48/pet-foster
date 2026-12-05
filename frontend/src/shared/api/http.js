import axios from 'axios'
import { ApiError, responseError } from './api-error'
import { requestId } from '@/shared/lib/submission'

export const apiBase = import.meta.env.VITE_API_BASE_URL || '/api/v1'
export const isCanceled = axios.isCancel

let sessionAccess

export function configureSession(access) {
  sessionAccess = access
}

function createHttp(responseType) {
  const client = axios.create({ baseURL: apiBase, responseType, timeout: 15000, allowAbsoluteUrls: false })

  client.interceptors.request.use((config) => {
    if (!config.headers.has('X-Request-Id')) {
      config.headers.set('X-Request-Id', requestId())
    }

    if (config.authRequired !== false && sessionAccess) {
      const session = sessionAccess.current()
      if (session.token) {
        config.headers.set('Authorization', 'Bearer ' + session.token)
        config.sessionVersion = session.version
        config.signal = config.signal
          ? AbortSignal.any([config.signal, session.signal])
          : session.signal
      }
    }
    return config
  })

  client.interceptors.response.use(async (response) => {
    const requestId = response.headers['x-request-id'] || response.config.headers.get('X-Request-Id')
    if (responseType === 'blob') {
      if (response.data instanceof Blob && !/^(?:text\/html|application\/json)\b/i.test(response.data.type)) {
        return { blob: response.data, headers: response.headers, requestId }
      }
    } else if (response.data?.code === 'OK' && Object.hasOwn(response.data, 'data')) {
      return response.data.data
    } else if (typeof response.data?.code === 'string' && response.data.code !== 'OK') {
      throw await responseError(response, requestId)
    }
    throw new ApiError('INVALID_RESPONSE', '服务返回了无法识别的响应。', { status: response.status, requestId })
  }, async (error) => {
    if (isCanceled(error)) throw error

    const { config, response } = error
    const requestId = response?.headers['x-request-id'] || config?.headers?.get('X-Request-Id')
    if (response) {
      if (response.status === 401 && config?.sessionVersion !== undefined) {
        sessionAccess?.invalidate(config.sessionVersion)
      }
      throw await responseError(response, requestId)
    }
    const timeout = error.code === 'ECONNABORTED' || error.code === 'ETIMEDOUT'
    throw new ApiError(timeout ? 'TIMEOUT' : 'NETWORK_ERROR',
      timeout ? '请求超时，请稍后重试。' : '无法连接服务，请检查网络后重试。', { requestId })
  })
  return client
}

export const http = createHttp('json')
export const downloadHttp = createHttp('blob')
