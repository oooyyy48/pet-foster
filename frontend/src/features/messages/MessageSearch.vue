<script setup>
import { ref, watch } from 'vue'
import { http } from '@/shared/api/http'
import { useMessages } from './message.store'
const props = defineProps({ query: { type: String, required: true } })
defineEmits(['choose'])
const store = useMessages()
const results = ref(null)
watch(() => [props.query, store.change], ([q], _, cleanup) => {
  const controller = new AbortController()
  results.value = null
  const timer = setTimeout(async () => {
    try {
      results.value = await http.get('/chat/search', { params: { q }, signal: controller.signal })
    } catch (e) { if (!controller.signal.aborted) store.report(e) }
  }, 220)
  cleanup(() => { clearTimeout(timer); controller.abort() })
}, { immediate: true })
</script>
<template>
  <p v-if="!results?.length" class="mc-empty">{{ results ? '没有找到相关消息' : '正在搜索…' }}</p>
  <button v-for="hit in results" :key="hit.channelId + '-' + hit.messageId" type="button" class="mc-row" @click="$emit('choose', hit)">
    <span class="mc-row-copy"><strong>{{ hit.name }}</strong><span>{{ hit.content }}</span></span>
  </button>
</template>
