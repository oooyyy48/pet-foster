import { http } from '@/shared/api/http'

const favorites = '/favorites'
export const listFavorites = (page, signal, pageSize) => http.get(favorites, { params: { page, pageSize }, signal })
export const addFavorite = (id, signal) => http.put(favorites + '/' + id, undefined, { signal })
export const removeFavorite = (id, signal) => http.delete(favorites + '/' + id, { signal })

const reviewPath = (id) => '/orders/' + id + '/reviews'
export const orderReview = (id, signal) => http.get(reviewPath(id), { signal })
export const createReview = (id, data, signal) => http.post(reviewPath(id), data, { signal })
export const reviewsFor = (id, page, signal) => http.get(id ? '/institutions/' + id + '/reviews' : '/institution/reviews', {
  params: { page }, signal, authRequired: !id,
})
export const replyToReview = (id, content, signal) => http.put('/institution/reviews/' + id + '/reply', { content }, { signal })

const complaintPath = (role) => (role === 'customer' ? '' : '/' + role) + '/complaints'
export const orderComplaints = (id, signal) => http.get('/orders/' + id + '/complaints', { signal })
export const openComplaint = (id, data, signal) => http.post('/orders/' + id + '/complaints', data, { signal })
export const listComplaints = (role, params, signal) => http.get(complaintPath(role), { params, signal })
export const getComplaint = (role, id, signal) => http.get(complaintPath(role) + '/' + id, { signal })
export const commentOnComplaint = (role, id, content, signal) => http.post(
  complaintPath(role) + '/' + id + (role === 'admin' ? '/notes' : '/responses'), { content }, { signal },
)
export const decideComplaint = (id, data, signal) => http.patch(complaintPath('admin') + '/' + id, data, { signal })
