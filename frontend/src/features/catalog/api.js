import { apiBase, http } from '@/shared/api/http'

export const searchInstitutions = (params, signal) => http.get('/institutions', { params, signal, authRequired: false })
export const institutionDetail = (id, signal) => http.get('/institutions/' + id, { signal, authRequired: false })
export const publicService = (id, signal) => http.get('/services/' + id, { signal, authRequired: false })
export const availability = (id, params, signal) => http.get('/services/' + id + '/availability', { params, signal, authRequired: false })

export function publicImage(path) {
  if (!/^\/api\/v1\/(?:institutions\/\d+|services\/\d+)\/media\/\d+$/.test(path)) return undefined
  return apiBase.replace(/\/$/, '') + path.slice('/api/v1'.length)
}
