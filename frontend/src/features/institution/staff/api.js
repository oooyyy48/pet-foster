import { http } from '@/shared/api/http'

const root = '/institution/staff'

export const listStaff = (page, signal) => http.get(root, { params: { page, pageSize: 20 }, signal })
export const createStaff = (body, signal) => http.post(root, body, { signal })
export const setStaffDisabled = (id, disabled, signal) => http.patch(`${root}/${id}/status`, { disabled }, { signal })
export const resetStaffPassword = (id, signal) => http.post(`${root}/${id}/password-reset`, null, { signal })
