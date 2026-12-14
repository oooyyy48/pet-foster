import { http } from '@/shared/api/http'

const favorites = '/favorites'
export const listFavorites = (page, signal, pageSize) => http.get(favorites, { params: { page, pageSize }, signal })
export const addFavorite = (id, signal) => http.put(favorites + '/' + id, undefined, { signal })
export const removeFavorite = (id, signal) => http.delete(favorites + '/' + id, { signal })

// Favorites are a short personal list; load every page once so filters, sorting and the summary stay accurate.
export async function listAllFavorites(signal) {
  const items = []
  let total = 0
  for (let page = 1; page <= 10; page++) {
    const result = await listFavorites(page, signal, 100)
    items.push(...result.items)
    total = result.total
    if (result.items.length < result.pageSize || items.length >= total) break
  }
  return { items, total, truncated: items.length < total }
}

export const customerReviews = (params, signal) => http.get('/orders/reviews', { params, signal })
const reviewPath = (id) => '/orders/' + id + '/reviews'
export const orderReview = (id, signal) => http.get(reviewPath(id), { signal })
export const createReview = (id, data, signal) => http.post(reviewPath(id), data, { signal })
export const publicReviews = (id, page, signal) => http.get('/institutions/' + id + '/reviews', {
  params: { page }, signal, authRequired: false,
})
export const institutionReviews = (params, signal) => http.get('/institution/reviews', { params, signal })
export const reviewSummary = (admin, signal) => http.get((admin ? '/admin' : '/institution') + '/reviews/summary', { signal })
export const replyToReview = (id, content, signal) => http.put('/institution/reviews/' + id + '/reply', { content }, { signal })
export const reportReview = (id, reason, signal) => http.post('/institution/reviews/' + id + '/reports', { reason }, { signal })

const adminReviewBase = '/admin/reviews'
export const adminReviews = (params, signal) => http.get(adminReviewBase, { params, signal })
export const decideAdminReview = (id, data, signal) => http.patch(adminReviewBase + '/' + id, data, { signal })

const complaintPath = (role) => (role === 'customer' ? '' : '/' + role) + '/complaints'
export const orderComplaints = (id, signal) => http.get('/orders/' + id + '/complaints', { signal })
export const openComplaint = (id, data, signal) => http.post('/orders/' + id + '/complaints', data, { signal })
export const listComplaints = (role, params, signal) => http.get(complaintPath(role), { params, signal })
export const getComplaint = (role, id, signal) => http.get(complaintPath(role) + '/' + id, { signal })
export const commentOnComplaint = (role, id, content, signal) => http.post(
  complaintPath(role) + '/' + id + (role === 'admin' ? '/notes' : '/responses'), { content }, { signal },
)
export const decideComplaint = (id, data, signal) => http.patch(complaintPath('admin') + '/' + id, data, { signal })
