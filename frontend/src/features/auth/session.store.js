import { ref } from 'vue'
import { defineStore } from 'pinia'
import { useUnreadStore } from '@/features/notifications/unread.store'
import { useAssistantPending } from '@/features/assistant/pending'
import { clearPrivateObjectUrls } from '@/shared/media/download'
import { login as requestLogin, me } from './api'

const storageKey = 'paw-neighbors.session'

function readSession() {
  try {
    const saved = JSON.parse(sessionStorage.getItem(storageKey))
    if (typeof saved?.token === 'string' && saved.token && Number.isFinite(saved.expiresAt)) {
      return saved
    }
  } catch {
    // Session works in memory when storage is unavailable.
  }
  return null
}

function saveSession(value) {
  try {
    if (value) sessionStorage.setItem(storageKey, JSON.stringify(value))
    else sessionStorage.removeItem(storageKey)
  } catch {
    // Session works in memory when storage is unavailable.
  }
}

export const useSessionStore = defineStore('session', () => {
  const unread = useUnreadStore()
  const assistant = useAssistantPending()
  const saved = readSession()
  const account = ref(null)
  const expired = ref(false)
  let token = saved?.token ?? null
  let expiresAt = saved?.expiresAt ?? 0
  let version = 0
  let controller = new AbortController()
  let restoration
  let staffCheck
  let timer

  function current() {
    return { token, version, signal: controller.signal }
  }

  function clear({ invalid = false } = {}) {
    clearTimeout(timer)
    controller.abort()
    controller = new AbortController()
    version += 1
    token = null
    expiresAt = 0
    account.value = null
    expired.value = invalid
    restoration = undefined
    staffCheck = undefined
    unread.stop()
    unread.$reset()
    assistant.$reset()
    clearPrivateObjectUrls()
    saveSession(null)
  }

  function invalidate(requestVersion) {
    if (!token || requestVersion !== version) return false
    clear({ invalid: true })
    return true
  }

  function expireLater() {
    const scheduledVersion = version
    timer = setTimeout(() => invalidate(scheduledVersion), Math.max(0, expiresAt - Date.now()))
  }

  async function signIn(credentials, signal) {
    const result = await requestLogin(credentials, signal)
    if (signal?.aborted) return
    clear()
    token = result.accessToken
    expiresAt = Date.now() + result.expiresIn * 1000
    account.value = result.account
    saveSession({ token, expiresAt })
    expireLater()
  }

  async function restore() {
    if (!token) return
    if (expiresAt <= Date.now()) {
      invalidate(version)
      return
    }
    if (account.value || restoration) return restoration

    const requestVersion = version
    expireLater()
    restoration = me().then((identity) => {
      if (version === requestVersion) account.value = identity
    }).catch((error) => {
      if (version === requestVersion) throw error
    }).finally(() => {
      if (version === requestVersion) restoration = undefined
    })
    return restoration
  }

  async function revalidateStaff() {
    if (!token || account.value?.institutionRole !== 'STAFF' || staffCheck) return staffCheck
    const requestVersion = version
    const check = me().catch(() => {
      // The HTTP interceptor handles 401; transient connection errors do not log out the user.
    }).finally(() => {
      if (version === requestVersion) staffCheck = undefined
    })
    staffCheck = check
    return check
  }

  return { account, expired, current, clear, invalidate, signIn, restore, revalidateStaff }
})
