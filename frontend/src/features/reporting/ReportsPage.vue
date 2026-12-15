<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, defineAsyncComponent, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { formatTime, dateInZone } from '@/shared/lib/fields'
import { ArrowDownLeft, ArrowUpRight, CalendarDays, ChartNoAxesCombined, Clock3, Download, Search, Wallet, X } from 'lucide-vue-next'
import ReportSummary from './ReportSummary.vue'
import AccountLines from '../wallet/AccountLines.vue'
import '../wallet/institution-books.css'
import './institution-report.css'
import { ApiError } from '@/shared/api/api-error'
import { privateObjectUrl, releasePrivateObjectUrl } from '@/shared/media/download'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { exportOrders, getReport } from './api'
import { reportFilename, reportMetrics } from './metrics'

const ReportChart = defineAsyncComponent(() => import('./ReportChart.vue'))
const route = useRoute()
const router = useRouter()
const filters = computed(() => ({
  from: typeof route.query.from === 'string' ? route.query.from : '', to: typeof route.query.to === 'string' ? route.query.to : '',
}))
const range = reactive({ from: '', to: '' })
const editingRange = ref(false)
const response = useRead(filters, ({ from, to }, signal) => getReport({ from: from || undefined, to: to || undefined }, signal),
  { keepDataOnReload: true, keepDataOnChange: true })
const report = response.data
const staleRange = computed(() => !!report.value && response.dataSource.value !== filters.value)
const monetary = ref(false)
const formError = ref('')
const download = useWrite()
const metrics = reportMetrics.filter(([key]) => key !== 'topupAmount')
const term = ref('')
const visibleDays = computed(() => {
  const query = term.value.trim().replaceAll('/', '-')
  return report.value.days.filter(day => day.date.includes(query))
})
const hasActivity = computed(() => metrics.slice(0, 4).some(([key]) => Number(report.value.totals[key]) > 0))
const edited = computed(() => range.from !== report.value?.from || range.to !== report.value?.to)
const presets = computed(() => {
  const to = dateInZone(report.value?.timeZone || 'Asia/Shanghai')
  return [7, 30, 90].map(days => ({
    days, to, from: new Date(Date.parse(to) - (days - 1) * 86400000).toISOString().slice(0, 10),
  }))
})
function selectPeriod({ from, to }) {
  Object.assign(range, { from, to })
  apply()
}
watch(filters, ({ from, to }) => {
  term.value = ''
  download.notice.value = ''
  download.error.value = null
  Object.assign(range, { from, to })
  editingRange.value = false
  formError.value = ''
}, { immediate: true })
watch(report, (value) => {
  if (value && !editingRange.value) Object.assign(range, { from: value.from, to: value.to })
})
function reportTone(key, value) {
  if (Number(value) === 0) return 'neutral'
  return key === 'refundedAmount' || String(value).startsWith('-') ? 'out' : 'in'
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
  }, '已开始下载 ' + from + ' 至 ' + to + ' 的报表。')
}
</script>

<template>
  <div class="books order-report">
    <header class="book-heading" data-page-enter="shell">
      <div>
        <h1>{{ route.meta.title }}</h1>
        <p v-if="report" class="book-meta"><Clock3 :size="14" aria-hidden="true" />生成于 {{ formatTime(report.generatedAt, report.timeZone) }} · {{ report.timeZone }}</p>
      </div>
      <div class="book-actions">
        <RouterLink class="button button-quiet" :to="{ name: 'institution-wallet' }"><Wallet :size="16" />机构钱包</RouterLink>
        <button type="button" class="button button-primary" :disabled="!report || staleRange || edited || response.pending.value || download.pending.value" @click="csv">
          <Download :size="16" />{{ download.pending.value ? '正在导出…' : '下载 CSV' }}
        </button>
      </div>
    </header>
    <form class="book-filters book-panel" data-page-enter="shell" @input="editingRange = true; formError = ''" @submit.prevent="apply">
      <div class="book-switch" role="group" aria-label="快捷区间">
        <button v-for="preset in presets" :key="preset.days" type="button"
          :aria-pressed="range.from === preset.from && range.to === preset.to" @click="selectPeriod(preset)">近 {{ preset.days }} 日</button>
      </div>
      <div class="book-range">
        <input v-model="range.from" aria-label="开始日期" type="date" required min="1000-01-01" max="9998-12-31" />
        <span>至</span>
        <input v-model="range.to" aria-label="结束日期" type="date" required min="1000-01-01" max="9998-12-31" />
      </div>
      <button type="submit" class="button button-primary"><Search :size="16" />查看区间</button>
      <p v-if="formError" class="field-error" role="alert">{{ formError }}</p>
      <p v-else-if="report && edited && !response.pending.value && !response.error.value" class="book-meta">日期已修改，查看区间后可下载报表。</p>
    </form>
    <span hidden :data-page-enter-state="report ? 'ready' : response.pending.value ? 'pending' : 'settled'" />
    <div v-if="!report && response.pending.value" class="report-skeleton" role="status" aria-label="正在读取订单报表">
      <div v-for="n in 5" :key="n" class="book-panel" />
    </div>
    <ReadState v-else-if="!report" :error="response.error.value" @retry="response.reload" />
    <template v-else>
      <WriteState :error="download.error.value" :notice="download.notice.value" />
      <div v-if="response.pending.value || response.error.value" class="book-feedback" role="status">
        {{ response.error.value ? '更新失败' : '正在更新' }}，暂显示 {{ report.from }} 至 {{ report.to }} 的统计。
        <button v-if="response.error.value" type="button" class="button button-quiet" @click="response.reload">重试报表</button>
      </div>
      <ReportSummary :report="report" />
      <div class="report-insights">
        <section class="book-panel report-plot" data-page-enter="body">
          <div class="book-heading">
            <h2>每日趋势</h2>
            <div class="book-switch" role="group" aria-label="图表指标">
              <button type="button" :aria-pressed="!monetary" @click="monetary = false">订单趋势</button>
              <button type="button" :aria-pressed="monetary" @click="monetary = true">模拟账务趋势</button>
            </div>
          </div>
          <div v-if="!hasActivity" class="book-empty" role="status">
            <ChartNoAxesCombined :size="30" />
            <strong>这段时间暂无订单或账务变动</strong>
            <p>更换日期区间，查看其他时间的记录。</p>
            <button v-if="report.from !== presets[2].from || report.to !== presets[2].to" class="button button-quiet" type="button" @click="selectPeriod(presets[2])">查看近 90 日</button>
          </div>
          <ReportChart v-else :days="report.days" :monetary="monetary" />
        </section>
        <section class="book-feature report-amounts" data-page-enter="body">
          <AccountLines />
          <h2><Wallet :size="19" />模拟账务<span>{{ report.currency }}</span></h2>
          <dl>
            <div class="report-net"><dt>净额</dt><dd><MoneyAmount :value="report.totals.netAmount" /></dd></div>
            <div><dt><ArrowDownLeft :size="16" />支付额</dt><dd><MoneyAmount :value="report.totals.paidAmount" /></dd></div>
            <div><dt><ArrowUpRight :size="16" />退款额</dt><dd><MoneyAmount :value="report.totals.refundedAmount" /></dd></div>
          </dl>
          <p>支付额减退款额，未扣除平台抽成。</p>
        </section>
      </div>
      <section class="book-panel report-detail" data-page-enter="body">
        <div class="book-heading">
          <div>
            <h2>每日明细</h2>
            <p class="book-meta"><CalendarDays :size="14" />{{ report.from }} 至 {{ report.to }} · 共 {{ visibleDays.length }} 天</p>
          </div>
          <div class="book-search">
            <Search :size="16" />
            <input v-model="term" type="search" aria-label="搜索明细日期" placeholder="搜索日期，如 12-09" />
            <button v-if="term" type="button" aria-label="清空日期搜索" @click="term = ''"><X :size="15" /></button>
          </div>
        </div>
        <div v-if="!visibleDays.length" class="book-empty" role="status">
          <CalendarDays :size="28" /><strong>当前区间没有匹配的日期</strong>
          <button class="button button-quiet" type="button" @click="term = ''">显示全部日期</button>
        </div>
        <div v-else class="report-scroll" tabindex="0" aria-label="每日统计表">
          <table aria-label="按自然日统计">
            <thead><tr><th scope="col">日期</th><th v-for="[key, label] in metrics" :key="key" scope="col">{{ label }}</th></tr></thead>
            <tbody>
              <tr v-for="day in visibleDays" :key="day.date" data-page-enter="row">
                <th scope="row">{{ day.date }}</th>
                <td v-for="[key, , money] in metrics" :key="key">
                  <MoneyAmount v-if="money" :value="day.metrics[key]" :tone="reportTone(key, day.metrics[key])" />
                  <template v-else>{{ day.metrics[key] }}</template>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>
  </div>
</template>
