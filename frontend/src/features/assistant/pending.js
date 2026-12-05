import { defineStore } from 'pinia'

export const useAssistantPending = defineStore('assistant-pending', {
  state: () => ({ turns: {} }),
})
