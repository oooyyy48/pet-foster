<script setup>
import { defineAsyncComponent } from 'vue'
import { useMessages } from '@/features/messages/message.store'

const messages = useMessages()
const MessageCenter = defineAsyncComponent(() => import('@/features/messages/MessageCenter.vue'))
</script>

<template>
  <RouterView />
  <MessageCenter v-if="messages.open" />
</template>
