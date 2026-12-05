import { http } from '@/shared/api/http'

export const getCustomerProfile = (signal) => http.get('/me/profile', { signal })
export const updateCustomerProfile = (data, signal) => http.put('/me/profile', data, { signal })
export const updateCustomerAvatar = (avatarFileId, signal) => http.put('/me/profile/avatar', { avatarFileId }, { signal })
export const listPets = (params, signal) => http.get('/pets', { params, signal })
export const savePet = (id, data, signal) => id ? http.put('/pets/' + id, data, { signal }) : http.post('/pets', data, { signal })
export const archivePet = (id, signal) => http.delete('/pets/' + id, { signal })
