import { http } from '@/shared/api/http'

export function uploadMedia(file, purpose, signal) {
  const data = new FormData()
  data.append('file', file)
  data.append('purpose', purpose)
  return http.post('/media', data, { signal })
}

export function mediaId(path) {
  return String(path).match(/\/media\/(\d+)$/)?.[1]
}
