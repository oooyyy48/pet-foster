import { http } from '@/shared/api/http'

export const listAccounts = (params, signal) => http.get('/admin/accounts', { params, signal })
export const createAdmin = (data, signal) => http.post('/admin/accounts/administrators', data, { signal })
export const updateAccount = (id, data, signal) => http.patch('/admin/accounts/' + id + '/status', data, { signal })
export const setOperationPermission = (id, permission, data, signal) =>
  http.patch(`/admin/accounts/${id}/operation-permissions/${permission}`, data, { signal })
export const listSettings = (signal) => http.get('/admin/settings', { signal })
export const updateSetting = (key, data, signal) => http.put('/admin/settings/' + key, data, { signal })
