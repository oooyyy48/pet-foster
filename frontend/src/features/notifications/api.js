import { http } from '@/shared/api/http'

export const listNotifications = (params, signal) => http.get('/notifications', { params, signal })
export const unreadCount = (signal) => http.get('/notifications/unread-count', { signal })
export const markRead = (id, signal) => http.patch('/notifications/' + id + '/read', undefined, { signal })
