import { http } from '@/shared/api/http'

const base = { customer: '/orders', institution: '/institution/orders', admin: '/admin/orders' }
export const quoteOrder = (data, signal) => http.post('/orders/quote', data, { signal })
export const createOrder = (data, signal) => http.post('/orders', data, { signal })
export const listOrders = (role, params, signal) => http.get(base[role], { params, signal })
export const getOrder = (role, id, signal) => http.get(base[role] + '/' + id, { signal })
export const orderAction = (role, id, action, data, signal) => http.post(base[role] + '/' + id + '/' + action, data, { signal })
export const listOrderMessages = (id, params, signal) => http.get(`/order-conversations/${id}/messages`, { params, signal })
export const sendOrderMessage = (id, data, signal) => http.post(`/order-conversations/${id}/messages`, data, { signal })
