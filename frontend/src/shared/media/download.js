import { downloadHttp } from '@/shared/api/http'

const privateUrls = new Set()

export function downloadMedia(id, options = {}) {
  return downloadHttp.get('/media/' + encodeURIComponent(id), options)
}

export function privateObjectUrl(blob) {
  const url = URL.createObjectURL(blob)
  privateUrls.add(url)
  return url
}

export function releasePrivateObjectUrl(url) {
  if (privateUrls.delete(url)) URL.revokeObjectURL(url)
}

export function clearPrivateObjectUrls() {
  for (const url of privateUrls) releasePrivateObjectUrl(url)
}
