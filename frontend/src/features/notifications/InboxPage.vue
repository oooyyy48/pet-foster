<script setup>
import { onMounted } from 'vue'
import { useMessages } from '@/features/messages/message.store'

const messages = useMessages()
onMounted(() => messages.show({ notifications: true }))
</script>

<template>
  <button class="button button-primary" type="button" @click="messages.show({ notifications: true })">打开消息中心</button>
</template>
