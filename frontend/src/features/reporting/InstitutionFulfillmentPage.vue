<script setup>
import { computed, onMounted, onUnmounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowRight, ClipboardList, DoorOpen, LogIn, RefreshCw } from 'lucide-vue-next'
import { useRead } from '@/shared/composables/request'
import { formatTime } from '@/shared/lib/fields'
import PageLinks from '@/shared/ui/PageLinks.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import { getInstitutionFulfillment } from './api'
import { fulfillmentLocation, fulfillmentQuery, fulfillmentQueues } from './fulfillment'

const route = useRoute()
const router = useRouter()
const icons = { ACCEPT: ClipboardList, CHECK_IN: LogIn, DAILY_RECORD: ClipboardList, CHECK_OUT: DoorOpen }
const query = computed(() => fulfillmentQuery(route.query))
const selected = computed(() => fulfillmentQueues.find((item) => item.key === query.value.queue))
const request = useRead(query, getInstitutionFulfillment, { keepDataOnReload: true, keepDataOnChange: true })
const snapshot = request.data
const orders = computed(() => request.dataSource.value === query.value ? snapshot.value?.orders : null)
const automaticQueue = computed(() => {
  if (!orders.value || route.query.queue || query.value.page !== 1) return null
  const counts = snapshot.value.counts
  const next = counts.overdueCheckOuts > 0 ? 'CHECK_OUT'
    : fulfillmentQueues.find(item => counts[item.count] > 0)?.key || 'CHECK_IN'
  return next === selected.value.key ? null : next
})

watch(orders, (value) => {
  if (automaticQueue.value) {
    const target = fulfillmentLocation(automaticQueue.value)
    router.replace({ ...target, query: { ...route.query, ...target.query } })
  }
  if (value && value.page > 1 && !value.items.length) {
    const lastPage = Math.max(1, Math.ceil(value.total / value.pageSize))
    if (lastPage < value.page) router.replace(fulfillmentLocation(selected.value.key, lastPage))
  }
})
function refreshOnFocus() {
  if (!document.hidden && !request.pending.value) request.reload()
}
onMounted(() => document.addEventListener('visibilitychange', refreshOnFocus))
onUnmounted(() => document.removeEventListener('visibilitychange', refreshOnFocus))

const reportQuery = computed(() => typeof route.query.from === 'string' && typeof route.query.to === 'string'
  ? { from: route.query.from, to: route.query.to } : {})

function detailLocation(item) {
  return { name: 'institution-order', params: { id: item.id }, hash: selected.value.hash,
    query: { fulfillment: selected.value.key, taskPage: query.value.page > 1 ? query.value.page : undefined } }
}
</script>

<template>
  <div class="fulfillment" :data-page-enter-state="snapshot ? 'ready' : request.pending.value ? 'pending' : 'settled'">
    <header class="page-heading fulfillment-heading" data-page-enter="shell">
      <div>
        <h1>机构工作台</h1>
        <p>查看今天要照护的宠物，直接进入对应预约办理。</p>
      </div>
    </header>

    <section class="fulfillment-desk" aria-labelledby="today-fulfillment">
      <div class="page-heading fulfillment-meta" data-page-enter="shell">
        <div>
          <h2 id="today-fulfillment">今日履约</h2>
          <p v-if="snapshot"><time :datetime="snapshot.today">{{ snapshot.today }}</time> · {{ snapshot.timeZone }}</p>
        </div>
        <button type="button" class="button button-quiet fulfillment-refresh" :disabled="request.pending.value" @click="request.reload()">
          <RefreshCw :size="16" aria-hidden="true" /> 刷新待办
        </button>
      </div>
      <nav class="fulfillment-queues" aria-label="履约队列" data-page-enter="shell">
        <RouterLink v-for="item in fulfillmentQueues" :key="item.key" :to="fulfillmentLocation(item.key)"
          :aria-current="selected.key === item.key ? 'true' : null" :class="{ 'is-current': selected.key === item.key }">
          <component :is="icons[item.key]" :size="19" aria-hidden="true" />
          <span>{{ item.label }}</span>
          <strong v-if="snapshot">{{ snapshot.counts[item.count] }}</strong>
          <small v-if="item.key === 'CHECK_OUT' && snapshot?.counts.overdueCheckOuts" class="fulfillment-overdue">
            {{ snapshot.counts.overdueCheckOuts }} 笔逾期
          </small>
        </RouterLink>
      </nav>
      <div class="fulfillment-list" :aria-busy="request.pending.value">
        <h3>{{ selected.label }}</h3>
        <p class="fulfillment-description">{{ selected.description }}</p>
        <p v-if="snapshot && request.error.value && orders" class="fulfillment-note" role="alert">刷新失败，暂显示上次读取的订单。</p>
        <ReadState v-if="!orders" :pending="request.pending.value" :error="request.error.value" @retry="request.reload" />
        <template v-else>
          <p v-if="!orders.items.length" class="fulfillment-empty">{{ selected.empty }}</p>
          <ul v-else class="plain-list fulfillment-rows">
            <li v-for="item in orders.items" :key="item.id" :data-page-enter="automaticQueue ? null : 'row'">
              <div class="fulfillment-order">
                <strong>{{ item.petName }}</strong><span>{{ item.serviceName }}</span>
                <p>{{ item.orderNo }} · {{ item.checkIn }} 至 {{ item.checkOut }}</p>
                <p v-if="selected.key === 'ACCEPT' && item.confirmationDeadlineAt">接单截止 {{ formatTime(item.confirmationDeadlineAt, snapshot.timeZone) }}</p>
              </div>
              <div class="fulfillment-action">
                <span v-if="selected.key === 'CHECK_OUT' && item.checkOut < snapshot.today" class="fulfillment-overdue">离店逾期</span>
                <RouterLink :to="detailLocation(item)" :aria-label="`${selected.action}：${item.petName}，${item.orderNo}`">
                  {{ selected.action }} <ArrowRight :size="16" aria-hidden="true" />
                </RouterLink>
              </div>
            </li>
          </ul>
          <PageLinks :result="orders" :to-page="page => fulfillmentLocation(selected.key, page)" />
        </template>
      </div>
    </section>

    <section v-if="snapshot" class="fulfillment-bookings" aria-labelledby="fulfillment-bookings" data-page-enter="body">
      <h2 id="fulfillment-bookings">预约进度</h2>
      <nav class="actions" aria-label="预约状态">
        <RouterLink class="button button-quiet" :to="{ name: 'institution-orders', query: { status: 'AWAITING_PAYMENT' } }">
          待支付预约 · {{ snapshot.counts.awaitingPayment }}
        </RouterLink>
      </nav>
      <p>上次更新：{{ formatTime(snapshot.generatedAt, snapshot.timeZone) }}</p>
    </section>
    <nav class="actions fulfillment-bookings" aria-label="机构经营">
      <RouterLink class="button button-quiet" :to="{ name: 'institution-reports', query: reportQuery }">订单报表</RouterLink>
      <RouterLink class="button button-quiet" :to="{ name: 'institution-wallet' }">机构钱包</RouterLink>
    </nav>
  </div>
</template>

<style scoped>
.fulfillment { max-width: 66rem; }
.fulfillment-heading { margin-bottom: 1.65rem; }
.fulfillment-desk { background: var(--surface); border: 1px solid var(--line); border-radius: var(--radius); }
.fulfillment-meta, .fulfillment-list { padding: 1.15rem 1.4rem; }
.fulfillment-meta p, .fulfillment-bookings p { font-size: .86rem; font-variant-numeric: tabular-nums; }
.fulfillment-refresh, .fulfillment-action a { display: inline-flex; align-items: center; justify-content: center; gap: .45rem; }
.fulfillment-queues { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: .4rem; padding: 0 1.4rem; border-bottom: 1px solid var(--line); }
.fulfillment-queues a { display: flex; align-items: center; flex-wrap: wrap; gap: .5rem; min-width: 0; padding: .65rem .8rem;
  border-bottom: 3px solid transparent; text-decoration: none; font-weight: 650; }
.fulfillment-queues a:hover { background: var(--tint); }
.fulfillment-queues a.is-current { background: var(--accent-soft); border-bottom-color: var(--accent); color: var(--accent); }
.fulfillment-queues strong { margin-inline-start: auto; font-variant-numeric: tabular-nums; }
.fulfillment-queues small { flex-basis: 100%; }
@media (max-width: 600px) { .fulfillment-queues { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
.fulfillment-list h3 { margin: 0; font-size: 1.1rem; }
.fulfillment-description, .fulfillment-order p { font-size: .86rem; }
.fulfillment-rows { margin: .75rem 0 0; padding: 0; }
.fulfillment-rows li { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between;
  gap: .4rem 1rem; padding: .8rem 0; border-bottom: 1px solid var(--line); }
.fulfillment-rows li:last-child { border-bottom: 0; }
.fulfillment-order { min-width: 0; overflow-wrap: anywhere; }
.fulfillment-order > span { display: inline-block; margin-inline-start: .65rem; color: var(--muted); font-size: .85rem; }
.fulfillment-order p { font-variant-numeric: tabular-nums; }
.fulfillment-action { display: flex; flex-wrap: wrap; align-items: center; gap: .6rem; }
.fulfillment-action a { min-height: 2.65rem; color: var(--accent); font-weight: 650; }
.fulfillment-overdue, .fulfillment-note { color: var(--error); font-size: .86rem; }
.fulfillment-note, .fulfillment-empty { margin-top: .75rem; }
.fulfillment-empty { border-top: 1px solid var(--line); padding: 1.05rem 0 .4rem; }
.fulfillment-bookings { margin-top: 1.65rem; }
.fulfillment-bookings nav { margin-block: .6rem; }
@media (max-width: 600px) {
  .fulfillment-meta, .fulfillment-list { padding-inline: .85rem; }
  .fulfillment-queues { padding-inline: .6rem; gap: .2rem; }
  .fulfillment-queues a { padding-inline: .42rem; gap: .25rem; font-size: .85rem; justify-content: center; }
  .fulfillment-queues svg { display: none; }
  .fulfillment-queues strong { margin: 0; }
  .fulfillment-rows li { align-items: start; flex-direction: column; gap: .05rem; }
}
</style>
