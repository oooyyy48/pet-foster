import { http } from '@/shared/api/http'

const root = '/assistant/conversations'
const admin = '/admin/assistant/'
export const listSessions = (page, signal) => http.get(root, { params: { page }, signal })
export const createSession = (signal) => http.post(root, undefined, { signal })
export const getSession = (id, signal) => http.get(root + '/' + id, { signal })
export const closeSession = (id, signal) => http.post(root + '/' + id + '/close', undefined, { signal })
export const messages = (id, page, signal) => http.get(root + '/' + id + '/messages', { params: { page }, signal })
export const sendChat = (data, signal) => http.post('/assistant/chat', data, { signal, timeout: 45000 })
export const getRun = (id, runId, signal) => http.get(root + '/' + id + '/runs/' + runId, { signal })
export const saveFeedback = (id, runId, data, signal) => http.put(root + '/' + id + '/runs/' + runId + '/feedback', data, { signal })

export const adminRead = (path, params, signal) => http.get(admin + path, { params, signal })
export const saveKnowledge = (id, data, signal) => id
  ? http.put(admin + 'knowledge/' + id, data, { signal })
  : http.post(admin + 'knowledge', data, { signal })
export const setKnowledgeEnabled = (id, data, signal) => http.patch(admin + 'knowledge/' + id + '/enabled', data, { signal })
export const readPrivateMessages = (id, page, reason, signal) => http.post(admin + 'conversations/' + id + '/messages', { reason }, { params: { page }, signal })
