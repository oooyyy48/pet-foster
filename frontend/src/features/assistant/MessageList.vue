<script setup>
import { assistantTime } from './labels'
import AnswerTools from './AnswerTools.vue'
import './assistant.css'
defineProps({ items: { type: Array, required: true }, conversationId: String, canChoose: Boolean, pageEntrance: Boolean })
const emit = defineEmits(['chooseOrder'])
const avatar = import.meta.env.BASE_URL + 'cartoon-avatar.png'
</script>
<template>
  <ol class="assistant-history plain-list" aria-label="对话消息">
    <li v-for="item in items" :key="item.runId + item.role" class="assistant-history-row"
      :class="{ 'assistant-history-user': item.role === 'USER' }" :data-page-enter="pageEntrance ? 'row' : null">
      <img v-if="item.role === 'ASSISTANT'" :src="avatar" alt="" width="36" height="36" loading="lazy" />
      <div>
        <p class="assistant-message-meta"><strong>{{ item.role === 'USER' ? '宠物主人' : 'AI 客服' }}</strong>
          <time :datetime="item.createdAt">{{ assistantTime(item.createdAt) }}</time></p>
        <p class="assistant-history-bubble preserve-lines">{{ item.content }}</p>
        <AnswerTools v-if="conversationId && item.role === 'ASSISTANT'" :conversation-id="conversationId"
          :item="item" :can-choose="canChoose" @choose-order="emit('chooseOrder', $event)" />
      </div>
    </li>
  </ol>
</template>
