<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useSessionStore } from '@/features/auth/session.store'
import { isInstitutionStaff } from '@/app/router/institution-access'
import { ArrowRight, ClipboardList, Clock3, RefreshCw, ShieldAlert } from 'lucide-vue-next'
import { useRead } from '@/shared/composables/request'
import { dateInZone, formatTime, pageNumber } from '@/shared/lib/fields'
import PageLinks from '@/shared/ui/PageLinks.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { listOrders } from './api'
import CustomerOrderCard from './CustomerOrderCard.vue'
import OrderStatusBadge from './OrderStatusBadge.vue'
import { groupCustomerOrders } from './customer-order-presentation'
import { operationalPaymentStatus, orderStatuses } from './status'
import { exceptions, orderExceptions } from './exceptions'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const role = computed(() => route.meta.orderRole)
const admin = computed(() => role.value === 'admin')
const institution = computed(() => role.value === 'institution')
const staffView = computed(() => institution.value && isInstitutionStaff(session.account))
const customerLabel = order => order.customerName || (order.customerAccountId ? `客户 #${order.customerAccountId}` : '客户')
const queryText = (key) => typeof route.query[key] === 'string' ? route.query[key] : ''
const groups = { all: '全部预约', tasks: '待处理与售后', care: '照护中', upcoming: '即将入住', history: '历史预约' }
const filters = computed(() => ({
  orderNo: typeof route.query.orderNo === 'string' ? route.query.orderNo : '',
  institutionId: typeof route.query.institutionId === 'string' ? route.query.institutionId : '',
  exception: Object.hasOwn(exceptions, route.query.exception) ? route.query.exception : '',
  status: Object.hasOwn(orderStatuses, route.query.status) ? route.query.status : '',
  ...(institution.value ? { keyword: queryText('keyword'), from: queryText('from'), to: queryText('to'),
    sort: ['CREATED', 'CHECK_IN'].includes(queryText('sort')) ? queryText('sort') : 'PRIORITY' } : {}),
  ...(role.value === 'customer' ? { group: Object.hasOwn(groups, queryText('group')) ? queryText('group') : 'all', keyword: queryText('keyword') } : {}),
}))
const draft = reactive({ ...filters.value })
watch(filters, (value) => Object.assign(draft, value))
const params = computed(() => ({
  role: role.value,
  page: pageNumber(route.query.page),
  status: filters.value.status || undefined,
  ...(admin.value ? { orderNo: filters.value.orderNo || undefined, institutionId: filters.value.institutionId || undefined, exception: filters.value.exception || undefined } : {}),
  ...(institution.value ? { keyword: filters.value.keyword || undefined, from: filters.value.from || undefined,
    to: filters.value.to || undefined, sort: filters.value.sort } : {}),
  ...(role.value === 'customer' ? { group: filters.value.group, keyword: filters.value.keyword || undefined } : {}),
}))
const orders = useRead(params, ({ role, ...query }, signal) => listOrders(role, query, signal))
const customerGroups = computed(() => groupCustomerOrders(orders.data.value?.items || []))
const customerSections = computed(() => [
  { key: 'tasks', title: '待处理与售后', description: '待支付、待确认和退款进度', items: customerGroups.value.tasks },
  { key: 'care', title: '照护中', description: '宠物正在机构寄养', items: customerGroups.value.care },
  { key: 'upcoming', title: '即将入住', description: '已经确认的后续安排', items: customerGroups.value.upcoming },
  { key: 'history', title: '历史预约', description: '已完成、已取消和已退款的记录', items: customerGroups.value.history },
].filter(section => section.items.length))
const now = ref(Date.now())
let clock
onMounted(() => { clock = setInterval(() => { now.value = Date.now() }, 60_000) })
onBeforeUnmount(() => clearInterval(clock))

const adminItems = computed(() => orders.data.value?.items || [])
const adminFiltered = computed(() => Boolean(filters.value.orderNo || filters.value.institutionId
  || filters.value.status || filters.value.exception))
const exceptionFilters = computed(() => [{ value: '', label: '全部订单' },
  ...Object.entries(exceptions).map(([value, label]) => ({ value, label }))])

function setException(value) {
  if (value === filters.value.exception) return
  router.push({ query: clean({
    orderNo: filters.value.orderNo, institutionId: filters.value.institutionId,
    status: filters.value.status, exception: value,
  }) })
}

function orderTask(order) {
  if (orderExceptions(order, now.value).length) return '处理异常'
  if (order.status === 'PENDING_CONFIRMATION') return '查看接单进度'
  if (order.status === 'REFUND_PENDING') return '查看退款进度'
  return '查看详情'
}

function orderDeadline(order) {
  if (order.status === 'AWAITING_PAYMENT' && order.payDeadlineAt) {
    return '付款截止 ' + formatTime(order.payDeadlineAt, order.timeZone)
  }
  if (order.status === 'PENDING_CONFIRMATION' && order.confirmationDeadlineAt) {
    return '接单截止 ' + formatTime(order.confirmationDeadlineAt, order.timeZone)
  }
  return ''
}

function petInitial(name) {
  return (name || '宠').trim().slice(0, 1)
}

const clean = (query) => Object.fromEntries(Object.entries(query).filter(([, value]) => value))
const toPage = (page) => ({ query: { ...clean(filters.value), page } })
const filtered = computed(() => !!(filters.value.status || filters.value.keyword || filters.value.from || filters.value.to
  || (filters.value.group && filters.value.group !== 'all')))
function taskFor(order) {
  if (order.status === 'PENDING_CONFIRMATION') return ['处理接单', '#order-actions']
  if (order.status === 'CONFIRMED' && order.checkIn === dateInZone(order.timeZone)) return ['登记入住', '#order-actions']
  if (order.status === 'CHECKED_IN') return order.checkOut <= dateInZone(order.timeZone)
    ? ['登记离店', '#order-actions'] : ['填写日报', '#health-records']
  if (order.status === 'REFUND_PENDING' && order.checkedInAt && !order.checkedOutAt) return ['填写日报', '#health-records']
  return ['查看详情', '']
}
function orderLocation(order) {
  return { name: 'institution-order', params: { id: order.id }, query: route.query, hash: taskFor(order)[1] }
}
watch(() => [orders.data.value, route.hash], async ([result, hash]) => {
  if (!result || !/^#order-row-\d+$/.test(hash)) return
  await nextTick()
  const id = hash.slice(1)
  const rows = [document.getElementById(id), document.getElementById(`${id}-mobile`)]
  const row = rows.find(element => element?.getClientRects().length)
  row?.scrollIntoView({ block: 'center' })
  row?.focus({ preventScroll: true })
}, { flush: 'post' })
function search() {
  const target = { query: clean(draft) }
  if (router.resolve(target).fullPath === route.fullPath) orders.reload()
  else router.push(target)
}
</script>

<template>
  <header class="page-heading" data-page-enter="shell">
    <div v-if="admin" class="admin-heading-copy">
      <h1>{{ route.meta.title }}</h1>
      <p>处理逾期与异常订单，核对平台全部预约的履约进度与金额。</p>
    </div>
    <h1 v-else>{{ route.meta.title }}</h1>
    <div v-if="admin" class="admin-head-actions">
      <span v-if="orders.data.value && !orders.pending.value" class="admin-total">
        <ClipboardList :size="14" aria-hidden="true" /> 共 {{ orders.data.value.total }} 笔
      </span>
      <button type="button" class="button button-quiet" :disabled="orders.pending.value" @click="orders.reload">
        <RefreshCw :size="15" :class="{ 'is-spinning': orders.pending.value }" aria-hidden="true" />
        {{ orders.pending.value ? '刷新中…' : '刷新' }}
      </button>
    </div>
    <RouterLink v-if="role === 'customer'" class="button button-primary" :to="{ name: 'institutions' }">查找寄养机构</RouterLink>
  </header>
  <nav v-if="role === 'customer'" class="actions work-form" aria-label="预约分组" data-page-enter="shell">
    <RouterLink v-for="(label, key) in groups" :key="key" class="button"
      :class="filters.group === key ? 'button-primary' : 'button-quiet'"
      :aria-current="filters.group === key ? 'true' : undefined"
      :to="{ name: 'customer-orders', query: { group: key === 'all' ? undefined : key, keyword: filters.keyword || undefined } }">{{ label }}</RouterLink>
  </nav>
  <template v-if="admin">
    <nav class="exception-tabs" data-page-enter="shell" aria-label="异常筛选">
      <button v-for="option in exceptionFilters" :key="option.value || 'all'" type="button" class="exception-tab"
        :class="{ 'is-active': filters.exception === option.value }" :aria-pressed="filters.exception === option.value"
        @click="setException(option.value)">{{ option.label }}</button>
    </nav>
    <form class="admin-filters" data-page-enter="shell" @submit.prevent="search">
      <label class="form-field">订单号<input v-model.trim="draft.orderNo" maxlength="64" /></label>
      <label class="form-field">机构 ID<input v-model.trim="draft.institutionId" inputmode="numeric" pattern="[1-9][0-9]*" maxlength="19" /></label>
      <label class="form-field">订单状态<select v-model="draft.status"><option value="">全部状态</option><option v-for="(label, value) in orderStatuses" :key="value" :value="value">{{ label }}</option></select></label>
      <label class="form-field">异常类别<select v-model="draft.exception"><option value="">全部订单</option><option v-for="(label, value) in exceptions" :key="value" :value="value">{{ label }}</option></select></label>
      <button type="submit" class="button button-primary">筛选订单</button>
      <RouterLink v-if="adminFiltered" class="button button-quiet" :to="{ name: 'admin-orders', query: {} }">清空筛选</RouterLink>
    </form>
  </template>
  <form v-else-if="institution" class="actions work-form" data-page-enter="shell" @submit.prevent="search">
    <label class="form-field">订单号、宠物或客户<input v-model.trim="draft.keyword" type="search" maxlength="80" /></label>
    <label class="form-field">订单状态<select v-model="draft.status"><option value="">全部状态</option><option v-for="(label, value) in orderStatuses" :key="value" :value="value">{{ label }}</option></select></label>
    <label class="form-field">寄养日期起<input v-model="draft.from" type="date" :max="draft.to || undefined" /></label>
    <label class="form-field">寄养日期止<input v-model="draft.to" type="date" :min="draft.from || undefined" /></label>
    <label class="form-field">排序<select v-model="draft.sort"><option value="PRIORITY">待办优先</option><option value="CHECK_IN">入住日期</option><option value="CREATED">最近创建</option></select></label>
    <button type="submit" class="button button-primary">筛选预约</button>
    <RouterLink class="button button-quiet" :to="{ name: 'institution-orders', query: {} }">清空筛选</RouterLink>
  </form>
  <form v-else class="actions work-form" data-page-enter="shell" @submit.prevent="search">
    <label class="form-field">订单号、宠物或机构<input v-model.trim="draft.keyword" type="search" maxlength="80" /></label>
    <label class="form-field">订单状态
    <select v-model="draft.status">
      <option value="">全部状态</option>
      <option v-for="(label, value) in orderStatuses" :key="value" :value="value">{{ label }}</option>
    </select>
    </label>
    <button type="submit" class="button button-quiet">筛选预约</button>
  </form>
  <template v-if="admin">
    <span hidden :data-page-enter-state="orders.pending.value ? 'pending' : orders.error.value ? 'settled' : 'ready'" />
    <section v-if="orders.pending.value" class="admin-skeletons" role="status" aria-busy="true" aria-label="正在读取平台订单">
      <p class="visually-hidden">正在读取…</p>
      <div v-for="n in 4" :key="n" class="order-skeleton" aria-hidden="true">
        <span class="skeleton-avatar" />
        <span class="skeleton-line" />
        <span class="skeleton-pill" />
      </div>
    </section>
    <section v-else-if="orders.error.value" class="admin-state" data-tone="error" role="alert">
      <span class="state-icon" aria-hidden="true"><ShieldAlert :size="20" /></span>
      <div class="state-copy">
        <h2>{{ orders.error.value.status === 403 ? '没有访问权限' : '订单列表读取失败' }}</h2>
        <p>{{ orders.error.value.message }}</p>
        <p v-if="orders.error.value.requestId" class="state-ref">请求编号 {{ orders.error.value.requestId }}</p>
      </div>
      <button type="button" class="button button-quiet" @click="orders.reload">重新加载</button>
    </section>
    <section v-else-if="!adminItems.length" class="admin-state" data-tone="empty" role="status">
      <span class="state-icon" aria-hidden="true"><ClipboardList :size="20" /></span>
      <div class="state-copy">
        <h2>{{ adminFiltered ? '没有匹配的订单' : '暂无平台订单' }}</h2>
        <p>{{ adminFiltered ? '当前筛选条件下没有订单，可以清空筛选后重试。' : '平台还没有产生预约订单。' }}</p>
      </div>
      <RouterLink v-if="adminFiltered" class="button button-quiet" :to="{ name: 'admin-orders', query: {} }">清空筛选</RouterLink>
      <button v-else type="button" class="button button-quiet" @click="orders.reload">刷新列表</button>
    </section>
    <template v-else>
      <ul class="admin-order-list plain-list" aria-label="平台订单">
        <li v-for="order in adminItems" :id="'order-row-' + order.id" :key="order.id" class="admin-order-card"
          :data-status="order.status" data-page-enter="row">
          <div class="order-card-head">
            <span class="order-avatar" aria-hidden="true">{{ petInitial(order.petName) }}</span>
            <div class="order-identity">
              <p class="order-institution">{{ order.institutionName || '机构 #' + order.institutionId }}</p>
              <p class="order-sub">{{ order.petName || '宠物' }} · {{ order.customerName || '客户 #' + order.customerAccountId }}</p>
            </div>
            <div class="order-badges">
              <OrderStatusBadge :status="order.status" />
              <span v-for="key in orderExceptions(order, now)" :key="key" class="exception-pill" :data-tone="key">{{ exceptions[key] }}</span>
            </div>
          </div>
          <dl class="order-facts">
            <div><dt>订单号</dt><dd class="tabular">{{ order.orderNo }}</dd></div>
            <div><dt>套餐</dt><dd>{{ order.serviceName }}</dd></div>
            <div><dt>寄养日期</dt><dd>{{ order.checkIn }} 至 {{ order.checkOut }} · {{ order.nights }} 晚</dd></div>
            <div><dt>订单金额</dt><dd class="money-value"><MoneyAmount :value="order.totalAmount" /></dd></div>
          </dl>
          <div class="order-card-foot">
            <p v-if="orderDeadline(order)" class="order-deadline">
              <Clock3 :size="14" aria-hidden="true" /> {{ orderDeadline(order) }}
            </p>
            <p v-else-if="order.createdAt" class="order-created">下单于 {{ formatTime(order.createdAt, order.timeZone) }}</p>
            <RouterLink class="order-open" :to="{ name: 'admin-order', params: { id: order.id }, query: route.query }">
              <span>{{ orderTask(order) }}</span>
              <ArrowRight :size="15" aria-hidden="true" />
            </RouterLink>
          </div>
        </li>
      </ul>
      <PageLinks v-if="orders.data.value" :result="orders.data.value" :to-page="toPage" />
    </template>
  </template>
  <ReadState v-else page-entrance :pending="orders.pending.value" :error="orders.error.value" @retry="orders.reload">
    <StatusBlock v-if="!orders.data.value?.items.length" :title="filtered ? '没有匹配的预约' : '暂无预约'">
      <RouterLink v-if="filtered" class="button button-quiet" :to="{ name: role + '-orders', query: {} }">清除筛选</RouterLink>
      <RouterLink v-else-if="role === 'customer'" class="button button-quiet" :to="{ name: 'institutions' }">查找机构</RouterLink>
    </StatusBlock>
    <template v-else-if="role === 'customer'">
      <section v-for="section in customerSections" :key="section.key" class="customer-order-section">
        <div class="customer-section-heading">
          <div>
            <h2>{{ section.title }}</h2>
            <p>{{ section.description }}</p>
          </div>
          <span>{{ section.items.length }} 笔</span>
        </div>
        <CustomerOrderCard v-for="order in section.items" :key="order.id" :order="order" :query="route.query" data-page-enter="row" />
      </section>
    </template>
    <template v-else-if="institution">
      <div class="table-wrap institution-table">
        <table aria-label="机构预约">
          <thead><tr><th scope="col">宠物 / 客户</th><th scope="col">套餐 / 订单号</th><th scope="col">寄养日期</th><th scope="col">状态</th><th scope="col">{{ staffView ? '支付状态' : '金额' }}</th><th scope="col">操作</th></tr></thead>
          <tbody>
            <tr v-for="order in orders.data.value.items" :id="'order-row-' + order.id" :key="order.id" tabindex="-1" class="institution-order-row" data-page-enter="row">
              <th scope="row">{{ order.petName || '宠物' }}<small>{{ customerLabel(order) }}</small></th>
              <td>{{ order.serviceName }}<small>{{ order.orderNo }}</small></td>
              <td>{{ order.checkIn }} 至 {{ order.checkOut }}<small>{{ order.nights }} 晚</small></td>
              <td><OrderStatusBadge :status="order.status" /><small v-if="order.status === 'PENDING_CONFIRMATION' && order.confirmationDeadlineAt">{{ formatTime(order.confirmationDeadlineAt, order.timeZone) }} 截止</small></td>
              <td><span v-if="staffView">{{ operationalPaymentStatus(order) }}</span><MoneyAmount v-else :value="order.totalAmount" /></td>
              <td><RouterLink :to="orderLocation(order)">{{ taskFor(order)[0] }}</RouterLink></td>
            </tr>
          </tbody>
        </table>
      </div>
      <ul class="plain-list institution-mobile" aria-label="机构预约">
        <li v-for="order in orders.data.value.items" :id="`order-row-${order.id}-mobile`" :key="order.id" tabindex="-1" class="institution-order-row" data-page-enter="row">
          <div class="institution-card-head"><strong>{{ order.petName || '宠物' }}</strong><OrderStatusBadge :status="order.status" />
            <RouterLink :to="orderLocation(order)">{{ taskFor(order)[0] }}</RouterLink></div>
          <p>{{ customerLabel(order) }} · {{ order.serviceName }} <small>{{ order.orderNo }}</small></p>
          <div class="institution-card-meta"><span>{{ order.checkIn }} 至 {{ order.checkOut }} · {{ order.nights }} 晚</span>
            <span v-if="staffView">{{ operationalPaymentStatus(order) }}</span><MoneyAmount v-else :value="order.totalAmount" /></div>
          <small v-if="order.status === 'PENDING_CONFIRMATION' && order.confirmationDeadlineAt">接单截止 {{ formatTime(order.confirmationDeadlineAt, order.timeZone) }}</small>
        </li>
      </ul>
    </template>
    <PageLinks v-if="orders.data.value" :result="orders.data.value" :to-page="toPage" />
  </ReadState>
</template>

<style scoped>
.institution-table { margin-block: 1.2rem; }
.institution-table table { width: 100%; }
.institution-table thead { background: var(--tint); }
.institution-mobile { display: none; }
.institution-order-row small { display: block; color: var(--muted); overflow-wrap: anywhere; margin-top: .2rem; }
.institution-order-row a { color: var(--accent); font-weight: 650; }
@media (max-width: 1000px) {
  .institution-table { display: none; }
  .institution-mobile { display: grid; gap: .6rem; padding: 0; margin-block: 1.2rem; }
  .institution-order-row { background: var(--surface); border: 1px solid var(--line); border-radius: var(--radius); padding: .8rem; }
  .institution-card-head, .institution-card-meta { display: flex; align-items: center; flex-wrap: wrap; gap: .45rem .6rem; }
  .institution-card-head a, .institution-card-meta > :last-child { margin-inline-start: auto; }
  .institution-card-head a { min-height: 2.75rem; display: inline-flex; align-items: center; }
  .institution-card-meta { font-size: .88rem; }
}
.customer-order-section + .customer-order-section {
  margin-top: 2rem;
}

.customer-section-heading {
  display: flex;
  align-items: end;
  justify-content: space-between;
  gap: 1rem;
  margin-bottom: .75rem;
}

.customer-section-heading h2 {
  font-size: 1.16rem;
}

.customer-section-heading p {
  margin-top: .15rem;
  font-size: .84rem;
}

.customer-section-heading > span {
  color: var(--muted);
  font-size: .8rem;
  font-variant-numeric: tabular-nums;
}

/* —— 平台订单 —— */
.visually-hidden { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); white-space: nowrap; }
.tabular { font-variant-numeric: tabular-nums; }
.is-spinning { animation: platform-order-spin .9s linear infinite; }
@keyframes platform-order-spin { to { rotate: 360deg; } }

.admin-heading-copy p { margin-top: .35rem; color: var(--muted); font-size: .95rem; }
.admin-head-actions { display: flex; align-items: center; flex-wrap: wrap; gap: .55rem; }
.admin-head-actions .button { gap: .4rem; }
.admin-total {
  display: inline-flex;
  align-items: center;
  gap: .35rem;
  padding: .32rem .7rem;
  border-radius: 999px;
  background: var(--tint);
  color: var(--muted);
  font-size: .82rem;
  font-weight: 650;
  font-variant-numeric: tabular-nums;
}

.exception-tabs { display: flex; flex-wrap: wrap; gap: .4rem; margin-top: 1.15rem; }
.exception-tab {
  min-height: 36px;
  padding: .3rem .85rem;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: var(--surface);
  color: var(--muted);
  font-size: .86rem;
  font-weight: 650;
  cursor: pointer;
  transition: background-color .16s ease, border-color .16s ease, color .16s ease;
}
.exception-tab:hover { border-color: var(--accent); color: var(--ink); }
.exception-tab.is-active { background: var(--accent); border-color: var(--accent); color: #fff; }

.admin-filters {
  display: flex;
  flex-wrap: wrap;
  align-items: end;
  gap: .6rem;
  margin-top: .9rem;
  padding: .75rem .85rem;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--surface);
}
.admin-filters .form-field { flex: 1 1 11rem; min-width: 9rem; }
.admin-filters .button { flex: none; }

.admin-skeletons { display: grid; gap: .7rem; margin-top: 1.2rem; }
.order-skeleton {
  display: flex;
  align-items: center;
  gap: 1rem;
  padding: 1.05rem 1.1rem;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--surface);
}
.skeleton-avatar { width: 2.5rem; height: 2.5rem; border-radius: 50%; background: var(--tint); }
.skeleton-line { flex: 1; height: .9rem; border-radius: 6px; background: var(--tint); }
.skeleton-pill { width: 5rem; height: 1.5rem; border-radius: 999px; background: var(--tint); }

.admin-state {
  display: flex;
  align-items: center;
  gap: .9rem;
  flex-wrap: wrap;
  margin-top: 1.2rem;
  padding: 1.1rem 1.2rem;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--surface);
}
.admin-state .state-icon { display: grid; flex: none; place-items: center; width: 42px; height: 42px; border-radius: 12px; background: var(--tint); color: var(--muted); }
.admin-state[data-tone="error"] .state-icon { background: var(--error-soft); color: var(--error); }
.admin-state .state-copy { flex: 1; min-width: 0; }
.admin-state h2 { margin: 0; font-size: 1.02rem; }
.admin-state p { margin-top: .2rem; color: var(--muted); font-size: .88rem; overflow-wrap: anywhere; }
.state-ref { font-variant-numeric: tabular-nums; }

.admin-order-list { display: grid; gap: .7rem; margin-top: 1.2rem; }
.admin-order-card {
  display: grid;
  gap: .75rem;
  padding: 1rem 1.05rem;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--surface);
  transition: border-color .18s ease, box-shadow .18s ease;
}
.admin-order-card:hover { border-color: rgb(56 81 57 / .32); }
.order-card-head { display: flex; align-items: center; gap: .75rem; flex-wrap: wrap; }
.order-avatar {
  display: grid;
  flex: none;
  place-items: center;
  width: 2.5rem;
  height: 2.5rem;
  border-radius: 50%;
  background: var(--accent-soft);
  color: var(--accent);
  font-weight: 750;
}
.order-identity { flex: 1; min-width: 0; }
.order-institution { margin: 0; color: var(--ink); font-size: 1rem; font-weight: 700; overflow-wrap: anywhere; }
.order-sub { margin: .15rem 0 0; color: var(--muted); font-size: .84rem; overflow-wrap: anywhere; }
.order-badges { display: flex; align-items: center; flex-wrap: wrap; gap: .4rem; }
.exception-pill {
  padding: .16rem .5rem;
  border-radius: 999px;
  background: #fbeed6;
  color: #71420d;
  font-size: .76rem;
  font-weight: 650;
  white-space: nowrap;
}
.exception-pill[data-tone="CHECK_OUT_OVERDUE"] { background: var(--error-soft); color: var(--error); }

.order-facts { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(10rem, 100%), 1fr)); gap: .7rem 1rem; margin: 0; }
.order-facts dt { color: var(--muted); font-size: .76rem; }
.order-facts dd { margin: .12rem 0 0; color: var(--ink); font-size: .9rem; overflow-wrap: anywhere; }

.order-card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: .75rem;
  padding-top: .7rem;
  border-top: 1px dashed var(--line);
}
.order-deadline, .order-created {
  display: inline-flex;
  align-items: center;
  gap: .35rem;
  margin: 0;
  color: var(--muted);
  font-size: .82rem;
  font-variant-numeric: tabular-nums;
}
.order-deadline { color: #71420d; }
.order-open {
  display: inline-flex;
  align-items: center;
  gap: .3rem;
  min-height: 38px;
  padding: .35rem .8rem;
  border: 1px solid var(--line);
  border-radius: 999px;
  color: var(--accent);
  font-size: .85rem;
  font-weight: 650;
  text-decoration: none;
  transition: background-color .16s ease, border-color .16s ease;
}
.order-open:hover { background: var(--accent-soft); border-color: var(--accent); }

@media (max-width: 46rem) {
  .order-card-head { align-items: flex-start; }
  .order-badges { width: 100%; }
  .admin-filters .form-field { flex-basis: 100%; }
  .admin-filters .button { width: 100%; }
  .order-open { margin-inline-start: auto; }
}
@media (prefers-reduced-motion: no-preference) {
  .order-skeleton { animation: platform-order-pulse 1.6s ease-in-out infinite; }
  .order-skeleton:nth-child(2) { animation-delay: .1s; }
  .order-skeleton:nth-child(3) { animation-delay: .2s; }
  .order-skeleton:nth-child(4) { animation-delay: .3s; }
}
@keyframes platform-order-pulse { 50% { opacity: .62; } }
@media (prefers-reduced-motion: reduce) {
  .is-spinning { animation: none; }
  .exception-tab, .order-open, .admin-order-card { transition: none; }
}
</style>
