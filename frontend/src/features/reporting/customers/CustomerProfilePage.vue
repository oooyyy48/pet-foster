<script setup>
import { computed, onBeforeUnmount, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, ArrowRight, Check, Copy, PawPrint, Phone, ShieldAlert } from 'lucide-vue-next'
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import { useRead } from '@/shared/composables/request'
import { formatTime, pageNumber } from '@/shared/lib/fields'
import { useInstitutionProfile } from '@/features/institution/profile.store'
import OrderStatusBadge from '@/features/orders/OrderStatusBadge.vue'
import { institutionTask } from '@/features/orders/institution-tasks'
import { customers } from '../api'
import CountUp from './CountUp.vue'
import { avatarHue, customerFlags, displayName, followUpContext, followUps, initialOf, statusTone, stayDate } from './presentation'
import './customers.css'

const route = useRoute()
const router = useRouter()
const institution = useInstitutionProfile()
const zone = computed(() => institution.profile?.timeZone || 'Asia/Shanghai')
const id = computed(() => route.params.id)
const filters = computed(() => ({ id: id.value, page: pageNumber(route.query.page) }))
const profile = useRead(id, (id, signal) => customers('/' + id, undefined, signal))
const records = useRead(filters, ({ id, page }, signal) => customers('/' + id + '/orders', { page }, signal), { keepDataOnChange: true })

const customer = computed(() => profile.data.value)
const orders = computed(() => records.data.value?.items || [])
const pending = computed(() => followUps(orders.value))
const hiddenActive = computed(() => Math.max(0, (customer.value?.activeOrders || 0) - pending.value.length))
const flags = computed(() => customer.value ? customerFlags(customer.value) : [])
const entranceState = computed(() => profile.error.value || records.error.value ? 'settled'
  : !customer.value || (records.pending.value && !records.data.value) ? 'pending' : 'ready')

// Return to the list the owner came from, keeping its search and segment.
const backTo = computed(() => {
  const back = router.options.history.state?.back
  return typeof back === 'string' && /^\/institution\/customers(?:\?|$)/.test(back) ? back : { name: 'institution-customers' }
})
const toPage = page => ({ query: page > 1 ? { page } : {} })
const orderTo = order => ({ name: 'institution-order', params: { id: order.id }, hash: institutionTask(order)[1] })
const dateOnly = value => value ? new Intl.DateTimeFormat('zh-CN', { dateStyle: 'medium', timeZone: zone.value }).format(new Date(value)) : '—'

const copied = ref('')
let copyTimer
async function copyPhone() {
  clearTimeout(copyTimer)
  try {
    await navigator.clipboard.writeText(customer.value.phone)
    copied.value = '已复制'
  } catch {
    copied.value = '复制失败，请手动选择号码'
  }
  copyTimer = setTimeout(() => { copied.value = '' }, 2200)
}
onBeforeUnmount(() => clearTimeout(copyTimer))
</script>

<template>
  <div class="cx-surface">
    <nav class="cx-crumbs" aria-label="位置" data-page-enter="shell">
      <RouterLink :to="backTo" class="cx-back"><ArrowLeft :size="16" aria-hidden="true" />机构客户</RouterLink>
      <span aria-hidden="true">/</span>
      <span aria-current="page">客户档案</span>
    </nav>
    <span hidden :data-page-enter-state="entranceState" />

    <ReadState :pending="profile.pending.value" :error="profile.error.value" private-resource @retry="profile.reload">
      <template v-if="customer">
        <header class="cx-profile" data-page-enter="body">
          <span class="cx-avatar is-large" :data-hue="avatarHue(customer.id)" aria-hidden="true">{{ initialOf(customer.nickname) }}</span>
          <div class="cx-profile-main">
            <div class="cx-profile-title">
              <h1>{{ displayName(customer) }}</h1>
              <span v-for="flag in flags" :key="flag.key" class="cx-flag" :data-tone="flag.tone">{{ flag.label }}</span>
            </div>
            <div class="cx-contact">
              <span class="cx-phone-number">{{ customer.phone }}</span>
              <a class="cx-chip-button" :href="'tel:' + customer.phone"><Phone :size="14" aria-hidden="true" />拨打</a>
              <button type="button" class="cx-chip-button" :class="{ 'is-done': copied === '已复制' }" @click="copyPhone">
                <Transition name="cx-pop" mode="out-in">
                  <Check v-if="copied === '已复制'" :size="14" aria-hidden="true" />
                  <Copy v-else :size="14" aria-hidden="true" />
                </Transition>
                复制号码
              </button>
              <span class="cx-copy-note" role="status">{{ copied }}</span>
            </div>
            <ul v-if="customer.pets?.length" class="cx-pets plain-list is-roomy" aria-label="寄养过的宠物">
              <li v-for="pet in customer.pets" :key="pet"><PawPrint :size="13" aria-hidden="true" />{{ pet }}</li>
            </ul>
          </div>
          <dl class="cx-profile-dates">
            <div><dt>首次预约</dt><dd>{{ dateOnly(customer.firstOrderAt) }}</dd></div>
            <div><dt>最近预约</dt><dd>{{ dateOnly(customer.lastOrderAt) }}</dd></div>
          </dl>
        </header>

        <dl class="cx-stats" data-page-enter="body">
          <div><dt>累计预约</dt><dd><CountUp :value="customer.orders" /><small>笔</small></dd></div>
          <div data-tone="care"><dt>进行中</dt><dd><CountUp :value="customer.activeOrders ?? 0" /><small>笔</small></dd></div>
          <div><dt>已完成</dt><dd><CountUp :value="customer.completedOrders ?? 0" /><small>笔</small></dd></div>
          <div><dt>已完成消费</dt><dd class="cx-stat-money"><MoneyAmount :value="customer.completedAmount ?? null" /></dd></div>
        </dl>

        <section v-if="pending.length || hiddenActive" class="cx-panel cx-follow" aria-labelledby="cx-follow-title" data-page-enter="body">
          <header class="cx-panel-head">
            <h2 id="cx-follow-title">进行中的预约</h2>
            <span class="cx-count">{{ customer.activeOrders }} 笔</span>
          </header>
          <ul class="cx-follow-list plain-list">
            <li v-for="order in pending" :key="order.id" class="cx-follow-item" :data-tone="statusTone(order.status)">
              <span class="cx-dot" aria-hidden="true" />
              <div class="cx-follow-copy">
                <strong>{{ order.petName || '宠物' }} · {{ order.serviceName }}</strong>
                <span>{{ followUpContext(order, zone) }}</span>
              </div>
              <OrderStatusBadge :status="order.status" />
              <RouterLink class="cx-task" :class="{ 'is-primary': institutionTask(order)[1] }" :to="orderTo(order)">
                {{ institutionTask(order)[1] ? institutionTask(order)[0] : '查看安排' }}<ArrowRight :size="15" aria-hidden="true" />
              </RouterLink>
            </li>
          </ul>
          <p v-if="hiddenActive" class="cx-panel-note">另有 {{ hiddenActive }} 笔进行中的预约在其他分页，可在下方历史订单中翻页查看。</p>
        </section>

        <section class="cx-panel" aria-labelledby="cx-history-title" data-page-enter="body">
          <header class="cx-panel-head">
            <h2 id="cx-history-title">历史订单</h2>
            <span v-if="records.data.value" class="cx-count">{{ records.data.value.total }} 笔</span>
          </header>
          <div class="cx-progress" :class="{ 'is-on': records.pending.value && records.data.value }" aria-hidden="true" />
          <div v-if="records.pending.value && !records.data.value" class="cx-skeletons is-flush" role="status" aria-busy="true">
            <span class="visually-hidden">正在读取历史订单…</span>
            <div v-for="n in 3" :key="n" class="cx-skeleton" aria-hidden="true"><span class="cx-sk-lines"><i /><i /></span><span class="cx-sk-pill" /></div>
          </div>
          <div v-else-if="records.error.value" class="cx-state is-flush" data-tone="error" role="alert">
            <span class="cx-state-icon" aria-hidden="true"><ShieldAlert :size="20" /></span>
            <div><h3>历史订单读取失败</h3><p>{{ records.error.value.message }}</p></div>
            <button type="button" class="button button-quiet" @click="records.reload">重试</button>
          </div>
          <p v-else-if="!orders.length" class="cx-panel-note">暂无历史订单。</p>
          <template v-else>
            <ol class="cx-timeline plain-list records" :class="{ 'is-stale': records.pending.value }">
              <li v-for="order in orders" :key="order.id" class="cx-event" :data-tone="statusTone(order.status)" data-page-enter="row">
                <time class="cx-event-date" :datetime="order.checkIn">
                  <strong>{{ stayDate(order.checkIn).label }}</strong><small>{{ stayDate(order.checkIn).year }}</small>
                </time>
                <span class="cx-dot" aria-hidden="true" />
                <div class="cx-event-body">
                  <RouterLink class="cx-event-link" :to="orderTo(order)">
                    <strong>{{ order.petName || '宠物' }} · {{ order.serviceName }}</strong>
                  </RouterLink>
                  <p>{{ order.checkIn }} 至 {{ order.checkOut }} · {{ order.nights }} 晚 · <span class="cx-mono">{{ order.orderNo }}</span></p>
                  <p v-if="order.createdAt" class="cx-event-meta">下单于 {{ formatTime(order.createdAt, order.timeZone || zone) }}</p>
                </div>
                <div class="cx-event-side">
                  <MoneyAmount :value="order.totalAmount" />
                  <OrderStatusBadge :status="order.status" />
                </div>
              </li>
            </ol>
            <PageLinks v-if="records.data.value" :result="records.data.value" :to-page="toPage" />
          </template>
        </section>
      </template>
    </ReadState>
  </div>
</template>
