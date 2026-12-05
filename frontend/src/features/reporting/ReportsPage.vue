<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, defineAsyncComponent, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { formatTime } from '@/shared/lib/fields'
import { ApiError } from '@/shared/api/api-error'
import { privateObjectUrl, releasePrivateObjectUrl } from '@/shared/media/download'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { orderStatuses } from '@/features/orders/status'
import { exportOrders, getReport } from './api'
import { reportFilename, reportMetrics } from './metrics'

const ReportChart = defineAsyncComponent(() => import('./ReportChart.vue'))
const route = useRoute()
const router = useRouter()
const mode = computed(() => route.meta.reportMode)
const filters = computed(() => ({
  mode: mode.value, from: typeof route.query.from === 'string' ? route.query.from : '', to: typeof route.query.to === 'string' ? route.query.to : '',
}))
const range = reactive({ from: '', to: '' })
const editingRange = ref(false)
const response = useRead(filters, ({ mode, from, to }, signal) => getReport(mode, { from: from || undefined, to: to || undefined }, signal),
  { keepDataOnReload: true, keepDataOnChange: true })
const report = computed(() => {
  if (response.dataSource.value?.mode !== mode.value) return null
  return mode.value === 'institution' ? response.data.value : response.data.value?.report
})
const staleRange = computed(() => !!report.value && response.dataSource.value !== filters.value)
const overview = computed(() => mode.value === 'institutionDashboard' ? response.data.value?.workload : null)
const monetary = ref(false)
const formError = ref('')
const download = useWrite()
const params = [
  ['checkIns', '今日入住'], ['checkOuts', '今日离店'],
  ['awaitingConfirmation', '待确认预约', 'institution-orders', { status: 'PENDING_CONFIRMATION' }],
  ['awaitingPayment', '待支付预约', 'institution-orders', { status: 'AWAITING_PAYMENT' }],
]
const metrics = reportMetrics.filter(([key]) => key !== 'topupAmount')
watch(filters, ({ from, to }) => {
  Object.assign(range, { from, to })
  editingRange.value = false
  formError.value = ''
}, { immediate: true })
watch(report, (value) => {
  if (value && !editingRange.value) Object.assign(range, { from: value.from, to: value.to })
})
function reportTone(key, value) {
  if (key === 'refundedAmount' || (key === 'netAmount' && String(value).startsWith('-'))) return 'out'
  return Number(value) === 0 ? 'neutral' : 'in'
}

function apply() {
  const { from, to } = range
  const days = (Date.parse(to) - Date.parse(from)) / 86400000 + 1
  formError.value = !Number.isFinite(days) || days < 1 || days > 366 ? '请选择有效的起止日期，最多 366 个自然日。' : ''
  if (formError.value) return
  if (from === filters.value.from && to === filters.value.to) response.reload()
  else router.push({ query: { from, to } })
}

function csv() {
  if (!report.value || staleRange.value || response.pending.value) return
  const { from, to } = report.value
  return download.run(async (signal) => {
    const { blob, headers } = await exportOrders({ from, to }, signal)
    if (!blob.type.startsWith('text/csv')) throw new ApiError('INVALID_CSV', '服务未返回 CSV 文件。')
    const url = privateObjectUrl(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = reportFilename(headers.get('content-disposition'), from, to)
    link.click()
    setTimeout(() => releasePrivateObjectUrl(url), 30000)
  })
}
</script>

<template>
  <header class="page-heading">
    <h1>{{ route.meta.title }}</h1>
    <div class="actions">
      <RouterLink v-if="mode === 'institutionDashboard'" class="button button-quiet" :to="{ name: 'institution-reports', query: route.query }">订单报表</RouterLink>
      <RouterLink class="button button-quiet" :to="{ name: 'institution-wallet' }">机构钱包</RouterLink>
    </div>
  </header>
  <form class="actions work-form report-filters" @input="editingRange = true" @submit.prevent="apply">
    <label class="form-field">开始日期<input v-model="range.from" type="date" required /></label>
    <label class="form-field">结束日期<input v-model="range.to" type="date" required /></label>
    <button type="submit" class="button button-primary">查看区间</button>
    <RouterLink v-if="filters.from || filters.to" class="button button-quiet" :to="{ query: {} }">最近 7 日</RouterLink>
  </form>
  <p v-if="formError" class="field-error" role="alert">{{ formError }}</p>
  <ReadState v-if="!report" :pending="response.pending.value" :error="response.error.value" @retry="response.reload" />
  <template v-else>
      <p v-if="response.pending.value" role="status">正在更新报表，暂显示上次统计。</p>
      <div v-if="response.error.value" class="actions work-form">
        <p role="status">报表更新失败，仍显示上次成功读取的数据。</p>
        <button type="button" class="button button-quiet" @click="response.reload">重试报表</button>
      </div>
      <section v-if="overview" class="work-section">
        <h2>今日工作量 · {{ response.data.value.today }}</h2>
        <dl class="metric-grid">
          <div v-for="[key, label, name, query] in params" :key="key">
            <dt><RouterLink v-if="name" :to="{ name, query }">{{ label }}</RouterLink><template v-else>{{ label }}</template></dt>
            <dd>{{ overview[key] }}</dd>
          </div>
        </dl>
      </section>
      <section v-if="mode === 'institutionDashboard'" class="work-section">
        <h2>待办订单</h2>
        <p v-if="!response.data.value.nextOrders.length">暂无待办订单。</p>
        <ul v-else class="plain-list records">
          <li v-for="item in response.data.value.nextOrders" :key="item.id" class="page-heading">
            <div><RouterLink :to="{ name: 'institution-order', params: { id: item.id } }">{{ item.serviceName }} · {{ item.orderNo }}</RouterLink><p>{{ item.checkIn }} 至 {{ item.checkOut }}</p></div>
            <span class="order-status">{{ orderStatuses[item.status] }}</span>
          </li>
        </ul>
      </section>
      <section class="work-section">
        <div class="page-heading">
          <div><h2>订单与模拟账务</h2><p>{{ report.from }} 至 {{ report.to }}（含首尾） · {{ report.timeZone }}</p></div>
          <button v-if="mode === 'institution'" type="button" class="button button-quiet"
            :disabled="staleRange || response.pending.value || download.pending.value" @click="csv">下载 CSV</button>
        </div>
        <p>生成于 {{ formatTime(report.generatedAt, report.timeZone) }} · {{ report.currency }} · 模拟钱包</p>
        <WriteState :error="download.error.value" />
        <dl class="metric-grid">
          <div v-for="[key, label, money] in metrics" :key="key"><dt>{{ label }}</dt><dd><MoneyAmount v-if="money" :value="report.totals[key]" :tone="reportTone(key, report.totals[key])" /><template v-else>{{ report.totals[key] }}</template></dd></div>
        </dl>
        <div class="actions report-chart-controls" aria-label="图表指标">
          <button class="button button-quiet" type="button" :aria-pressed="!monetary" @click="monetary = false">订单趋势</button>
          <button class="button button-quiet" type="button" :aria-pressed="monetary" @click="monetary = true">模拟账务趋势</button>
        </div>
        <ReportChart :days="report.days" :monetary="monetary" />
        <div class="table-wrap" tabindex="0" aria-label="每日统计表">
          <table><caption>按自然日统计</caption><thead><tr><th scope="col">日期</th><th v-for="[key, label] in metrics" :key="key" scope="col">{{ label }}</th></tr></thead>
            <tbody><tr v-for="day in report.days" :key="day.date"><th scope="row">{{ day.date }}</th><td v-for="[key, , money] in metrics" :key="key"><MoneyAmount v-if="money" :value="day.metrics[key]" :tone="reportTone(key, day.metrics[key])" /><template v-else>{{ day.metrics[key] }}</template></td></tr></tbody>
          </table>
        </div>
      </section>
  </template>
</template>
