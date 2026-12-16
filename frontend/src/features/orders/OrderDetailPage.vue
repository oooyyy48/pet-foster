<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useSessionStore } from '@/features/auth/session.store'
import { isInstitutionStaff } from '@/app/router/institution-access'
import {
  ArrowLeft, ArrowRight, CalendarDays, Check, CheckCircle2, ChevronDown,
  CircleAlert, Clock, History, HeartHandshake, MapPin, MessageSquareHeart, PawPrint,
  RefreshCw, ShieldAlert, Sparkles, Wallet,
} from 'lucide-vue-next'
import { useRead, useWrite } from '@/shared/composables/request'
import { dateInZone, formatTime } from '@/shared/lib/fields'
import { ApiError } from '@/shared/api/api-error'
import RefundSection from '@/features/refunds/RefundSection.vue'
import HealthRecords from '@/features/health/HealthRecords.vue'
import OrderReview from '@/features/community/OrderReview.vue'
import OrderComplaints from '@/features/community/OrderComplaints.vue'
import { useUnreadStore } from '@/features/notifications/unread.store'
import { getBalance } from '@/features/wallet/api'
import { cents } from '@/shared/lib/money'
import { getOrder, orderAction } from './api'
import { operationalPaymentStatus, orderStatuses, timelineReasons } from './status'
import { customerOrderTone, petInitial } from './customer-order-presentation'
import { exceptions, orderExceptions } from './exceptions'
import OrderActionDialog from './OrderActionDialog.vue'
import OrderSnapshot from './OrderSnapshot.vue'
import OrderStatusBadge from './OrderStatusBadge.vue'
import { useMessages } from '@/features/messages/message.store'
import AdminOrderActions from './AdminOrderActions.vue'
import PetCard from '@/features/customer-profile/PetCard.vue'
import PetPhoto from '@/features/customer-profile/PetPhoto.vue'
import PetDetailDialog from '@/features/customer-profile/PetDetailDialog.vue'
import { createSession } from '@/features/assistant/api'
import { fulfillmentLocation, fulfillmentQuery, fulfillmentQueues } from '@/features/reporting/fulfillment'

const route = useRoute()
const router = useRouter()
const role = computed(() => route.meta.orderRole)
const session = useSessionStore()
const messages = useMessages()
const staffView = computed(() => role.value === 'institution' && isInstitutionStaff(session.account))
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
const actionDialog = ref(null)
const petSectionOpen = ref(true)
const timelineOpen = ref(true)
const now = ref(Date.now())
const quoted = ref(window.history.state?.quotedAmount)

const adminExceptions = computed(() => order.value ? orderExceptions(order.value, now.value) : [])
const adminDeadline = computed(() => {
  const value = order.value
  if (!value) return ''
  if (value.status === 'AWAITING_PAYMENT' && value.payDeadlineAt) return '付款截止 ' + formatTime(value.payDeadlineAt, value.timeZone)
  if (value.status === 'PENDING_CONFIRMATION' && value.confirmationDeadlineAt) return '接单截止 ' + formatTime(value.confirmationDeadlineAt, value.timeZone)
  return ''
})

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
    if (order.value?.status === 'PENDING_CONFIRMATION' &&
      (!order.value.confirmationDeadlineAt || Date.parse(order.value.confirmationDeadlineAt) > now.value)) return ['accept', 'reject']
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
const showActionCard = computed(() => Boolean(deadline.value || allowed.value.length || editing.value || route.hash === '#order-actions'))
const orderTone = computed(() => customerOrderTone(order.value?.status))
const insufficientBalance = computed(() => Boolean(
  wallet.data.value?.demoTopupEnabled
  && order.value
  && cents(wallet.data.value.balance) !== null
  && cents(order.value.totalAmount) !== null
  && cents(wallet.data.value.balance) < cents(order.value.totalAmount),
))

const progressSteps = computed(() => {
  const status = order.value?.status
  if (!status || ['CANCELLED', 'REJECTED', 'REFUNDED', 'REFUND_PENDING'].includes(status)) return []
  const rank = {
    PENDING_CONFIRMATION: 1,
    AWAITING_PAYMENT: 2,
    CONFIRMED: 3,
    CHECKED_IN: 3,
    COMPLETED: 4,
  }[status] ?? 1
  return [
    { title: '提交预约', note: '已下单', state: 'done' },
    { title: '机构确认', note: rank > 1 ? '已接单' : '待确认', state: rank > 1 ? 'done' : 'current' },
    { title: '模拟支付', note: rank > 2 ? '已支付' : rank === 2 ? '待支付' : '确认后支付', state: rank > 2 ? 'done' : rank === 2 ? 'current' : 'upcoming' },
    {
      title: status === 'CHECKED_IN' ? '照护中' : '入住与完成',
      note: status === 'COMPLETED' ? '已完成' : status === 'CHECKED_IN' ? '已入住' : status === 'CONFIRMED' ? '待入住' : '待开始',
      state: status === 'COMPLETED' ? 'done' : ['CONFIRMED', 'CHECKED_IN'].includes(status) ? 'current' : 'upcoming',
    },
  ]
})

const quickAnchors = computed(() => {
  if (role.value !== 'customer' || !order.value) return []
  return [
    ...(showActionCard.value ? [{ hash: '#order-actions', label: deadline.value ? '支付与操作' : '预约操作' }] : []),
    ...(canShowHealth.value ? [{ hash: '#health-records', label: '照护记录' }] : []),
    { hash: '#order-conversation', label: '预约沟通' },
    ...(order.value.paidAt ? [{ hash: '#order-refunds', label: '退款记录' }] : []),
    { hash: '#order-complaints', label: '订单投诉' },
    { hash: '#order-timeline', label: '订单时间线' },
  ]
})

watch(() => [order.value?.id, route.hash, id.value, detail.pending.value], async ([loadedId, hash, currentId, pending]) => {
  if (loadedId !== currentId || pending || !['#health-records', '#order-actions', '#order-conversation', '#order-review', '#order-timeline'].includes(hash)) return
  if (hash === '#order-conversation' && role.value !== 'admin') return messages.show({ orderId: currentId })
  if (hash === '#health-records' && !canShowHealth.value) return
  await nextTick()
  if (route.params.id !== currentId || route.hash !== hash) return
  const section = document.getElementById(hash.slice(1))
  section?.scrollIntoView()
  section?.querySelector('h2, summary')?.focus({ preventScroll: true })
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
  const confirmation = order.value?.status === 'PENDING_CONFIRMATION' && order.value.confirmationDeadlineAt
  const expired = deadline.value && remaining.value === 0 || confirmation && Date.parse(confirmation) <= now.value
  if (expired && now.value - lastCheck >= 5000 && !action.pending.value && !detail.pending.value) {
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
  petSectionOpen.value = true
  timelineOpen.value = true
})

function recoverReadError(err) {
  if (err.status === 403) return router.replace({ name: 'forbidden' })
  if (err.status === 404) return router.replace({ name: 'resource-not-found' })
  detail.reload()
}

function open(kind) {
  action.error.value = null
  editing.value = kind
}

function timelineTone(toStatus) {
  if (['CONFIRMED', 'CHECKED_IN', 'COMPLETED'].includes(toStatus)) return 'ok'
  if (['REJECTED', 'CANCELLED'].includes(toStatus)) return 'danger'
  if (['REFUND_PENDING', 'REFUNDED'].includes(toStatus)) return 'refund'
  return 'default'
}

async function submit() {
  const kind = editing.value
  if (!allowed.value.includes(kind) || detail.pending.value) return
  const currentId = id.value
  let succeeded = false
  await action.run(async (signal) => {
    if (kind === 'reject' && !reason.value.trim()) throw new ApiError('REASON_REQUIRED', '请填写拒单原因。')
    try {
      await orderAction(role.value, currentId, kind, ['cancel', 'reject'].includes(kind) ? { reason: reason.value.trim() } : undefined, signal)
      if (!staffView.value) unread.refresh()
      succeeded = true
      if (id.value === currentId) {
        reason.value = ''
      }
    } finally {
      if (id.value === currentId && !signal.aborted) {
        detail.reload()
        if (kind === 'payments/wallet') wallet.reload()
      }
    }
  }, kind === 'payments/wallet' ? '模拟支付已完成。' : '订单状态已更新。')

  if (succeeded && id.value === currentId) {
    await actionDialog.value?.close()
  }
}
</script>

<template>
  <div class="order-topbar" data-page-enter="shell">
    <RouterLink v-if="fulfillmentReturn" class="back-link" :to="fulfillmentReturn">
      <ArrowLeft :size="16" aria-hidden="true" />
      <span>返回今日履约</span>
    </RouterLink>
    <RouterLink v-else class="back-link" :to="{ name: role + '-orders', query: route.query, hash: role === 'admin' ? '' : '#order-row-' + id }">
      <ArrowLeft :size="16" aria-hidden="true" />
      <span>{{ role === 'admin' ? '返回平台订单' : '返回预约列表' }}</span>
    </RouterLink>

    <div class="topbar-actions">
      <button v-if="role === 'customer' && order" class="button button-quiet topbar-btn" type="button"
        :disabled="detail.pending.value || consultation.pending.value" @click="consultOrder">
        <MessageSquareHeart :size="16" aria-hidden="true" />
        <span>{{ consultation.pending.value ? '正在进入…' : '咨询这笔订单' }}</span>
      </button>
      <button class="button button-quiet topbar-btn" type="button" :disabled="detail.pending.value || action.pending.value"
        @click="detail.reload">
        <RefreshCw :size="15" :class="{ 'is-spinning': detail.pending.value }" aria-hidden="true" />
        <span>{{ detail.pending.value ? '刷新中…' : '刷新订单' }}</span>
      </button>
    </div>
  </div>

  <header class="order-page-title" data-page-enter="shell">
    <h1>预约详情</h1>
    <span v-if="order" class="order-no-chip">订单号 <span class="record-number">{{ order.orderNo }}</span></span>
  </header>

  <span hidden :data-page-enter-state="detail.pending.value && !order ? 'pending' : detail.error.value && !order ? 'settled' : 'ready'" />

  <section v-if="detail.pending.value && !order" class="order-skeletons" role="status" aria-busy="true" aria-label="正在读取预约详情">
    <p class="visually-hidden">正在读取…</p>
    <div class="skeleton-hero" aria-hidden="true">
      <div class="skeleton-line short"></div>
      <div class="skeleton-line title"></div>
      <div class="skeleton-line wide"></div>
    </div>
    <div class="skeleton-grid" aria-hidden="true">
      <div class="skeleton-panel"></div>
      <div class="skeleton-panel side"></div>
    </div>
  </section>

  <section v-else-if="detail.error.value && !order" class="order-error-card" role="alert">
    <span class="order-error-icon" aria-hidden="true"><ShieldAlert :size="24" /></span>
    <div>
      <h2>{{ detail.error.value.status === 404 ? '资源不存在或无法访问' : detail.error.value.status === 403 ? '没有访问权限' : '读取失败' }}</h2>
      <p>{{ detail.error.value.message }}</p>
      <p v-if="detail.error.value.requestId" class="error-ref">请求编号 {{ detail.error.value.requestId }}</p>
    </div>
    <button type="button" class="button button-quiet" @click="recoverReadError(detail.error.value)">
      {{ [403, 404].includes(detail.error.value.status) ? '查看详情' : '重试' }}
    </button>
  </section>

  <template v-else-if="order">
    <Transition name="feedback">
      <div v-if="consultation.error.value" class="feedback-banner" data-tone="error" role="alert">
        <CircleAlert :size="18" aria-hidden="true" />
        <div>
          <strong>操作未完成</strong>
          <p>{{ consultation.error.value.message }}</p>
          <p v-if="consultation.error.value.requestId" class="feedback-ref">请求编号 {{ consultation.error.value.requestId }}</p>
        </div>
      </div>
    </Transition>

    <Transition name="feedback">
      <div v-if="action.error.value && !editing" class="feedback-banner" data-tone="error" role="alert">
        <CircleAlert :size="18" aria-hidden="true" />
        <div>
          <strong>操作未完成</strong>
          <p>{{ action.error.value.message }}</p>
          <p v-if="action.error.value.requestId" class="feedback-ref">请求编号 {{ action.error.value.requestId }}</p>
        </div>
      </div>
      <div v-else-if="action.notice.value" class="feedback-banner" data-tone="ok" role="status">
        <CheckCircle2 :size="18" aria-hidden="true" />
        <div>
          <strong>{{ action.notice.value }}</strong>
          <p>当前订单状态与时间线已同步更新。</p>
        </div>
      </div>
    </Transition>

    <p v-if="quoted && quoted !== order.totalAmount" role="status" class="price-change-banner">
      <CircleAlert :size="17" aria-hidden="true" />
      <span>提交时价格有变化。原报价 <MoneyAmount :value="quoted" />，当前订单金额 <MoneyAmount :value="order.totalAmount" />。</span>
    </p>

    <section v-if="role !== 'admin'" class="order-overview" :data-tone="orderTone" aria-label="当前预约" data-page-enter="body">
      <div class="overview-top">
        <div class="overview-identity">
          <PetPhoto v-if="pet?.photoFileId" :pet="pet" class="overview-pet-avatar" />
          <div v-else class="overview-pet-avatar" aria-hidden="true">{{ petInitial(order.petName || pet?.name) }}</div>
          <div class="overview-titles">
            <div class="overview-title-row">
              <h2>{{ order.petName || pet?.name || order.serviceName }}</h2>
              <OrderStatusBadge :status="order.status" />
            </div>
            <p class="overview-subtitle">
              {{ role === 'institution' ? order.customerName || (order.customerAccountId ? `客户 #${order.customerAccountId}` : '客户') : order.institutionName }} · {{ order.serviceName }}
            </p>
          </div>
        </div>
        <div class="overview-amount-box">
          <span>{{ staffView ? '支付状态' : '订单金额' }}</span>
          <strong v-if="staffView">{{ operationalPaymentStatus(order) }}</strong>
          <strong v-else class="money-value"><MoneyAmount :value="order.totalAmount" /></strong>
        </div>
      </div>

      <ol v-if="progressSteps.length" class="overview-steps plain-list" aria-label="预约进度">
        <li v-for="(step, idx) in progressSteps" :key="step.title" :data-state="step.state"
          :aria-current="step.state === 'current' ? 'step' : undefined">
          <span class="step-dot" aria-hidden="true">
            <Check v-if="step.state === 'done'" :size="13" :stroke-width="2.8" />
            <template v-else>{{ idx + 1 }}</template>
          </span>
          <span class="step-label">
            <strong>{{ step.title }}</strong>
            <small>{{ step.note }}</small>
          </span>
        </li>
      </ol>

      <dl class="overview-facts">
        <div>
          <dt><CalendarDays :size="14" aria-hidden="true" /> 入住日期</dt>
          <dd class="tabular">{{ order.checkIn }}</dd>
        </div>
        <div>
          <dt><CalendarDays :size="14" aria-hidden="true" /> 离店日期</dt>
          <dd class="tabular">{{ order.checkOut }}</dd>
        </div>
        <div>
          <dt><Clock :size="14" aria-hidden="true" /> 寄养时长</dt>
          <dd class="tabular">{{ order.nights }} 晚 · {{ order.timeZone }}</dd>
        </div>
      </dl>

      <div v-if="order.status === 'PENDING_CONFIRMATION' && order.confirmationDeadlineAt" class="overview-guidance" data-tone="waiting">
        <Clock :size="16" aria-hidden="true" />
        <p>接单截止 <strong>{{ formatTime(order.confirmationDeadlineAt, order.timeZone) }}</strong>，到期未接单将自动取消。</p>
      </div>

      <div v-else-if="role === 'customer' && order.status === 'AWAITING_PAYMENT' && deadline" class="overview-guidance" data-tone="attention">
        <Wallet :size="16" aria-hidden="true" />
        <p>
          请在 <strong>{{ formatTime(deadline, order.timeZone) }}</strong> 前完成支付
          <span v-if="remaining" class="guidance-countdown tabular">剩余 {{ timerLabel }}</span>
        </p>
      </div>

      <div v-else-if="role === 'customer' && order.status === 'CONFIRMED'" class="overview-guidance" data-tone="ok">
        <MapPin :size="16" aria-hidden="true" />
        <p>请在 <strong>{{ order.checkIn }}</strong> 到店办理入住，提前备好宠物日常用品和疫苗资料。</p>
        <RouterLink class="guidance-action" :to="{ name: 'institution-detail', params: { id: order.institutionId } }">
          <span>查看机构地址</span>
          <ArrowRight :size="14" aria-hidden="true" />
        </RouterLink>
      </div>

      <div v-else-if="role === 'customer' && order.status === 'CHECKED_IN'" class="overview-guidance" data-tone="ok">
        <HeartHandshake :size="16" aria-hidden="true" />
        <p>宠物正在机构照护中，每日健康日报与照片将持续更新在下方。</p>
        <RouterLink v-if="canShowHealth" class="guidance-action" :to="{ hash: '#health-records' }">
          <span>查看照护记录</span>
          <ArrowRight :size="14" aria-hidden="true" />
        </RouterLink>
      </div>

      <div v-else-if="role === 'customer' && order.status === 'REFUND_PENDING'" class="overview-guidance" data-tone="refund">
        <Clock :size="16" aria-hidden="true" />
        <p>平台正在审核退款申请，可在下方「退款记录」查看详情与进度。</p>
      </div>

      <div v-else-if="role === 'customer' && order.status === 'COMPLETED'" class="overview-guidance" data-tone="ok">
        <Sparkles :size="16" aria-hidden="true" />
        <p>本次寄养已完成，欢迎分享真实入住体验，方便其他宠主参考。</p>
        <div class="actions order-summary-links">
          <RouterLink :to="{ hash: '#order-review' }" class="button button-primary">查看或填写评价</RouterLink>
          <RouterLink v-if="canShowHealth" :to="{ hash: '#health-records' }" class="button button-quiet">查看照护记录</RouterLink>
        </div>
      </div>

      <div v-else-if="role === 'customer' && ['REJECTED', 'CANCELLED', 'REFUNDED'].includes(order.status)" class="overview-guidance" data-tone="neutral">
        <CircleAlert :size="16" aria-hidden="true" />
        <p>{{ order.status === 'REJECTED' ? '机构未能承接本次预约，建议查看附近其他寄养机构。' : order.status === 'REFUNDED' ? '该订单已完成退款处理。' : '该预约已取消关闭。' }}</p>
        <RouterLink class="guidance-action" :to="{ name: 'institutions' }">
          <span>重新查找机构</span>
          <ArrowRight :size="14" aria-hidden="true" />
        </RouterLink>
      </div>

      <template v-if="role === 'institution'">
        <p v-if="detail.data.value.careSnapshot ? detail.data.value.careSnapshot.specialCareNotes : pet?.specialCareNotes"
          class="institution-care-note preserve-lines">
          <strong>{{ detail.data.value.careSnapshot ? '预约时的照护要求' : '档案照护要求' }}</strong> ·
          {{ detail.data.value.careSnapshot ? detail.data.value.careSnapshot.specialCareNotes : pet.specialCareNotes }}
        </p>
        <p v-if="detail.data.value.careSnapshot?.vaccinationNotes" class="institution-care-note preserve-lines">
          <strong>预约时的疫苗说明</strong> · {{ detail.data.value.careSnapshot.vaccinationNotes }}
        </p>
      </template>

      <nav v-if="quickAnchors.length" class="overview-anchors" aria-label="快捷定位">
        <RouterLink v-for="anchor in quickAnchors" :key="anchor.hash" class="anchor-chip"
          :class="{ 'is-active': route.hash === anchor.hash }" :to="{ hash: anchor.hash }">
          {{ anchor.label }}
        </RouterLink>
      </nav>
    </section>

    <section v-if="role === 'admin'" class="admin-order-hero" data-page-enter="body" aria-label="平台订单概况">
      <div class="admin-hero-main">
        <span class="admin-hero-avatar" aria-hidden="true">{{ petInitial(order.petName) }}</span>
        <div class="admin-hero-copy">
          <div class="admin-hero-title">
            <h2>{{ order.institutionName || '机构 #' + order.institutionId }}</h2>
            <OrderStatusBadge :status="order.status" />
          </div>
          <p class="admin-hero-sub">{{ order.petName || '宠物' }} · {{ order.customerName || '客户 #' + order.customerAccountId }} · {{ order.serviceName }}</p>
          <ul v-if="adminExceptions.length" class="admin-hero-flags plain-list">
            <li v-for="key in adminExceptions" :key="key" class="exception-pill" :data-tone="key">{{ exceptions[key] }}</li>
          </ul>
        </div>
      </div>
      <div class="admin-hero-side">
        <div class="admin-hero-amount"><span>订单金额</span><strong class="money-value"><MoneyAmount :value="order.totalAmount" /></strong></div>
        <p class="admin-hero-dates">{{ order.checkIn }} 至 {{ order.checkOut }} · {{ order.nights }} 晚</p>
        <p v-if="adminDeadline" class="admin-hero-deadline">{{ adminDeadline }}</p>
      </div>
    </section>

    <div v-if="role === 'admin'" class="admin-order-stack" data-page-enter="body">
      <section class="order-card">
        <h2>平台订单概况</h2>
        <dl class="data-list">
          <dt>机构 ID</dt><dd class="tabular">{{ order.institutionId }}</dd>
          <dt>客户 ID</dt><dd class="tabular">{{ order.customerAccountId }}</dd>
          <template v-if="order.payDeadlineAt"><dt>付款截止</dt><dd class="tabular">{{ formatTime(order.payDeadlineAt, order.timeZone) }}</dd></template>
          <template v-if="detail.data.value.cancellationRule"><dt>退款规则</dt><dd>版本 {{ detail.data.value.cancellationRule.version }} · 入住前比例 {{ detail.data.value.cancellationRule.beforeCheckInRatio }} · 入住后比例 {{ detail.data.value.cancellationRule.afterCheckInRatio }}</dd></template>
        </dl>
      </section>
      <AdminOrderActions :key="order.id" :order="order" :now="now" :refreshing="detail.pending.value" @changed="detail.reload" />
      <OrderSnapshot :order="order" show-status />
      <section id="order-timeline" class="order-card">
        <h2>订单时间线</h2>
        <ol class="order-timeline plain-list">
          <li v-for="(event, index) in detail.data.value.timeline" :key="index">
            <strong>{{ timelineReasons[event.reasonCode] || orderStatuses[event.toStatus] || event.toStatus }}</strong>
            <time class="tabular" :datetime="event.createdAt">{{ formatTime(event.createdAt, order.timeZone) }}</time>
            <p v-if="event.reason" class="preserve-lines">{{ event.reason }}</p>
          </li>
        </ol>
      </section>
    </div>

    <div v-else class="order-workbench">
      <div class="order-main-column">
        <p v-if="role === 'institution' && order.status === 'CONFIRMED' && !allowed.includes('check-in')" class="institution-checkin-tip">
          请在 {{ order.timeZone }} 当地的计划入住日（{{ order.checkIn }}）登记入住。
        </p>

        <RefundSection v-if="role === 'customer' && order.status === 'REFUND_PENDING'" id="order-refunds" :key="'refund-' + order.id"
          :order="order" :refreshing="detail.pending.value" @changed="detail.reload" />

        <HealthRecords v-if="canShowHealth" :key="order.id" :order="order" :institution="role === 'institution'"
          :refreshing="detail.pending.value" />

        <OrderReview v-if="role === 'customer' && order.status === 'COMPLETED'" id="order-review" :key="order.id" :order="order" />

        <nav v-if="role === 'customer' && (order.previousOrderId || ['CONFIRMED','CHECKED_IN'].includes(order.status))"
          class="order-card related-orders-card" aria-label="关联预约">
          <div>
            <h2>关联寄养安排</h2>
            <p>{{ order.previousOrderId ? '这笔订单由原预约续住创建，可回溯查看或继续延长寄养。' : '如需延长寄养周期，可直接基于当前预约发起续住。' }}</p>
          </div>
          <div class="actions">
            <RouterLink v-if="order.previousOrderId" class="button button-quiet" :to="{ name: 'customer-order', params: { id: order.previousOrderId } }">
              查看原预约
            </RouterLink>
            <RouterLink v-if="['CONFIRMED','CHECKED_IN'].includes(order.status)" class="button button-quiet"
              :to="{ name: 'customer-booking', params: { serviceId: order.serviceId },
                query: { previousOrderId: order.id, checkIn: order.checkOut, petId: order.petId } }">
              申请续住
            </RouterLink>
          </div>
        </nav>

        <button type="button" id="order-conversation" class="button button-primary" @click="messages.show({ orderId: order.id })">
          {{ role === 'customer' ? '联系机构' : '联系客户' }}
        </button>

        <section v-if="pet" class="order-card order-pet-section" aria-labelledby="order-pet-heading" data-page-enter="body">
          <button type="button" class="collapse-trigger" :aria-expanded="petSectionOpen" @click="petSectionOpen = !petSectionOpen">
            <span class="collapse-icon" aria-hidden="true"><PawPrint :size="17" /></span>
            <span class="collapse-copy">
              <h2 id="order-pet-heading">寄养宠物</h2>
              <small>{{ pet.name }} · 点击卡片可查看完整宠物档案</small>
            </span>
            <ChevronDown class="collapse-chevron" :class="{ 'is-open': petSectionOpen }" :size="18" aria-hidden="true" />
          </button>

          <div class="collapse-region" :class="{ 'is-open': petSectionOpen }">
            <div class="collapse-inner">
              <div class="pet-section-grid">
                <div class="order-pet-card"><PetCard :pet="pet" @open="petOpen = true" /></div>
                <dl v-if="detail.data.value.careSnapshot" class="care-snapshot-list">
                  <div class="care-tile">
                    <dt>预约时的疫苗说明</dt>
                    <dd class="preserve-lines">{{ detail.data.value.careSnapshot.vaccinationNotes || '未填写' }}</dd>
                  </div>
                  <div class="care-tile">
                    <dt>预约时的照护要求</dt>
                    <dd class="preserve-lines">{{ detail.data.value.careSnapshot.specialCareNotes || '未填写' }}</dd>
                  </div>
                </dl>
              </div>
            </div>
          </div>
          <PetDetailDialog v-if="petOpen" :pet="pet" @close="petOpen = false" />
        </section>

        <RefundSection v-if="role === 'customer' && order.paidAt && order.status !== 'REFUND_PENDING'" id="order-refunds"
          :key="order.id" :order="order" :refreshing="detail.pending.value" @changed="detail.reload" />

        <OrderComplaints v-if="role === 'customer'" id="order-complaints" :key="order.id" :order="order" />
      </div>

      <aside class="order-side-rail" data-page-enter="body" aria-label="待办操作与明细">
        <section v-if="showActionCard" id="order-actions" class="order-card order-action-section"
          :class="{ 'is-highlighted': deadline || allowed.length }">
          <header class="action-card-head">
            <div>
              <h2 tabindex="-1">{{ deadline ? (role === 'customer' ? '模拟支付' : '付款进度') : '预约操作' }}</h2>
              <p v-if="deadline">支付截止 {{ formatTime(deadline, order.timeZone) }}（{{ order.timeZone }}）</p>
              <p v-else-if="role === 'customer' && order.status === 'PENDING_CONFIRMATION'">机构确认前可随时取消本次预约</p>
            </div>
            <span v-if="deadline && remaining" class="countdown-badge tabular" :class="{ 'is-urgent': remaining < 300 }">
              剩余 {{ timerLabel }}
            </span>
          </header>

          <p v-if="role === 'institution' && !hasOrderActions" class="action-settled-note">
            预约状态已更新。返回列表查看其他待办。
          </p>

          <p v-if="deadline && !remaining" class="action-expired-note" role="status">
            已到支付截止时间，正在核对订单状态。
          </p>

          <template v-if="deadline && role === 'customer'">
            <div class="wallet-summary-box">
              <div class="wallet-row">
                <span>应付</span>
                <strong class="money-value payable-amount"><MoneyAmount :value="order.totalAmount" /></strong>
              </div>
              <div class="wallet-row">
                <span>模拟钱包余额</span>
                <strong v-if="wallet.data.value" class="tabular"><MoneyAmount :value="wallet.data.value.balance" /></strong>
                <span v-else-if="wallet.pending.value" class="wallet-muted">读取中…</span>
                <span v-else-if="wallet.error.value" class="wallet-error">暂时无法读取余额。{{ wallet.error.value.message }}</span>
              </div>
              <div v-if="wallet.data.value" class="wallet-status-row">
                <span v-if="insufficientBalance" class="field-error">余额不足，请先充值。</span>
                <span v-else class="wallet-sufficient">
                  <CheckCircle2 :size="14" aria-hidden="true" />
                  余额充足，可直接完成支付
                </span>
              </div>
            </div>

            <div class="wallet-quick-links">
              <RouterLink class="button button-quiet" :to="{ name: 'customer-wallet', query: { orderId: order.id } }">查看模拟钱包</RouterLink>
              <RouterLink v-if="wallet.data.value?.demoTopupEnabled" class="button button-quiet"
                :to="{ name: 'customer-wallet', query: { orderId: order.id, topup: '1' } }">模拟充值</RouterLink>
            </div>
          </template>

          <div v-if="allowed.length" class="primary-action-buttons">
            <button v-for="kind in allowed" :key="kind" type="button" class="button"
              :class="kind === 'cancel' || kind === 'reject' ? 'button-quiet' : 'button-primary'"
              :disabled="action.pending.value || detail.pending.value" @click="open(kind)">
              {{ labels[kind] }}
            </button>
          </div>
        </section>

        <OrderSnapshot :order="order" />

        <div v-if="role === 'customer' && order.status === 'CONFIRMED' && wallet.data.value" class="confirmed-wallet-chip">
          <Wallet :size="16" aria-hidden="true" />
          <span>模拟钱包余额</span>
          <strong class="tabular"><MoneyAmount :value="wallet.data.value.balance" /></strong>
        </div>

        <section id="order-timeline" class="order-card timeline-card">
          <button type="button" class="collapse-trigger" :aria-expanded="timelineOpen" @click="timelineOpen = !timelineOpen">
            <span class="collapse-icon" aria-hidden="true"><History :size="17" /></span>
            <span class="collapse-copy">
              <h2>订单时间线</h2>
              <small>共 {{ detail.data.value.timeline?.length || 0 }} 条状态节点</small>
            </span>
            <ChevronDown class="collapse-chevron" :class="{ 'is-open': timelineOpen }" :size="18" aria-hidden="true" />
          </button>

          <div class="collapse-region" :class="{ 'is-open': timelineOpen }">
            <div class="collapse-inner">
              <p v-if="!detail.data.value.timeline?.length" class="timeline-empty">暂无状态流转记录。</p>
              <ol v-else class="order-timeline plain-list timeline-list">
                <li v-for="(event, index) in detail.data.value.timeline" :key="index" :data-tone="timelineTone(event.toStatus)">
                  <strong>{{ timelineReasons[event.reasonCode] || orderStatuses[event.toStatus] || event.toStatus }}</strong>
                  <time class="tabular" :datetime="event.createdAt">{{ formatTime(event.createdAt, order.timeZone) }}</time>
                  <p v-if="event.reason" class="preserve-lines timeline-reason">{{ event.reason }}</p>
                </li>
              </ol>
            </div>
          </div>
        </section>
      </aside>
    </div>

    <OrderActionDialog v-if="editing" ref="actionDialog"
      v-model:reason="reason"
      :kind="editing"
      :order="order"
      :allowed="allowed"
      :wallet-data="wallet.data.value"
      :busy="action.pending.value"
      :error="action.error.value"
      @confirm="submit"
      @close="editing = ''" />
  </template>
</template>

<style scoped>
.visually-hidden {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
  white-space: nowrap;
}
.tabular { font-variant-numeric: tabular-nums; }

/* —— 顶栏与标题 —— */
.order-topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: .75rem;
  flex-wrap: wrap;
  max-width: 74rem;
}
.back-link {
  display: inline-flex;
  align-items: center;
  gap: .4rem;
  padding: .42rem .8rem;
  border-radius: 10px;
  border: 1px solid var(--line);
  background: var(--surface);
  color: var(--ink);
  font-size: .9rem;
  font-weight: 600;
  text-decoration: none;
  transition: border-color .16s ease, background-color .16s ease, color .16s ease;
}
.back-link:hover {
  border-color: var(--accent);
  background: var(--accent-soft);
  color: var(--accent);
}
.topbar-actions {
  display: flex;
  flex-wrap: wrap;
  gap: .55rem;
}
.topbar-btn {
  gap: .4rem;
  min-height: 38px;
  font-size: .88rem;
}
.is-spinning { animation: spin .9s linear infinite; }

.order-page-title {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: .5rem 1rem;
  max-width: 74rem;
  margin-top: .85rem;
}
.order-no-chip {
  padding: .25rem .7rem;
  border-radius: 999px;
  background: var(--tint);
  color: var(--muted);
  font-size: .82rem;
  font-weight: 600;
}

/* —— 骨架屏与错误状态 —— */
.order-skeletons {
  display: grid;
  gap: 1.25rem;
  max-width: 74rem;
  margin-top: 1rem;
}
.skeleton-hero, .skeleton-panel {
  border-radius: 16px;
  background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .7);
  padding: 1.35rem;
}
.skeleton-hero { display: grid; gap: .75rem; }
.skeleton-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.45fr) minmax(21rem, 1fr);
  gap: 1.25rem;
}
.skeleton-panel { height: 18rem; }
.skeleton-panel.side { height: 22rem; }
.skeleton-line {
  height: 1.1rem;
  border-radius: 8px;
  background: linear-gradient(90deg, var(--tint) 25%, #efe5d6 50%, var(--tint) 75%);
  background-size: 200% 100%;
  animation: shimmer 1.4s ease-in-out infinite;
}
.skeleton-line.short { width: 8rem; }
.skeleton-line.title { width: min(20rem, 65%); height: 1.7rem; }
.skeleton-line.wide { width: min(34rem, 90%); }

.order-error-card {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: 1rem 1.2rem;
  max-width: 74rem;
  margin-top: 1.15rem;
  padding: 1.4rem;
  border-radius: 16px;
  background: var(--error-soft);
  box-shadow: inset 0 0 0 1px rgb(145 47 38 / .3);
}
.order-error-icon {
  display: grid;
  place-items: center;
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: rgb(255 253 248 / .85);
  color: var(--error);
}
.order-error-card h2 { font-size: 1.2rem; margin: 0; }
.order-error-card p { margin-top: .25rem; font-size: .92rem; }
.error-ref { font-size: .8rem; font-variant-numeric: tabular-nums; }

/* —— 反馈横幅 —— */
.feedback-banner {
  display: flex;
  align-items: start;
  gap: .65rem;
  max-width: 74rem;
  margin-top: .95rem;
  padding: .9rem 1.05rem;
  border-radius: 14px;
  font-size: .9rem;
}
.feedback-banner[data-tone="ok"] {
  background: var(--accent-soft);
  color: var(--accent);
  border: 1px solid rgb(56 81 57 / .28);
}
.feedback-banner[data-tone="error"] {
  background: var(--error-soft);
  color: var(--error);
  border: 1px solid rgb(145 47 38 / .3);
}
.feedback-banner svg { flex: none; margin-top: .15rem; }
.feedback-banner strong { display: block; font-size: .94rem; }
.feedback-banner p { margin-top: .12rem; font-size: .86rem; color: inherit; }
.feedback-ref { font-size: .78rem; opacity: .85; font-variant-numeric: tabular-nums; }

.feedback-enter-active { transition: opacity .22s ease, transform .24s cubic-bezier(.16, 1, .3, 1); }
.feedback-leave-active { transition: opacity .15s ease; }
.feedback-enter-from, .feedback-leave-to { opacity: 0; transform: translateY(-6px); }

.price-change-banner {
  display: flex;
  align-items: center;
  gap: .5rem;
  max-width: 74rem;
  margin-top: .95rem;
  padding: .8rem 1rem;
  border-radius: 12px;
  background: #fbeed6;
  color: #71420d;
  font-size: .9rem;
}

/* —— 总览卡片 —— */
.order-overview {
  max-width: 74rem;
  margin-top: 1rem;
  border-radius: 16px;
  background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .82);
  overflow: hidden;
}
.overview-top {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: .9rem 1.25rem;
  padding: clamp(1.05rem, 2.5vw, 1.45rem);
}
.overview-identity {
  display: flex;
  align-items: center;
  gap: .9rem;
  min-width: 0;
}
.overview-pet-avatar {
  display: grid;
  place-items: center;
  flex: none;
  width: 3.35rem;
  height: 3.35rem;
  border-radius: 50%;
  background: var(--accent-soft);
  color: var(--accent);
  font-size: 1.25rem;
  font-weight: 750;
  overflow: hidden;
}
.overview-titles { min-width: 0; }
.overview-title-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: .55rem;
}
.overview-title-row h2 {
  margin: 0;
  font-size: clamp(1.28rem, 2.4vw, 1.55rem);
  overflow-wrap: anywhere;
}
.overview-subtitle {
  margin-top: .2rem;
  font-size: .92rem;
  color: var(--muted);
  overflow-wrap: anywhere;
}
.overview-amount-box {
  display: grid;
  justify-items: end;
  padding: .55rem .9rem;
  border-radius: 12px;
  background: var(--paper);
  border: 1px solid rgb(217 207 193 / .78);
}
.overview-amount-box span { font-size: .78rem; color: var(--muted); }
.overview-amount-box strong { font-size: 1.32rem; color: var(--accent); }

/* 进度条 */
.overview-steps {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: .75rem;
  margin: 0;
  padding: .95rem clamp(1.05rem, 2.5vw, 1.45rem);
  border-top: 1px solid rgb(217 207 193 / .65);
  background: rgb(255 249 240 / .55);
}
.overview-steps li {
  position: relative;
  display: flex;
  align-items: center;
  gap: .6rem;
  min-width: 0;
}
.overview-steps li:not(:last-child)::after {
  content: '';
  flex: 1;
  min-width: .75rem;
  height: 2px;
  border-radius: 2px;
  background: var(--line);
}
.overview-steps li[data-state="done"]:not(:last-child)::after { background: var(--accent); }
.step-dot {
  display: grid;
  place-items: center;
  flex: none;
  width: 26px;
  height: 26px;
  border-radius: 50%;
  font-size: .78rem;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  background: var(--tint);
  color: var(--muted);
}
[data-state="done"] .step-dot { background: var(--accent-soft); color: var(--accent); }
[data-state="current"] .step-dot { background: var(--accent); color: #fff; box-shadow: 0 0 0 4px var(--accent-soft); }
.step-label { display: grid; min-width: 0; line-height: 1.3; }
.step-label strong { font-size: .86rem; white-space: nowrap; }
.step-label small { font-size: .75rem; color: var(--muted); }
[data-state="upcoming"] .step-label strong { color: var(--muted); font-weight: 600; }

/* 关键入住指标 */
.overview-facts {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: .75rem;
  margin: 0;
  padding: .9rem clamp(1.05rem, 2.5vw, 1.45rem);
  border-top: 1px solid rgb(217 207 193 / .65);
}
.overview-facts > div { min-width: 0; }
.overview-facts dt {
  display: inline-flex;
  align-items: center;
  gap: .3rem;
  font-size: .8rem;
  color: var(--muted);
}
.overview-facts dd {
  margin: .18rem 0 0;
  color: var(--ink);
  font-size: .95rem;
  font-weight: 650;
}

/* 状态引导条 */
.overview-guidance {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: .55rem .85rem;
  padding: .85rem clamp(1.05rem, 2.5vw, 1.45rem);
  background: var(--accent-soft);
  color: var(--accent);
  font-size: .9rem;
}
.overview-guidance[data-tone="attention"],
.overview-guidance[data-tone="waiting"] { background: #fdf4e4; color: #71420d; }
.overview-guidance[data-tone="refund"] { background: #f2edf8; color: #50366e; }
.overview-guidance[data-tone="neutral"] { background: var(--tint); color: var(--muted); }
.overview-guidance p { color: inherit; flex: 1 1 16rem; }
.guidance-countdown {
  display: inline-block;
  margin-inline-start: .45rem;
  padding: .1rem .5rem;
  border-radius: 999px;
  background: rgb(255 253 248 / .9);
  color: #71420d;
  font-size: .84rem;
  font-weight: 750;
}
.guidance-action {
  display: inline-flex;
  align-items: center;
  gap: .3rem;
  padding: .3rem .75rem;
  border-radius: 999px;
  background: var(--surface);
  color: var(--accent);
  font-size: .84rem;
  font-weight: 650;
  text-decoration: none;
}
.guidance-action:hover { background: #fff; }
.order-summary-links { margin-top: 0; }

.institution-care-note {
  padding: .75rem clamp(1.05rem, 2.5vw, 1.45rem);
  border-top: 1px solid rgb(217 207 193 / .65);
  font-size: .9rem;
  color: var(--ink);
}

.overview-anchors {
  display: flex;
  flex-wrap: wrap;
  gap: .4rem;
  padding: .75rem clamp(1.05rem, 2.5vw, 1.45rem);
  border-top: 1px solid rgb(217 207 193 / .65);
  background: var(--paper);
}
.anchor-chip {
  padding: .24rem .68rem;
  border-radius: 999px;
  border: 1px solid var(--line);
  background: var(--surface);
  color: var(--muted);
  font-size: .82rem;
  font-weight: 600;
  text-decoration: none;
  transition: border-color .15s ease, color .15s ease, background-color .15s ease;
}
.anchor-chip:hover, .anchor-chip.is-active {
  border-color: var(--accent);
  background: var(--accent-soft);
  color: var(--accent);
}

/* —— 双栏工作台 —— */
.order-workbench {
  display: grid;
  grid-template-columns: minmax(0, 1.45fr) minmax(21rem, 1fr);
  align-items: start;
  gap: 1.35rem;
  max-width: 74rem;
  margin-top: 1.35rem;
}
.order-main-column {
  display: grid;
  gap: 1.15rem;
  min-width: 0;
}
.order-side-rail {
  position: sticky;
  top: calc(var(--workspace-toolbar, 64px) + 1.2rem);
  display: grid;
  gap: 1.05rem;
  min-width: 0;
}

.order-card {
  padding: clamp(1.05rem, 2.2vw, 1.45rem);
  border-radius: 16px;
  background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .82);
}

/* 统一内部工作区子组件卡片样式（RefundSection / HealthRecords / OrderReview / OrderComplaints） */
.order-main-column :deep(.work-section) {
  max-width: none;
  margin-top: 0;
  padding: clamp(1.05rem, 2.2vw, 1.45rem);
  border-top: 0;
  border-radius: 16px;
  background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .82);
}

.admin-order-hero {
  display: flex;
  align-items: stretch;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 1rem 1.4rem;
  max-width: 68rem;
  margin-top: 1.15rem;
  padding: clamp(1.05rem, 2.2vw, 1.35rem);
  border-radius: 16px;
  background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .82);
}
.admin-hero-main { display: flex; flex: 1; align-items: center; gap: .9rem; min-width: min(100%, 20rem); }
.admin-hero-avatar {
  display: grid;
  flex: none;
  place-items: center;
  width: 3rem;
  height: 3rem;
  border-radius: 50%;
  background: var(--accent-soft);
  color: var(--accent);
  font-size: 1.1rem;
  font-weight: 750;
}
.admin-hero-copy { min-width: 0; }
.admin-hero-title { display: flex; align-items: center; flex-wrap: wrap; gap: .55rem; }
.admin-hero-title h2 { margin: 0; font-size: 1.18rem; }
.admin-hero-sub { margin: .2rem 0 0; color: var(--muted); font-size: .88rem; overflow-wrap: anywhere; }
.admin-hero-flags { display: flex; flex-wrap: wrap; gap: .35rem; margin: .5rem 0 0; padding: 0; }
.admin-hero-side { display: grid; align-content: center; justify-items: end; gap: .2rem; text-align: end; }
.admin-hero-amount { display: inline-flex; align-items: baseline; gap: .45rem; }
.admin-hero-amount span { color: var(--muted); font-size: .82rem; }
.admin-hero-amount strong { color: var(--accent); font-size: 1.3rem; }
.admin-hero-dates { margin: 0; color: var(--muted); font-size: .85rem; font-variant-numeric: tabular-nums; }
.admin-hero-deadline { margin: 0; color: #71420d; font-size: .82rem; font-weight: 650; }
.exception-pill {
  padding: .16rem .5rem;
  border-radius: 999px;
  background: #fbeed6;
  color: #71420d;
  font-size: .76rem;
  font-weight: 650;
  white-space: nowrap;
  list-style: none;
}
.exception-pill[data-tone="CHECK_OUT_OVERDUE"] { background: var(--error-soft); color: var(--error); }
@media (max-width: 46rem) {
  .admin-hero-side { justify-items: start; text-align: start; }
}

.admin-order-stack {
  display: grid;
  gap: 1.15rem;
  max-width: 68rem;
  margin-top: 1.15rem;
}

.admin-order-stack :deep(.work-section) {
  max-width: none;
  margin-top: 0;
  padding: clamp(1.05rem, 2.2vw, 1.45rem);
  border-top: 0;
  border-radius: 16px;
  background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .82);
}

.institution-checkin-tip {
  padding: .85rem 1rem;
  border-radius: 12px;
  background: var(--accent-soft);
  color: var(--accent);
  font-size: .9rem;
}

.related-orders-card {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: .85rem 1.25rem;
}
.related-orders-card h2 { font-size: 1.06rem; margin: 0; }
.related-orders-card p { margin-top: .2rem; font-size: .88rem; }

/* —— 可折叠卡片通用 —— */
.collapse-trigger {
  display: flex;
  align-items: center;
  gap: .75rem;
  width: 100%;
  padding: 0;
  border: 0;
  background: transparent;
  color: inherit;
  font: inherit;
  text-align: left;
  cursor: pointer;
}
.collapse-icon {
  display: grid;
  place-items: center;
  flex: none;
  width: 2.15rem;
  height: 2.15rem;
  border-radius: 10px;
  background: var(--accent-soft);
  color: var(--accent);
}
.collapse-copy {
  display: grid;
  flex: 1;
  min-width: 0;
}
.collapse-copy h2 { font-size: 1.08rem; margin: 0; }
.collapse-copy small { margin-top: .12rem; font-size: .84rem; color: var(--muted); }
.collapse-chevron {
  flex: none;
  color: var(--muted);
  transition: transform .26s cubic-bezier(.22, 1, .36, 1), color .15s ease;
}
.collapse-trigger:hover .collapse-chevron { color: var(--accent); }
.collapse-chevron.is-open { transform: rotate(180deg); }

.collapse-region {
  display: grid;
  grid-template-rows: 0fr;
  opacity: 0;
  transition: grid-template-rows .28s cubic-bezier(.22, 1, .36, 1), opacity .2s ease;
}
.collapse-region.is-open { grid-template-rows: 1fr; opacity: 1; }
.collapse-inner { overflow: hidden; min-height: 0; }

/* 寄养宠物区 */
.pet-section-grid {
  display: grid;
  grid-template-columns: minmax(0, 19rem) minmax(0, 1fr);
  align-items: start;
  gap: 1rem;
  margin-top: .95rem;
  padding-top: .95rem;
  border-top: 1px solid rgb(217 207 193 / .68);
}
.order-pet-card { min-width: 0; }
.care-snapshot-list {
  display: grid;
  gap: .75rem;
  margin: 0;
}
.care-tile {
  padding: .85rem .95rem;
  border-radius: 12px;
  background: var(--paper);
  border: 1px solid rgb(217 207 193 / .75);
}
.care-tile dt {
  font-size: .8rem;
  font-weight: 700;
  color: var(--accent);
}
.care-tile dd {
  margin: .25rem 0 0;
  color: var(--ink);
  font-size: .92rem;
  line-height: 1.55;
  overflow-wrap: anywhere;
}

/* —— 右侧操作栏 —— */
.order-action-section {
  scroll-margin-top: calc(var(--workspace-toolbar, 64px) + 1rem);
  display: grid;
  gap: .9rem;
}
.order-action-section.is-highlighted {
  box-shadow: inset 0 0 0 1.5px rgb(56 81 57 / .38), 0 14px 32px -24px rgb(41 44 35 / .4);
}
.action-card-head {
  display: flex;
  align-items: start;
  justify-content: space-between;
  gap: .75rem;
}
.action-card-head h2 { font-size: 1.15rem; margin: 0; }
.action-card-head p { margin-top: .18rem; font-size: .84rem; color: var(--muted); }
.countdown-badge {
  flex: none;
  padding: .24rem .65rem;
  border-radius: 999px;
  background: #fbeed6;
  color: #71420d;
  font-size: .84rem;
  font-weight: 750;
}
.countdown-badge.is-urgent {
  background: var(--error-soft);
  color: var(--error);
}
.action-settled-note, .action-expired-note {
  padding: .75rem .9rem;
  border-radius: 10px;
  background: var(--paper);
  font-size: .88rem;
}

.wallet-summary-box {
  display: grid;
  gap: .55rem;
  padding: .9rem 1rem;
  border-radius: 12px;
  background: var(--paper);
  border: 1px solid rgb(217 207 193 / .8);
}
.wallet-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: .75rem;
  font-size: .9rem;
}
.wallet-row > span:first-child { color: var(--muted); }
.payable-amount { font-size: 1.28rem; color: var(--ink); }
.wallet-muted { color: var(--muted); font-size: .86rem; }
.wallet-error { color: var(--error); font-size: .84rem; text-align: right; }
.wallet-status-row {
  padding-top: .45rem;
  border-top: 1px dashed rgb(217 207 193 / .85);
  font-size: .84rem;
}
.wallet-sufficient {
  display: inline-flex;
  align-items: center;
  gap: .35rem;
  color: var(--accent);
  font-weight: 650;
}

.wallet-quick-links {
  display: flex;
  flex-wrap: wrap;
  gap: .5rem;
}
.wallet-quick-links .button {
  flex: 1 1 8rem;
  min-height: 38px;
  font-size: .86rem;
}

.primary-action-buttons {
  display: grid;
  gap: .55rem;
}
.primary-action-buttons .button {
  width: 100%;
}

.confirmed-wallet-chip {
  display: flex;
  align-items: center;
  gap: .5rem;
  padding: .75rem 1rem;
  border-radius: 14px;
  background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .82);
  font-size: .9rem;
  color: var(--muted);
}
.confirmed-wallet-chip svg { color: var(--accent); flex: none; }
.confirmed-wallet-chip strong { margin-inline-start: auto; color: var(--ink); }

/* —— 时间线 —— */
.timeline-card { scroll-margin-top: calc(var(--workspace-toolbar, 64px) + 1rem); }
.timeline-empty {
  padding: .9rem 0 0;
  font-size: .88rem;
  color: var(--muted);
}
.timeline-list {
  margin: .95rem 0 0 .35rem;
  padding-top: .15rem;
}
.timeline-list li {
  margin-block: 0;
  padding-bottom: 1rem;
}
.timeline-list li:last-child { padding-bottom: 0; }
.timeline-list li[data-tone="ok"]::before { background: var(--accent); }
.timeline-list li[data-tone="danger"]::before { background: var(--error); }
.timeline-list li[data-tone="refund"]::before { background: #50366e; }
.timeline-reason {
  margin-top: .3rem;
  padding: .45rem .65rem;
  border-radius: 8px;
  background: var(--paper);
  font-size: .86rem;
  color: var(--ink);
}

@keyframes spin { to { rotate: 360deg; } }
@keyframes shimmer {
  0% { background-position: 100% 0; }
  100% { background-position: -100% 0; }
}

@media (max-width: 980px) {
  .order-workbench, .skeleton-grid { grid-template-columns: minmax(0, 1fr); }
  .order-side-rail { position: static; }
}
@media (max-width: 680px) {
  .overview-steps { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .overview-steps li:not(:last-child)::after { display: none; }
  .overview-facts { grid-template-columns: minmax(0, 1fr); gap: .5rem; }
  .pet-section-grid { grid-template-columns: minmax(0, 1fr); }
  .order-error-card { grid-template-columns: minmax(0, 1fr); }
}
@media (prefers-reduced-motion: reduce) {
  .is-spinning, .skeleton-line { animation: none; }
  .collapse-chevron, .collapse-region, .feedback-enter-active, .feedback-leave-active { transition: none; }
}
</style>
