<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, nextTick, reactive, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead } from '@/shared/composables/request'
import { dateInZone, formatTime, pageNumber } from '@/shared/lib/fields'
import PageLinks from '@/shared/ui/PageLinks.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { listOrders } from './api'
import CustomerOrderCard from './CustomerOrderCard.vue'
import OrderStatusBadge from './OrderStatusBadge.vue'
import { groupCustomerOrders } from './customer-order-presentation'
import { orderStatuses } from './status'
import { exceptions } from './exceptions'

const route = useRoute()
const router = useRouter()
const role = computed(() => route.meta.orderRole)
const admin = computed(() => role.value === 'admin')
const institution = computed(() => role.value === 'institution')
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
    <h1>{{ route.meta.title }}</h1>
    <RouterLink v-if="role === 'customer'" class="button button-primary" :to="{ name: 'institutions' }">查找寄养机构</RouterLink>
  </header>
  <nav v-if="role === 'customer'" class="actions work-form" aria-label="预约分组" data-page-enter="shell">
    <RouterLink v-for="(label, key) in groups" :key="key" class="button"
      :class="filters.group === key ? 'button-primary' : 'button-quiet'"
      :aria-current="filters.group === key ? 'true' : undefined"
      :to="{ name: 'customer-orders', query: { group: key === 'all' ? undefined : key, keyword: filters.keyword || undefined } }">{{ label }}</RouterLink>
  </nav>
  <form v-if="admin" class="actions work-form" data-page-enter="shell" @submit.prevent="search">
    <label class="form-field">订单号<input v-model.trim="draft.orderNo" maxlength="64" /></label>
    <label class="form-field">机构 ID<input v-model.trim="draft.institutionId" inputmode="numeric" pattern="[1-9][0-9]*" maxlength="19" /></label>
    <label class="form-field">订单状态<select v-model="draft.status"><option value="">全部状态</option><option v-for="(label, value) in orderStatuses" :key="value" :value="value">{{ label }}</option></select></label>
    <label class="form-field">异常类别<select v-model="draft.exception"><option value="">全部订单</option><option v-for="(label, value) in exceptions" :key="value" :value="value">{{ label }}</option></select></label>
    <button type="submit" class="button button-primary">筛选订单</button>
  </form>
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
  <ReadState page-entrance :pending="orders.pending.value" :error="orders.error.value" @retry="orders.reload">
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
          <thead><tr><th scope="col">宠物 / 客户</th><th scope="col">套餐 / 订单号</th><th scope="col">寄养日期</th><th scope="col">状态</th><th scope="col">金额</th><th scope="col">操作</th></tr></thead>
          <tbody>
            <tr v-for="order in orders.data.value.items" :id="'order-row-' + order.id" :key="order.id" tabindex="-1" class="institution-order-row" data-page-enter="row">
              <th scope="row">{{ order.petName || '宠物' }}<small>{{ order.customerName || '客户 #' + order.customerAccountId }}</small></th>
              <td>{{ order.serviceName }}<small>{{ order.orderNo }}</small></td>
              <td>{{ order.checkIn }} 至 {{ order.checkOut }}<small>{{ order.nights }} 晚</small></td>
              <td><OrderStatusBadge :status="order.status" /><small v-if="order.status === 'PENDING_CONFIRMATION' && order.confirmationDeadlineAt">{{ formatTime(order.confirmationDeadlineAt, order.timeZone) }} 截止</small></td>
              <td><MoneyAmount :value="order.totalAmount" /></td>
              <td><RouterLink :to="orderLocation(order)">{{ taskFor(order)[0] }}</RouterLink></td>
            </tr>
          </tbody>
        </table>
      </div>
      <ul class="plain-list institution-mobile" aria-label="机构预约">
        <li v-for="order in orders.data.value.items" :id="`order-row-${order.id}-mobile`" :key="order.id" tabindex="-1" class="institution-order-row" data-page-enter="row">
          <div class="institution-card-head"><strong>{{ order.petName || '宠物' }}</strong><OrderStatusBadge :status="order.status" />
            <RouterLink :to="orderLocation(order)">{{ taskFor(order)[0] }}</RouterLink></div>
          <p>{{ order.customerName || '客户 #' + order.customerAccountId }} · {{ order.serviceName }} <small>{{ order.orderNo }}</small></p>
          <div class="institution-card-meta"><span>{{ order.checkIn }} 至 {{ order.checkOut }} · {{ order.nights }} 晚</span>
            <MoneyAmount :value="order.totalAmount" /></div>
          <small v-if="order.status === 'PENDING_CONFIRMATION' && order.confirmationDeadlineAt">接单截止 {{ formatTime(order.confirmationDeadlineAt, order.timeZone) }}</small>
        </li>
      </ul>
    </template>
    <ul v-else class="records plain-list">
      <li v-for="order in orders.data.value.items" :key="order.id" data-page-enter="row">
        <div class="page-heading">
          <div>
            <RouterLink :to="{ name: role + '-order', params: { id: order.id }, query: route.query }">{{ order.serviceName }}</RouterLink>
            <p>{{ order.checkIn }} 至 {{ order.checkOut }} · {{ order.nights }} 晚</p><p>{{ order.orderNo }}</p>
          </div>
          <div><span class="order-status">{{ orderStatuses[order.status] }}</span><p class="money-value"><MoneyAmount :value="order.totalAmount" /></p></div>
        </div>
      </li>
    </ul>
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
</style>
