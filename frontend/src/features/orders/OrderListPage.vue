<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, reactive, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead } from '@/shared/composables/request'
import { pageNumber } from '@/shared/lib/fields'
import PageLinks from '@/shared/ui/PageLinks.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { listOrders } from './api'
import CustomerOrderCard from './CustomerOrderCard.vue'
import { groupCustomerOrders } from './customer-order-presentation'
import { orderStatuses } from './status'
import { exceptions } from './exceptions'

const route = useRoute()
const router = useRouter()
const role = computed(() => route.meta.orderRole)
const admin = computed(() => role.value === 'admin')
const filters = computed(() => ({
  orderNo: typeof route.query.orderNo === 'string' ? route.query.orderNo : '',
  institutionId: typeof route.query.institutionId === 'string' ? route.query.institutionId : '',
  exception: Object.hasOwn(exceptions, route.query.exception) ? route.query.exception : '',
  status: Object.hasOwn(orderStatuses, route.query.status) ? route.query.status : '',
}))
const draft = reactive({ ...filters.value })
watch(filters, (value) => Object.assign(draft, value))
const params = computed(() => ({
  role: role.value,
  page: pageNumber(route.query.page),
  status: filters.value.status || undefined,
  ...(admin.value ? { orderNo: filters.value.orderNo || undefined, institutionId: filters.value.institutionId || undefined, exception: filters.value.exception || undefined } : {}),
}))
const orders = useRead(params, ({ role, ...query }, signal) => listOrders(role, query, signal))
const customerGroups = computed(() => groupCustomerOrders(orders.data.value?.items || []))
const customerSections = computed(() => [
  { key: 'tasks', title: '需要我处理', description: '待支付、待确认和退款进度', items: customerGroups.value.tasks },
  { key: 'care', title: '照护中', description: '宠物正在机构寄养', items: customerGroups.value.care },
  { key: 'upcoming', title: '即将入住', description: '已经确认的后续安排', items: customerGroups.value.upcoming },
  { key: 'history', title: '历史预约', description: '已完成、已取消和已退款的记录', items: customerGroups.value.history },
].filter(section => section.items.length))
const clean = (query) => Object.fromEntries(Object.entries(query).filter(([, value]) => value))
const toPage = (page) => ({ query: { ...(admin.value ? clean(filters.value) : { status: params.value.status }), page } })
function search() {
  const target = { query: clean(draft) }
  if (router.resolve(target).fullPath === route.fullPath) orders.reload()
  else router.push(target)
}
</script>

<template>
  <header class="page-heading">
    <h1>{{ route.meta.title }}</h1>
    <RouterLink v-if="role === 'customer'" class="button button-primary" :to="{ name: 'institutions' }">查找寄养机构</RouterLink>
  </header>
  <form v-if="admin" class="actions work-form" @submit.prevent="search">
    <label class="form-field">订单号<input v-model.trim="draft.orderNo" maxlength="64" /></label>
    <label class="form-field">机构 ID<input v-model.trim="draft.institutionId" inputmode="numeric" pattern="[1-9][0-9]*" maxlength="19" /></label>
    <label class="form-field">订单状态<select v-model="draft.status"><option value="">全部状态</option><option v-for="(label, value) in orderStatuses" :key="value" :value="value">{{ label }}</option></select></label>
    <label class="form-field">异常类别<select v-model="draft.exception"><option value="">全部订单</option><option v-for="(label, value) in exceptions" :key="value" :value="value">{{ label }}</option></select></label>
    <button type="submit" class="button button-primary">筛选订单</button>
  </form>
  <label v-else class="form-field compact-field">订单状态
    <select :value="params.status" @change="router.push({ query: { status: $event.target.value || undefined } })">
      <option value="">全部状态</option>
      <option v-for="(label, value) in orderStatuses" :key="value" :value="value">{{ label }}</option>
    </select>
  </label>
  <ReadState :pending="orders.pending.value" :error="orders.error.value" @retry="orders.reload">
    <StatusBlock v-if="!orders.data.value?.items.length" title="暂无预约" />
    <template v-else-if="role === 'customer'">
      <section v-for="section in customerSections" :key="section.key" class="customer-order-section">
        <div class="customer-section-heading">
          <div>
            <h2>{{ section.title }}</h2>
            <p>{{ section.description }}</p>
          </div>
          <span>{{ section.items.length }} 笔</span>
        </div>
        <CustomerOrderCard v-for="order in section.items" :key="order.id" :order="order" />
      </section>
    </template>
    <ul v-else class="records plain-list">
      <li v-for="order in orders.data.value.items" :key="order.id">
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
