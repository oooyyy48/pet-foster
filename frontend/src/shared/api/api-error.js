const statusMessages = {
  400: '请求参数无效。',
  401: '请登录后重试。',
  403: '当前账号没有访问权限。',
  404: '资源不存在或无法访问。',
  409: '当前状态已变化，请刷新后重试。',
  429: '请求过于频繁，请稍后重试。',
}

export class ApiError extends Error {
  constructor(code, message, { status, requestId } = {}) {
    super(message)
    this.name = 'ApiError'
    this.code = code
    this.status = status
    this.requestId = requestId
  }
}

export async function responseError(response, requestId) {
  let data = response.data
  if (data instanceof Blob && !data.type.startsWith('text/html')) {
    try {
      data = JSON.parse(await data.text())
    } catch {
      data = null
    }
  }
  const { status } = response
  const envelope = typeof data?.code === 'string' && data.code !== 'OK'
  return new ApiError(
    envelope ? data.code : 'HTTP_ERROR',
    envelope && typeof data.message === 'string' && data.message
      ? data.message
      : statusMessages[status] || '服务暂时不可用，请稍后重试。',
    { status, requestId },
  )
}
