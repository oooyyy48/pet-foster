<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { dateInZone, formatTime } from '@/shared/lib/fields'
import { ApiError } from '@/shared/api/api-error'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import RefundSection from '@/features/refunds/RefundSection.vue'
import HealthRecords from '@/features/health/HealthRecords.vue'
import OrderReview from '@/features/community/OrderReview.vue'
import OrderComplaints from '@/features/community/OrderComplaints.vue'
import { useUnreadStore } from '@/features/notifications/unread.store'
import { getBalance } from '@/features/wallet/api'
import { cents } from '@/shared/lib/money'
import { getOrder, orderAction } from './api'
import { orderStatuses, timelineReasons } from './status'
import OrderSnapshot from './OrderSnapshot.vue'
import OrderConversation from './OrderConversation.vue'
import AdminOrderActions from './AdminOrderActions.vue'
import PetCard from '@/features/customer-profile/PetCard.vue'
import PetDetailDialog from '@/features/customer-profile/PetDetailDialog.vue'
import { createSession } from '@/features/assistant/api'
import { fulfillmentLocation, fulfillmentQuery, fulfillmentQueues } from '@/features/reporting/fulfillment'

const route = useRoute()
const router = useRouter()
const role = computed(() => route.meta.orderRole)
const id = computed(() => route.params.id)
const resource = computed(() => [role.value, id.value])
const detail = useRead(resource, ([role, id], signal) => getOrder(role, id, signal), { keepDataOnReload: true })
const order = computed(() => detail.data.value?.order)
const petOpen = ref(false)
const pet = computed(() => detail.data.value?.pet)
const wallet = useRead(() => [role.value, order.value?.status], ([role, status], signal) =>
  role === 'customer' && (status === 'AWAITING_PAYMENT' || status === 'CONFIRMED') ? getBalance(signal) : null)
const action = useWrite()
const consultation = useWrite()
const unread = useUnreadStore()
const editing = ref('')
const reason = ref('')
const now = ref(Date.now())
const quoted = ref(window.history.state?.quotedAmount)
const deadline = computed(() => order.value?.status === 'AWAITING_PAYMENT' ? order.value.payDeadlineAt : null)
const remaining = computed(() => deadline.value ? Math.max(0, Math.ceil((Date.parse(deadline.value) - now.value) / 1000)) : 0)
const timerLabel = computed(() => {
  const seconds = remaining.value
  return Math.floor(seconds / 60) + ':' + String(seconds % 60).padStart(2, '0')
})
const labels = { accept: '接单', reject: '拒单', cancel: '取消预约', 'payments/wallet': '使用模拟钱包支付', 'check-in': '登记入住', 'check-out': '登记离店' }
const canShowHealth = computed(() => role.value !== 'admin' && !!order.value?.checkedInAt)
const checkInDay = computed(() => order.value?.timeZone && dateInZone(order.value.timeZone, new Date(now.value)) === order.value.checkIn)
const allowed = computed(() => {
  if (role.value === 'institution') {
    if (order.value?.status === 'PENDING_CONFIRMATION') return ['accept', 'reject']
    if (order.value?.status === 'CONFIRMED' && checkInDay.value) return ['check-in']
    if (order.value?.status === 'CHECKED_IN') return ['check-out']
  }
  if (role.value !== 'customer') return []
  if (order.value?.status === 'PENDING_CONFIRMATION') return ['cancel']
  if (deadline.value && remaining.value > 0) return ['payments/wallet', 'cancel']
  return []
})
const fulfillmentReturn = computed(() => {
  if (role.value !== 'institution' || !fulfillmentQueues.some(item => item.key === route.query.fulfillment)) return null
  const { queue, page } = fulfillmentQuery({ queue: route.query.fulfillment, page: route.query.taskPage })
  return fulfillmentLocation(queue, page)
})
const hasOrderActions = computed(() => role.value === 'institution' && (allowed.value.length > 0 || !!deadline.value))
watch(() => [order.value?.id, route.hash, id.value, detail.pending.value], async ([loadedId, hash, currentId, pending]) => {
  if (loadedId !== currentId || pending || !['#health-records', '#order-actions'].includes(hash)) return
  if (hash === '#order-actions' && role.value !== 'institution') return
  if (hash === '#health-records' && !canShowHealth.value) return
  await nextTick()
  if (route.params.id !== currentId || route.hash !== hash) return
  const section = document.getElementById(hash.slice(1))
  section?.scrollIntoView()
  section?.querySelector('h2')?.focus({ preventScroll: true })
}, { immediate: true })
watch(() => [order.value?.id, route.hash, id.value], async ([loadedOrderId, hash, currentId]) => {
  if (role.value !== 'customer' || loadedOrderId !== currentId
      || !['#order-refunds', '#order-complaints'].includes(hash)) return
  await nextTick()
  if (route.params.id !== currentId || route.hash !== hash) return
  const section = document.getElementById(hash.slice(1))
  if (!section) {
    await router.replace({ hash: '' })
    return
  }
  section.scrollIntoView()
  section.querySelector('h2')?.focus({ preventScroll: true })
})

function consultOrder() {
  const selected = order.value?.id
  if (role.value !== 'customer' || !selected || selected !== id.value) return
  return consultation.run(async (signal) => {
    const session = await createSession(signal)
    if (!signal.aborted && selected === id.value) {
      await router.push({ name: 'customer-assistant-chat', params: { id: session.id }, query: { orderId: selected } })
    }
  })
}
let clock
let lastCheck = 0

function refreshAtDeadline() {
  now.value = Date.now()
  if (deadline.value && remaining.value === 0 && now.value - lastCheck >= 5000 && !action.pending.value) {
    lastCheck = now.value
    detail.reload()
  }
}

onMounted(() => {
  clock = window.setInterval(refreshAtDeadline, 1000)
  window.addEventListener('focus', refreshAtDeadline)
})
onUnmounted(() => {
  clearInterval(clock)
  window.removeEventListener('focus', refreshAtDeadline)
})
watch(id, () => {
  petOpen.value = false
  quoted.value = window.history.state?.quotedAmount
  editing.value = ''
  reason.value = ''
  lastCheck = 0
  action.error.value = null
  action.notice.value = ''
})
function open(kind) {
  editing.value = kind
  reason.value = ''
}

function submit() {
  const kind = editing.value
  if (!allowed.value.includes(kind) || detail.pending.value) return
  const currentId = id.value
  return action.run(async (signal) => {
    if (kind === 'reject' && !reason.value.trim()) throw new ApiError('REASON_REQUIRED', '请填写拒单原因。')
    try {
      await orderAction(role.value, currentId, kind, ['cancel', 'reject'].includes(kind) ? { reason: reason.value.trim() } : undefined, signal)
      unread.refresh()
      if (id.value === currentId) editing.value = ''
    } finally {
      if (id.value === currentId && !signal.aborted) {
        detail.reload()
        if (kind === 'payments/wallet') wallet.reload()
      }
    }
  }, kind === 'payments/wallet' ? '模拟支付已完成。' : '订单状态已更新。')
}
</script>

<template>
  <RouterLink v-if="fulfillmentReturn" :to="fulfillmentReturn">返回今日履约</RouterLink>
  <RouterLink v-else :to="{ name: role + '-orders', query: route.query }">{{ role === 'admin' ? '返回平台订单' : '返回预约列表' }}</RouterLink>
  <div class="page-heading">
    <h1>预约详情</h1>
    <div class="actions">
      <button v-if="role === 'customer' && order" class="button button-quiet" type="button"
        :disabled="detail.pending.value || consultation.pending.value" @click="consultOrder">咨询这笔订单</button>
      <button class="button button-quiet" type="button" :disabled="detail.pending.value || action.pending.value" @click="detail.reload">刷新订单</button>
    </div>
  </div>
  <WriteState :error="consultation.error.value" />
  <WriteState :error="action.error.value" :notice="action.notice.value" />
  <ReadState :pending="detail.pending.value && !order" :error="detail.error.value" private-resource @retry="detail.reload">
    <template v-if="order">
      <p v-if="quoted && quoted !== order.totalAmount" role="status" class="notice">提交时价格有变化。原报价 <MoneyAmount :value="quoted" />，当前订单金额 <MoneyAmount :value="order.totalAmount" />。</p>
      <p v-if="order.status === 'PENDING_CONFIRMATION' && order.confirmationDeadlineAt" class="notice">
        机构确认截止 {{ formatTime(order.confirmationDeadlineAt, order.timeZone) }}，到期未接单将自动取消。
      </p>
      <p v-if="role === 'institution'">{{ order.petName }} · {{ order.customerName || '客户 #' + order.customerAccountId }}</p>
      <nav v-if="canShowHealth && role === 'customer'" class="actions" aria-label="预约详情快捷入口">
        <a class="button button-primary" href="#health-records">查看照护日报</a>
      </nav>
      <OrderSnapshot :order="order" />
      <nav class="actions work-form" v-if="role === 'customer' && (order.previousOrderId || ['CONFIRMED','CHECKED_IN'].includes(order.status))" aria-label="关联预约">
        <RouterLink v-if="order.previousOrderId" :to="{ name: 'customer-order', params: { id: order.previousOrderId } }">查看原预约</RouterLink>
        <RouterLink v-if="['CONFIRMED','CHECKED_IN'].includes(order.status)" class="button button-quiet"
          :to="{ name: 'customer-booking', params: { serviceId: order.serviceId },
            query: { previousOrderId: order.id, checkIn: order.checkOut, petId: order.petId } }">申请续住</RouterLink>
      </nav>
      <dl v-if="role === 'admin'" class="data-list">
        <dt>机构 ID</dt><dd>{{ order.institutionId }}</dd>
        <dt>客户 ID</dt><dd>{{ order.customerAccountId }}</dd>
        <template v-if="order.payDeadlineAt"><dt>付款截止</dt><dd>{{ formatTime(order.payDeadlineAt, order.timeZone) }}</dd></template>
        <template v-if="detail.data.value.cancellationRule"><dt>退款规则</dt><dd>版本 {{ detail.data.value.cancellationRule.version }} · 入住前比例 {{ detail.data.value.cancellationRule.beforeCheckInRatio }} · 入住后比例 {{ detail.data.value.cancellationRule.afterCheckInRatio }}</dd></template>
      </dl>
      <AdminOrderActions v-if="role === 'admin'" :key="order.id" :order="order" :now="now"
        :refreshing="detail.pending.value" @changed="detail.reload" />
      <p v-if="role === 'institution' && order.status === 'CONFIRMED' && !allowed.includes('check-in')">请在 {{ order.timeZone }} 当地的计划入住日（{{ order.checkIn }}）登记入住。</p>
      <p v-if="role === 'customer' && order.status === 'CONFIRMED' && wallet.data.value">模拟钱包余额 <MoneyAmount :value="wallet.data.value.balance" /></p>
      <section v-if="deadline || allowed.length || (fulfillmentReturn && route.hash === '#order-actions')"
        :id="role === 'institution' ? 'order-actions' : undefined" class="work-section">
        <h2 :tabindex="role === 'institution' ? -1 : undefined">{{ deadline ? (role === 'customer' ? '模拟支付' : '付款进度') : '预约操作' }}</h2>
        <p v-if="fulfillmentReturn && !hasOrderActions">此预约目前没有可办理的操作。请返回今日履约查看最新待办。</p>
        <template v-if="deadline">
          <p>支付截止 {{ formatTime(deadline, order.timeZone) }}（{{ order.timeZone }}）</p>
          <p v-if="remaining" class="order-countdown">剩余 {{ timerLabel }}</p>
          <p v-else role="status">已到支付截止时间，正在核对订单状态。</p>
          <template v-if="role === 'customer'">
            <p v-if="wallet.data.value">模拟钱包余额 <MoneyAmount :value="wallet.data.value.balance" /></p>
            <p v-if="wallet.error.value">暂时无法读取余额。{{ wallet.error.value.message }}</p>
            <div class="actions work-form">
              <RouterLink class="button button-quiet" :to="{ name: 'customer-wallet', query: { orderId: order.id } }">查看模拟钱包</RouterLink>
              <RouterLink v-if="wallet.data.value?.demoTopupEnabled" class="button button-quiet"
                :to="{ name: 'customer-wallet', query: { orderId: order.id, topup: '1' } }">模拟充值</RouterLink>
            </div>
            <p v-if="wallet.data.value?.demoTopupEnabled && cents(wallet.data.value.balance) < cents(order.totalAmount)" class="field-error">余额不足，请先充值。</p>
          </template>
        </template>
        <div class="actions work-form">
          <button v-for="kind in allowed" :key="kind" type="button" class="button"
            :class="kind === 'cancel' || kind === 'reject' ? 'button-quiet' : 'button-primary'"
            :disabled="action.pending.value || detail.pending.value" @click="open(kind)">{{ labels[kind] }}</button>
        </div>
        <form v-if="allowed.includes(editing)" class="work-form" @submit.prevent="submit">
          <fieldset class="form-reset" :disabled="action.pending.value || detail.pending.value">
            <label v-if="editing === 'reject' || editing === 'cancel'" class="form-field">
              {{ editing === 'reject' ? '拒单原因' : '取消原因（选填）' }}
              <textarea v-model="reason" rows="3" maxlength="1000" :required="editing === 'reject'" />
            </label>
            <p v-if="editing === 'payments/wallet'">本次将从模拟钱包扣除 <MoneyAmount :value="order.totalAmount" tone="out" />。</p>
            <p v-if="editing === 'check-out'">确认宠物已经离店。提交后会结单并释放未使用的后续日期。</p>
            <div class="actions work-form">
              <button type="submit" class="button button-primary">{{ editing === 'payments/wallet' ? '确认支付' : editing === 'cancel' ? '确认取消预约' : '确认' + labels[editing] }}</button>
              <button type="button" class="button button-quiet" @click="editing = ''">返回</button>
            </div>
          </fieldset>
        </form>
      </section>
      <HealthRecords v-if="canShowHealth" :key="order.id" :order="order" :institution="role === 'institution'" :refreshing="detail.pending.value" />
      <OrderConversation v-if="role !== 'admin'" :key="'messages-' + order.id + (route.hash === '#order-conversation')"
        :id="order.id" :time-zone="order.timeZone" :highlighted="route.hash === '#order-conversation'" />
      <section v-if="pet" class="work-section order-pet-section" aria-labelledby="order-pet-heading">
        <h2 id="order-pet-heading">寄养宠物</h2>
        <dl v-if="detail.data.value.careSnapshot" class="data-list">
          <dt>预约时的疫苗说明</dt><dd class="preserve-lines">{{ detail.data.value.careSnapshot.vaccinationNotes || '未填写' }}</dd>
          <dt>预约时的照护要求</dt><dd class="preserve-lines">{{ detail.data.value.careSnapshot.specialCareNotes || '未填写' }}</dd>
        </dl>
        <div class="order-pet-card"><PetCard :pet="pet" @open="petOpen = true" /></div>
        <PetDetailDialog v-if="petOpen" :pet="pet" @close="petOpen = false" />
      </section>
      <RefundSection v-if="role === 'customer' && order.paidAt" id="order-refunds" :key="order.id" :order="order"
        :refreshing="detail.pending.value" @changed="detail.reload" />
      <OrderReview v-if="role === 'customer' && order.status === 'COMPLETED'" :key="order.id" :order="order" />
      <OrderComplaints v-if="role === 'customer'" id="order-complaints" :key="order.id" :order="order" />
      <section class="work-section">
        <h2>订单时间线</h2>
        <ol class="order-timeline plain-list">
          <li v-for="(event, index) in detail.data.value.timeline" :key="index">
            <strong>{{ timelineReasons[event.reasonCode] || orderStatuses[event.toStatus] || event.toStatus }}</strong>
            <time :datetime="event.createdAt">{{ formatTime(event.createdAt, order.timeZone) }}</time>
            <p v-if="event.reason" class="preserve-lines">{{ event.reason }}</p>
          </li>
        </ol>
      </section>
    </template>
  </ReadState>
</template>

<style scoped>
.order-pet-card { max-width: 21rem; margin-top: .75rem; }
</style>
