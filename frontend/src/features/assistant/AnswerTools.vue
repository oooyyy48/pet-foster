<script setup>
import { computed, ref, watch } from 'vue'
import { useWrite } from '@/shared/composables/request'
import WriteState from '@/shared/ui/WriteState.vue'
import { saveFeedback } from './api'
import { feedbackReasons, ratings } from './labels'

const props = defineProps({
  conversationId: { type: String, required: true },
  item: { type: Object, required: true },
  canChoose: Boolean,
})
const emit = defineEmits(['chooseOrder'])
const feedback = ref(null)
const editing = ref(false)
const reason = ref('')
const write = useWrite()
watch(() => props.item.feedback, (value) => { if (value) feedback.value = value }, { immediate: true })

const link = computed(() => {
  const { type, orderId } = props.item.action || {}
  if (type === 'OPEN_ORDER_LIST') return { label: '查看我的预约', to: { name: 'customer-orders' } }
  if (!orderId) return null
  const target = {
    OPEN_ORDER: ['查看订单详情', ''],
    OPEN_REFUND_SECTION: ['查看退款办理', '#order-refunds'],
    OPEN_COMPLAINT_SECTION: ['查看投诉办理', '#order-complaints'],
  }[type]
  return target ? { label: target[0], to: { name: 'customer-order', params: { id: orderId }, hash: target[1] } } : null
})

function submit(rating) {
  return write.run(async (signal) => {
    const saved = await saveFeedback(props.conversationId, props.item.runId, {
      rating, reason: rating === 'NOT_HELPFUL' && reason.value ? reason.value : undefined,
    }, signal)
    if (!signal.aborted) {
      feedback.value = saved
      editing.value = false
    }
  }, '反馈已保存')
}

function openFeedback() {
  editing.value = !editing.value
  reason.value = feedback.value?.reason || ''
}
</script>

<template>
  <div class="assistant-answer-tools">
    <button v-if="canChoose && item.action?.type === 'CHOOSE_ORDER'" type="button" class="button button-quiet"
      @click="emit('chooseOrder', item.runId)">选择要查询的订单</button>
    <RouterLink v-if="link" class="button button-quiet" :to="link.to">{{ link.label }}</RouterLink>
    <div class="actions assistant-feedback" role="group" aria-label="评价此答复">
      <button type="button" class="button button-quiet" :aria-pressed="feedback?.rating === 'HELPFUL'"
        :disabled="write.pending.value" @click="submit('HELPFUL')">{{ ratings.HELPFUL }}</button>
      <button type="button" class="button button-quiet" :aria-pressed="feedback?.rating === 'NOT_HELPFUL'"
        :aria-expanded="editing" :disabled="write.pending.value" @click="openFeedback">{{ ratings.NOT_HELPFUL }}</button>
      <span v-if="feedback?.reason" class="assistant-secondary">{{ feedbackReasons[feedback.reason] }}</span>
    </div>
    <form v-if="editing" class="actions" @submit.prevent="submit('NOT_HELPFUL')">
      <label class="form-field">
        反馈原因（选填）
        <select v-model="reason" :disabled="write.pending.value">
          <option value="">不填写</option>
          <option v-for="(label, value) in feedbackReasons" :key="value" :value="value">{{ label }}</option>
        </select>
      </label>
      <button type="submit" class="button button-quiet" :disabled="write.pending.value">保存反馈</button>
    </form>
    <WriteState :error="write.error.value" :notice="write.notice.value" />
  </div>
</template>
