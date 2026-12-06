<script setup>
import { computed, ref, watch } from 'vue'
import { ApiError } from '@/shared/api/api-error'
import { useWrite } from '@/shared/composables/request'
import { submission } from '@/shared/lib/submission'
import { offsetDateTimes } from '@/shared/lib/zoned-time'
import { dateInZone } from '@/shared/lib/fields'
import WriteState from '@/shared/ui/WriteState.vue'
import { orderAction } from './api'
import { exceptions, orderExceptions } from './exceptions'

const props = defineProps({ order: { type: Object, required: true }, now: { type: Number, required: true }, refreshing: Boolean })
const emit = defineEmits(['changed'])
const found = computed(() => orderExceptions(props.order, props.now))
const actions = computed(() => {
  if (found.value.includes('CHECK_OUT_OVERDUE')) return [{ path: 'check-out', label: '登记实际离店' }]
  if (found.value.includes('CHECK_IN_OVERDUE') && props.order.paidAt) {
    const choices = [{ path: 'refund-requests', label: '发起退款审核' }]
    if (props.order.status === 'CONFIRMED' && dateInZone(props.order.timeZone, new Date(props.now)) < props.order.checkOut) {
      choices.unshift({ path: 'late-check-in', label: '补办迟到入住' })
    }
    return choices
  }
  if (found.value.length && !props.order.paidAt) return [{ path: 'cancel', label: '关闭逾期订单' }]
  return []
})
const editing = ref('')
const action = computed(() => actions.value.find(item => item.path === editing.value))
const reason = ref('')
const checkout = ref('')
const offset = ref('')
const refundId = ref('')
const possible = computed(() => checkout.value ? offsetDateTimes(checkout.value, props.order.timeZone) : [])
const write = useWrite()
const attempt = submission()
watch(reason, () => attempt.clear(), { flush: 'sync' })
watch(checkout, () => { offset.value = '' }, { flush: 'sync' })
function submit() {
  const current = action.value
  if (!current || props.refreshing) return
  return write.run(async (signal) => {
    let body = { reason: reason.value.trim() }
    if (!body.reason) throw new ApiError('REASON_REQUIRED', '请填写处置原因。')
    if (current.path === 'refund-requests') body = attempt.for(body)
    if (current.path === 'check-out' && checkout.value) {
      const value = possible.value.length === 1 ? possible.value[0] : offset.value
      if (!value || Date.parse(value) < Date.parse(props.order.checkedInAt) || Date.parse(value) > Date.now()) {
        throw new ApiError('CHECKOUT_TIME', '请选择入住后且不晚于现在的实际离店时间。')
      }
      body.actualCheckoutAt = value
    }
    try {
      const result = await orderAction('admin', props.order.id, current.path, body, signal)
      if (current.path === 'refund-requests') refundId.value = result.id
      editing.value = ''
    } finally {
      if (!signal.aborted) emit('changed')
    }
  }, '处置结果已保存。')
}
</script>
<template>
  <section v-if="actions.length || write.notice.value || write.error.value" class="work-section">
    <h2>异常处置</h2>
    <p v-if="found.length">{{ found.map((key) => exceptions[key]).join(' · ') }}</p>
    <WriteState :error="write.error.value" :notice="write.notice.value" />
    <RouterLink v-if="refundId" :to="{ name: 'admin-refund', params: { id: refundId } }">查看退款申请</RouterLink>
    <div v-if="!action" class="actions work-form">
      <button v-for="choice in actions" :key="choice.path" type="button" class="button button-quiet" :disabled="refreshing"
        @click="editing = choice.path">{{ choice.label }}</button>
    </div>
    <form v-if="action && editing" class="work-form" @submit.prevent="submit">
      <fieldset class="form-reset" :disabled="write.pending.value || refreshing">
        <label class="form-field">处置原因<textarea v-model="reason" rows="3" maxlength="1000" required /></label>
        <template v-if="action.path === 'check-out'">
          <label class="form-field compact-field">实际离店时间（{{ order.timeZone }}）<input v-model="checkout" type="datetime-local" step="1" /></label>
          <p>留空时记录当前时间。</p>
          <label v-if="possible.length > 1" class="form-field compact-field">时间偏移<select v-model="offset" required>
            <option value="" disabled>请选择</option><option v-for="value in possible" :key="value" :value="value">UTC{{ value.slice(-6) }}</option>
          </select></label>
        </template>
        <div class="actions work-form"><button class="button button-primary" type="submit">确认{{ action.label }}</button><button class="button button-quiet" type="button" @click="editing = ''">返回</button></div>
      </fieldset>
    </form>
  </section>
</template>
