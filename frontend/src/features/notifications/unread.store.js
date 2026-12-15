import { defineStore } from 'pinia'
import { unreadCount } from './api'

let latestRequest

export const useUnreadStore = defineStore('unread', {
  state: () => ({ count: 0, notifications: 0, chat: 0 }),
  actions: {
    async refresh() {
      if (document.hidden) return
      latestRequest?.abort()
      const controller = new AbortController()
      latestRequest = controller
      try {
        const data = await unreadCount(controller.signal)
        if (!controller.signal.aborted) this.$patch({ count: data.count, notifications: data.notifications ?? data.count, chat: data.chat ?? 0 })
      } catch {
        // Keep the last known count if a refresh fails.
      } finally {
        if (latestRequest === controller) latestRequest = undefined
      }
    },
    stop() {
      latestRequest?.abort()
      latestRequest = undefined
    },
  },
})
