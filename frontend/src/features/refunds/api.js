import { http } from '@/shared/api/http'

export const listOrderRefunds = (id, signal) => http.get('/orders/' + id + '/refund-requests', { signal })
export const applyRefund = (id, data, signal) => http.post('/orders/' + id + '/refund-requests', data, { signal })
export const listRefunds = (params, signal) => http.get('/admin/refunds', { params, signal })
export const getRefund = (id, signal) => http.get('/admin/refunds/' + id, { signal })
export const decideRefund = (id, data, signal) => http.patch('/admin/refunds/' + id, data, { signal })
