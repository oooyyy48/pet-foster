import { http } from '@/shared/api/http'

export const getProfile = () => http.get('/institution/profile')
export const getReviews = (page, signal) => http.get('/institution/review-submissions', { params: { page }, signal })
export const submitReview = (data, signal) => http.post('/institution/review-submissions', data, { signal })
export const saveProfile = (data, signal) => http.put('/institution/profile', data, { signal })
export const latestLocationChange = (signal) => http.get('/institution/location-change-requests/latest', { signal })
export const submitLocationChange = (data, signal) => http.post('/institution/location-change-requests', data, { signal })
export const saveEnvironment = (fileIds, signal) => http.put('/institution/profile/environment-media', { fileIds }, { signal })

const reviewBase = '/admin/institutions/reviews'
export const reviewQueue = (params, signal) => http.get(reviewBase, { params, signal })
export const reviewDetail = (id, signal) => http.get(reviewBase + '/' + id, { signal })
export const decideReview = (id, data, signal) => http.patch(reviewBase + '/' + id, data, { signal })

const serviceBase = '/institution/services'
// The list endpoint only filters by archive state. Read each page once per view
// so the overview and the local search always cover the same set of packages.
export async function listServices(archived, signal) {
  const items = new Map()
  for (let page = 1; ; page++) {
    const result = await http.get(serviceBase, { params: { page, pageSize: 100, archived }, signal })
    for (const item of result.items) items.set(item.id, item)
    if (!result.items.length || page * result.pageSize >= result.total) break
  }
  return [...items.values()]
}
export const getService = (id, signal) => http.get(serviceBase + '/' + id, { signal })
export const saveService = (id, data, signal) => id
  ? http.put(serviceBase + '/' + id, data, { signal })
  : http.post(serviceBase, data, { signal })
export const setServiceStatus = (id, status, signal) => http.patch(serviceBase + '/' + id + '/status', { status }, { signal })
export const archiveService = (id, signal) => http.delete(serviceBase + '/' + id, { signal })
export const restoreService = (id, signal) => http.post(serviceBase + '/' + id + '/restore', null, { signal })
export const listCapacity = (id, params, signal) => http.get(serviceBase + '/' + id + '/capacity-days', { params, signal })
export const setCapacity = (id, data, signal) => http.put(serviceBase + '/' + id + '/capacity-days', data, { signal })
