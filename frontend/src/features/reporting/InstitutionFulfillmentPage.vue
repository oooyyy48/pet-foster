<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ArrowRight, ArrowUpRight, CalendarDays, ChartNoAxesCombined, ChevronRight, CircleAlert, ClipboardCheck,
  Clock3, HeartPulse, HousePlus, ListChecks, LogOut, Package, PawPrint, RefreshCw, Search, Users, Wallet,
} from 'lucide-vue-next'
import { canUseInstitutionRoute } from '@/app/router/institution-access'
import { useSessionStore } from '@/features/auth/session.store'
import cat from '@/shared/assets/intro-cat.png'
import dog from '@/shared/assets/intro-dog.png'
import FulfillmentBreakdown from './FulfillmentBreakdown.vue'
import { useRead } from '@/shared/composables/request'
import { formatTime } from '@/shared/lib/fields'
import PageLinks from '@/shared/ui/PageLinks.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import { getInstitutionFulfillment } from './api'
import { fulfillmentLocation, fulfillmentQuery, fulfillmentQueues } from './fulfillment'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const icons = { ACCEPT: ClipboardCheck, CHECK_IN: HousePlus, DAILY_RECORD: HeartPulse, CHECK_OUT: LogOut }
const query = computed(() => fulfillmentQuery(route.query))
const selected = computed(() => fulfillmentQueues.find((item) => item.key === query.value.queue))
const request = useRead(query, getInstitutionFulfillment, { keepDataOnReload: true, keepDataOnChange: true })
const snapshot = request.data
const orders = computed(() => request.dataSource.value === query.value ? snapshot.value?.orders : null)
const priorityTask = computed(() => {
  const counts = snapshot.value?.counts
  if (!counts) return null
  return counts.overdueCheckOuts > 0 ? 'CHECK_OUT'
    : fulfillmentQueues.find(item => counts[item.count] > 0)?.key
})
const automaticQueue = computed(() => {
  if (!orders.value || route.query.queue || query.value.page !== 1) return null
  const next = priorityTask.value || 'CHECK_IN'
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

const keyword = ref('')
function searchBookings() {
  router.push({ name: 'institution-orders', query: { keyword: keyword.value.trim() || undefined } })
}

const shortcuts = computed(() => [
  { name: 'institution-services', label: '寄养套餐', icon: Package },
  { name: 'institution-customers', label: '机构客户', icon: Users },
  { name: 'institution-reports', label: '订单报表', icon: ChartNoAxesCombined, query: reportQuery.value },
  { name: 'institution-wallet', label: '机构钱包', icon: Wallet },
].filter(item => canUseInstitutionRoute(session.account, item.name)))

const businessDate = computed(() => snapshot.value && new Intl.DateTimeFormat('zh-CN', {
  dateStyle: 'full', timeZone: 'UTC',
}).format(new Date(snapshot.value.today + 'T00:00:00Z')))
const updatedAt = computed(() => snapshot.value && new Intl.DateTimeFormat('zh-CN', {
  timeStyle: 'medium', timeZone: snapshot.value.timeZone,
}).format(new Date(snapshot.value.generatedAt)))

const nextTask = computed(() => fulfillmentQueues.find(item =>
  item.key !== selected.value.key && item.key === priorityTask.value))
const loadingList = computed(() => !!automaticQueue.value || (!orders.value && request.pending.value))
const taskTitle = ref(null)
async function showQueue(queue) {
  await router.push(fulfillmentLocation(queue))
  await nextTick()
  if (!taskTitle.value) return
  taskTitle.value.focus({ preventScroll: true })
  taskTitle.value.scrollIntoView({ block: 'nearest' })
}
</script>

<template>
  <div class="fulfillment" :data-page-enter-state="snapshot ? 'ready' : request.pending.value ? 'pending' : 'settled'">
    <header class="desk-heading" data-page-enter="shell">
      <div>
        <h1>机构工作台</h1>
        <p class="desk-date">
          <CalendarDays :size="15" aria-hidden="true" />
          <time v-if="snapshot" :datetime="snapshot.today">{{ businessDate }}</time>
          <span v-else>今日履约</span>
          <span v-if="snapshot">{{ snapshot.timeZone }}</span>
        </p>
      </div>
      <div class="desk-sync">
        <span v-if="snapshot" role="status" :class="{ stale: request.error.value }">
          {{ request.error.value ? '上次更新' : request.pending.value ? '更新中' : '已更新' }}
          <time :datetime="snapshot.generatedAt" :title="formatTime(snapshot.generatedAt, snapshot.timeZone)">{{ updatedAt }}</time>
        </span>
        <button type="button" class="button button-quiet" :disabled="request.pending.value" @click="request.reload()">
          <RefreshCw :size="16" aria-hidden="true" />刷新待办
        </button>
      </div>
    </header>

    <nav class="fulfillment-queues" aria-label="履约队列" data-page-enter="shell">
      <RouterLink v-for="item in fulfillmentQueues" :key="item.key" :to="fulfillmentLocation(item.key)"
        :data-queue="item.key" :aria-current="selected.key === item.key ? 'true' : null">
        <span class="queue-title">
          <span class="queue-icon"><component :is="icons[item.key]" :size="19" aria-hidden="true" /></span>
          {{ item.label }}
          <ArrowUpRight class="queue-arrow" :size="17" aria-hidden="true" />
        </span>
        <span class="queue-value">
          <strong>{{ snapshot?.counts[item.count] ?? '—' }}</strong>
          <small v-if="item.key === 'CHECK_OUT' && snapshot?.counts.overdueCheckOuts" class="overdue">
            {{ snapshot.counts.overdueCheckOuts }} 笔逾期
          </small>
        </span>
        <PawPrint class="queue-mark" :size="88" aria-hidden="true" />
      </RouterLink>
    </nav>

    <div class="desk-content">
      <section class="desk-panel fulfillment-list" aria-labelledby="task-title" :aria-busy="request.pending.value">
        <div class="task-head" data-page-enter="shell">
          <h2 id="task-title" ref="taskTitle" tabindex="-1">
            <ListChecks :size="21" aria-hidden="true" />今日履约
            <span>{{ selected.label }}</span>
          </h2>
          <form class="booking-search" role="search" aria-label="搜索全部预约" @submit.prevent="searchBookings">
            <input v-model="keyword" type="search" maxlength="80" aria-label="订单号、宠物或客户"
              placeholder="搜订单号、宠物或客户" enterkeyhint="search" />
            <button type="submit" aria-label="搜索全部预约" title="搜索全部预约">
              <Search :size="17" aria-hidden="true" />
            </button>
          </form>
          <p>{{ selected.description }}</p>
        </div>
        <p v-if="snapshot && request.error.value && orders" class="desk-note" role="alert">
          <CircleAlert :size="16" aria-hidden="true" />刷新失败，暂显示上次读取的订单。
        </p>
        <div v-if="loadingList" class="task-loading" role="status" aria-label="正在读取待办">
          <span v-for="index in 3" :key="index" aria-hidden="true"></span>
        </div>
        <ReadState v-else-if="!orders" :error="request.error.value" @retry="request.reload" />
        <template v-else>
          <div v-if="!orders.items.length" class="task-empty">
            <div aria-hidden="true"><img :src="dog" alt="" /><img :src="cat" alt="" /></div>
            <strong role="status">{{ selected.empty }}</strong>
            <RouterLink v-if="nextTask" :to="fulfillmentLocation(nextTask.key)">
              去{{ nextTask.action }} <ArrowRight :size="16" aria-hidden="true" />
            </RouterLink>
            <RouterLink v-else :to="{ name: 'institution-orders' }">
              查看全部预约 <ArrowRight :size="16" aria-hidden="true" />
            </RouterLink>
          </div>
          <ul v-else class="plain-list fulfillment-rows">
            <li v-for="item in orders.items" :key="item.id" data-page-enter="row">
              <div class="task-pet">
                <span class="pet-icon"><PawPrint :size="19" aria-hidden="true" /></span>
                <div>
                  <strong>{{ item.petName }}</strong>
                  <span>{{ item.serviceName }}</span>
                  <p>{{ item.orderNo }}</p>
                </div>
              </div>
              <div class="task-stay">
                <p><time :datetime="item.checkIn">{{ item.checkIn }}</time> 至 <time :datetime="item.checkOut">{{ item.checkOut }}</time></p>
                <span v-if="selected.key === 'ACCEPT' && item.confirmationDeadlineAt" class="deadline">
                  <Clock3 :size="13" aria-hidden="true" />接单截止 {{ formatTime(item.confirmationDeadlineAt, snapshot.timeZone) }}
                </span>
                <span v-else-if="selected.key === 'CHECK_OUT' && item.checkOut < snapshot.today" class="overdue">
                  <CircleAlert :size="13" aria-hidden="true" />离店逾期
                </span>
              </div>
              <RouterLink class="task-action" :to="detailLocation(item)" :aria-label="`${selected.action}：${item.petName}，${item.orderNo}`">
                {{ selected.action }} <ArrowRight :size="15" aria-hidden="true" />
              </RouterLink>
            </li>
          </ul>
          <PageLinks :result="orders" :to-page="page => fulfillmentLocation(selected.key, page)" />
        </template>
      </section>

      <aside class="desk-aside" aria-label="待办统计与快捷操作">
        <FulfillmentBreakdown :counts="snapshot?.counts" :selected="selected.key"
          :data-page-enter="snapshot ? 'body' : null" @select="showQueue" />
        <nav v-if="shortcuts.length" class="desk-panel shortcuts" aria-label="机构经营">
          <h2>常用功能</h2>
          <div>
            <RouterLink v-for="item in shortcuts" :key="item.name" :to="{ name: item.name, query: item.query }">
              <component :is="item.icon" :size="17" aria-hidden="true" />{{ item.label }}
              <ChevronRight :size="14" aria-hidden="true" />
            </RouterLink>
          </div>
        </nav>
      </aside>
    </div>
  </div>
</template>

<style scoped src="./institution-fulfillment.css"></style>
