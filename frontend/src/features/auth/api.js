import { http } from '@/shared/api/http'

export const login = (data, signal) => http.post('/auth/login', data, { authRequired: false, signal })
export const register = (data, signal) => http.post('/auth/register', data, { authRequired: false, signal })
export const completeRecovery = (data, signal) => http.post('/auth/recovery/complete', data, { authRequired: false, signal })
export const getRecoveryCodeStatus = signal => http.get('/me/recovery-code', { signal })
export const issueRecoveryCode = (data, signal) => http.post('/me/recovery-code', data, { signal })
export const me = () => http.get('/me')
export const changeStaffPassword = (data, signal) => http.post('/me/password', data, { signal })
