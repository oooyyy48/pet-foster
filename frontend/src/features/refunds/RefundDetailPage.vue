<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { cents } from '@/shared/lib/money'
import { offsetDateTimes } from '@/shared/lib/zoned-time'
import { ApiError } from '@/shared/api/api-error'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { getOrder } from '@/features/orders/api'
import { orderStatuses } from '@/features/orders/status'
import OrderSnapshot from '@/features/orders/OrderSnapshot.vue'
import { decideRefund, getRefund } from './api'
import { refundStatuses } from './status'

const route = useRoute()
const id = computed(() => route.params.id)
const detail = useRead(id, async (id, signal) => {
  const refund = await getRefund(id, signal)
  const order = await getOrder('admin', refund.orderId, signal)
  return { refund, ...order }
}, { keepDataOnReload: true })
const refund = computed(() => detail.data.value?.refund)
const order = computed(() => detail.data.value?.order)
const requiresCheckout = computed(() => !!order.value?.checkedInAt || refund.value?.orderStatusBefore === 'CHECKED_IN')
const decision = ref('')
const note = ref('')
const amount = ref('')
const checkout = ref('')
const offset = ref('')
const write = useWrite()
const dateOptions = computed(() => checkout.value && order.value ? offsetDateTimes(checkout.value, order.value.timeZone) : [])
watch(checkout, () => { offset.value = '' }, { flush: 'sync' })
watch(id, () => {
  decision.value = ''
  note.value = ''
  checkout.value = ''
  amount.value = ''
  write.notice.value = ''
  write.error.value = null
})
watch(refund, (current) => {
  if (current && amount.value === '') amount.value = current.requestedAmount
})

function submit() {
  const target = id.value
  return write.run(async (signal) => {
    if (!note.value.trim()) throw new ApiError('REVIEW_NOTE', '请填写审核意见。')
    const body = { decision: decision.value, note: note.value.trim() }
    if (decision.value === 'APPROVED') {
      const approved = cents(amount.value)
      const limit = [refund.value.requestedAmount, refund.value.calculation.maximumAmount, refund.value.calculation.paidAmount].map(cents)
      if (approved === null || approved <= 0n || limit.some((value) => value === null || approved > value)) {
        throw new ApiError('REFUND_AMOUNT', '批准金额须大于零，且不超过申请金额、可退上限和实付金额。')
      }
      body.approvedAmount = amount.value
      if (requiresCheckout.value) {
        const time = dateOptions.value.length === 1 ? dateOptions.value[0] : offset.value
        if (!time || Date.parse(time) < Date.parse(order.value.checkedInAt) || Date.parse(time) > Date.now()) {
          throw new ApiError('CHECKOUT_TIME', '请确认有效的离店时间，须在实际入住之后且不晚于现在。')
        }
        body.actualCheckoutAt = time
      }
    }
    try {
      await decideRefund(target, body, signal)
    } finally {
      if (id.value === target && !signal.aborted) detail.reload()
    }
  }, '审核结果已保存。')
}
</script>

<template>
  <RouterLink :to="{ name: 'admin-refunds', query: route.query }">返回退款审核</RouterLink>
  <h1 data-page-enter="shell">退款详情</h1>
  <WriteState :error="write.error.value" :notice="write.notice.value" />
  <ReadState page-entrance :pending="detail.pending.value && !refund" :error="detail.error.value" private-resource @retry="detail.reload">
    <template v-if="refund">
      <OrderSnapshot :order="order" :pet="detail.data.value.pet" />
      <section class="work-section" data-page-enter="body">
        <div class="page-heading"><h2>退款申请</h2><span class="order-status">{{ refundStatuses[refund.status] }}</span></div>
        <dl class="data-list">
          <dt>退款编号</dt><dd class="record-number">{{ refund.refundNo }}</dd>
          <dt>申请前状态</dt><dd>{{ orderStatuses[refund.orderStatusBefore] }}</dd>
          <dt>申请原因</dt><dd class="preserve-lines">{{ refund.reason }}</dd>
          <dt>实付金额</dt><dd><MoneyAmount :value="refund.calculation.paidAmount" tone="out" /></dd>
          <dt>可退上限</dt><dd><MoneyAmount :value="refund.calculation.maximumAmount" /></dd>
          <dt>申请金额</dt><dd><MoneyAmount :value="refund.requestedAmount" /></dd>
          <template v-if="refund.approvedAmount != null"><dt>批准金额</dt><dd><MoneyAmount :value="refund.approvedAmount" tone="out" /></dd></template>
          <template v-if="refund.reviewNote"><dt>审核意见</dt><dd class="preserve-lines">{{ refund.reviewNote }}</dd></template>
        </dl>
      </section>
      <form v-if="refund.status === 'PENDING'" class="work-section work-form" data-page-enter="body" @submit.prevent="submit">
        <fieldset class="form-reset" :disabled="write.pending.value || detail.pending.value">
          <div class="field-grid">
            <label class="form-field">审核决定<select v-model="decision" required><option disabled value="">请选择</option><option value="APPROVED">批准</option><option value="REJECTED">驳回</option></select></label>
            <label v-if="decision === 'APPROVED'" class="form-field">批准金额（元）<input v-model.trim="amount" inputmode="decimal" maxlength="13" pattern="[0-9]+(\.[0-9]{1,2})?" required /></label>
            <template v-if="decision === 'APPROVED' && requiresCheckout">
              <label class="form-field">实际离店时间（{{ order.timeZone }}）<input v-model="checkout" type="datetime-local" step="1" required /></label>
              <label v-if="dateOptions.length > 1" class="form-field">离店时间偏移<select v-model="offset" required><option disabled value="">请选择</option><option v-for="time in dateOptions" :key="time" :value="time">UTC{{ time.slice(-6) }}</option></select></label>
            </template>
            <label class="form-field field-wide">审核意见<textarea v-model="note" rows="4" maxlength="1000" required /></label>
          </div>
          <button class="button button-primary" type="submit">保存退款决定</button>
        </fieldset>
      </form>
    </template>
  </ReadState>
</template>
