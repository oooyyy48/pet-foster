<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, ref, watch } from 'vue'
import { useRead, useWrite } from '@/shared/composables/request'
import { formatTime } from '@/shared/lib/fields'
import { cents } from '@/shared/lib/money'
import { submission } from '@/shared/lib/submission'
import { ApiError } from '@/shared/api/api-error'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { listOrderRefunds, applyRefund } from './api'
import { refundStatuses } from './status'

const props = defineProps({ order: { type: Object, required: true }, refreshing: Boolean })
const emit = defineEmits(['changed'])
const id = computed(() => props.order.id)
const history = useRead(id, listOrderRefunds)
const write = useWrite()
const editing = ref(false)
const reason = ref('')
const amount = ref('')
const attempt = submission()
const canApply = computed(() => ['CONFIRMED', 'CHECKED_IN'].includes(props.order.status))
watch([reason, amount], () => attempt.clear(), { flush: 'sync' })
watch(() => props.order.status, history.reload)

function submit() {
  return write.run(async (signal) => {
    if (!reason.value.trim()) throw new ApiError('REFUND_REASON', '请填写申请原因。')
    const value = cents(amount.value)
    if (amount.value && (value === null || value <= 0n || value > cents(props.order.totalAmount))) {
      throw new ApiError('REFUND_AMOUNT', '请输入大于零且不超过订单金额的退款金额。')
    }
    try {
      await applyRefund(id.value, attempt.for({ reason: reason.value.trim(), requestedAmount: amount.value || undefined }), signal)
    } catch (error) {
      if (error.code === 'STATE_CONFLICT') emit('changed')
      throw error
    }
    editing.value = false
    reason.value = ''
    amount.value = ''
    emit('changed')
  }, '已提交退款申请。')
}
</script>

<template>
  <section class="work-section">
    <div class="page-heading">
      <h2 tabindex="-1">退款记录</h2>
      <button v-if="canApply && !editing" class="button button-quiet" type="button" :disabled="refreshing" @click="editing = true">申请退款</button>
    </div>
    <form v-if="canApply && editing" class="work-form" @submit.prevent="submit">
      <fieldset class="form-reset" :disabled="write.pending.value || refreshing">
        <label class="form-field">申请原因<textarea v-model="reason" rows="3" maxlength="1000" required /></label>
        <label class="form-field compact-field">申请金额（选填，元）<input v-model.trim="amount" inputmode="decimal" maxlength="13" pattern="[0-9]+(\.[0-9]{1,2})?" /></label>
        <p>留空时按订单取消规则计算可退金额。</p>
        <div class="actions work-form">
          <button class="button button-primary" type="submit">提交退款申请</button>
          <button class="button button-quiet" type="button" @click="editing = false">返回</button>
        </div>
      </fieldset>
    </form>
    <WriteState :error="write.error.value" :notice="write.notice.value" />
    <ReadState :pending="history.pending.value" :error="history.error.value" @retry="history.reload">
      <p v-if="!history.data.value?.length">暂无退款记录。</p>
      <ul v-else class="records plain-list">
        <li v-for="refund in history.data.value" :key="refund.id">
          <h3>{{ refundStatuses[refund.status] }} · {{ formatTime(refund.createdAt, order.timeZone) }}</h3>
          <p>{{ refund.refundNo }}</p>
          <p>申请 <MoneyAmount :value="refund.requestedAmount" /><template v-if="refund.approvedAmount != null"> · 已到账 <MoneyAmount :value="refund.approvedAmount" tone="in" /></template></p>
          <p class="preserve-lines">{{ refund.reason }}</p>
          <p v-if="refund.reviewNote" class="preserve-lines">审核意见 · {{ refund.reviewNote }}</p>
        </li>
      </ul>
    </ReadState>
  </section>
</template>
