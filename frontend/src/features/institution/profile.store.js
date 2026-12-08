import { shallowRef } from 'vue'
import { defineStore } from 'pinia'
import { useSessionStore } from '@/features/auth/session.store'
import { getProfile } from './api'

export const useInstitutionProfile = defineStore('institution-profile', () => {
  const session = useSessionStore()
  const profile = shallowRef(undefined)
  let version
  let request

  function reset() {
    profile.value = undefined
    version = undefined
    request = undefined
  }

  async function load({ force = false } = {}) {
    const activeVersion = session.current().version
    if (version !== activeVersion) {
      reset()
      version = activeVersion
    }
    if (!force && profile.value !== undefined) return profile.value
    if (!request) {
      request = getProfile().catch((error) => {
        if (error.status === 404 && error.code === 'NOT_FOUND') return null
        throw error
      }).then((result) => {
        if (version === activeVersion && session.current().version === activeVersion) {
          profile.value = result
        }
        return result
      }).finally(() => {
        if (version === activeVersion) request = undefined
      })
    }
    return request
  }

  return { profile, load, reset }
})
