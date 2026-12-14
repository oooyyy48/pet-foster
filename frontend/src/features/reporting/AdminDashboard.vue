<script setup>
import { computed, defineAsyncComponent, nextTick, reactive, ref, watch } from 'vue'
import { ArrowLeftRight, ArrowUpRight, ChartColumn, ChartNoAxesCombined, ChevronDown, CircleCheck, Download, RefreshCw, ScanLine, Users } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { useSessionStore } from '@/features/auth/session.store'
import { useRead, useWrite } from '@/shared/composables/request'
import { ApiError } from '@/shared/api/api-error'
import { dateInZone, formatTime } from '@/shared/lib/fields'
import { privateObjectUrl, releasePrivateObjectUrl } from '@/shared/media/download'
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import AdminDashboardQueue from './AdminDashboardQueue.vue'
import AdminReportDrilldown from './AdminReportDrilldown.vue'
import AdminReportScope from './AdminReportScope.vue'
import { exportPlatformReport, getBookingReconciliation, getPlatformReport, getPlatformSnapshot } from './api'
import { comparisonChange, reportFilename, reportMetrics } from './metrics'
import './admin-dashboard.css'

const ReportChart = defineAsyncComponent(() => import('./ReportChart.vue'))
const AccountRoleChart = defineAsyncComponent(() => import('./AccountRoleChart.vue'))
const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const download = useWrite()
const drilldown = ref(null)
const range = reactive({ from: '', to: '' })
const customOpen = ref(false)
const startInput = ref(null)
const formError = ref('')
const monetary = ref(false)
const filter = computed(() => {
  const { from, to, days, institutionId, compare } = route.query
  const scope = {
    institutionId: typeof institutionId === 'string' && /^[1-9]\d{0,18}$/.test(institutionId) ? institutionId : undefined,
    compare: compare === 'true' ? true : undefined,
  }
  if (typeof from === 'string' || typeof to === 'string') {
    return { ...scope, from: typeof from === 'string' ? from : '', to: typeof to === 'string' ? to : '' }
  }
  return { ...scope, days: days === '30' ? 30 : 7 }
})
const snapshot = useRead(ref(null), (_, signal) => getPlatformSnapshot(signal), { keepDataOnReload: true })
const reconciliation = useRead(ref(null), (_, signal) => getBookingReconciliation(signal), { keepDataOnReload: true })
const checks = {
  capacityDays: '容量不符', customerWallets: '用户钱包余额不符', missingPayments: '支付流水缺失或不符',
  missingRefunds: '退款流水缺失或不符', settlementAmounts: '结算金额不符', missingSettlements: '应结算但无记录',
  overdueConfirmations: '超期待接单', queuedNotifications: '通知待投递', retriedNotifications: '通知重试中',
}
const flaggedChecks = computed(() => Object.keys(checks).filter(key => reconciliation.data.value?.[key] > 0).length)
const number = new Intl.NumberFormat('zh-CN')
const trend = useRead(filter, (value, signal) => getPlatformReport(value, signal), { keepDataOnReload: true, keepDataOnChange: true })
const overview = computed(() => snapshot.data.value?.overview)
const report = trend.data
const staleFilter = computed(() => !!report.value && trend.dataSource.value !== filter.value)
const scopeLabel = computed(() => (!staleFilter.value && report.value?.institution?.name)
  || (filter.value.institutionId ? `机构 ID ${filter.value.institutionId}` : '全部机构'))
const refreshing = computed(() => snapshot.pending.value || trend.pending.value || reconciliation.pending.value)

const accounts = [
  ['customers', '用户账号', { role: 'CUSTOMER' }],
  ['institutionAccounts', '机构账号', { role: 'INSTITUTION' }],
  ['administrators', '管理员账号', { role: 'ADMIN' }],
  ['disabledAccounts', '停用账号', { status: 'DISABLED' }],
]
const institutions = [
  ['approvedInstitutions', '已通过机构'],
  ['rejectedInstitutions', '已驳回机构'],
]
const accountRoles = computed(() => accounts.slice(0, 3).map(([key, label]) =>
  ({ key, label, value: overview.value[key] })))
const hasChartData = computed(() => (monetary.value ? ['paidAmount', 'refundedAmount'] : ['createdOrders', 'completedOrders'])
  .some(key => Number(report.value?.totals[key]) > 0))
const reportToday = computed(() => report.value ? dateInZone(report.value.timeZone, new Date(report.value.generatedAt)) : null)
const includesToday = computed(() => report.value && report.value.from <= reportToday.value && reportToday.value <= report.value.to)
const summary = computed(() => monetary.value ? [
  ['paidAmount', '模拟支付额'],
  ['refundedAmount', '模拟退款额'],
  ['netAmount', '模拟支付净额'],
  ...(!report.value?.institution ? [['topupAmount', '模拟充值额']] : []),
] : [['createdOrders', '新建订单'], ['completedOrders', '完成订单']])
const detailMetrics = computed(() => reportMetrics.filter(([key]) => !report.value?.institution || key !== 'topupAmount'))
const comparisonRows = computed(() => {
  if (!report.value?.comparison) return []
  const { currentTotals, previousTotals } = report.value.comparison
  return summary.value.map(([key, label]) => ({
    key, label, current: currentTotals[key], previous: previousTotals[key],
    ...comparisonChange(currentTotals[key], previousTotals[key], monetary.value),
  }))
})

watch([() => filter.value.from, () => filter.value.to, () => filter.value.days], ([from, to, days]) => {
  customOpen.value = !days
  if (customOpen.value) Object.assign(range, { from, to })
  formError.value = ''
}, { immediate: true })

function refresh() {
  if (refreshing.value) return
  reconciliation.reload()
  snapshot.reload()
  trend.reload()
}

function selectPreset(days) {
  customOpen.value = false
  formError.value = ''
  if (filter.value.days !== days) router.push({ query: { ...route.query, from: undefined, to: undefined, days: days === 30 ? '30' : undefined } })
}

async function toggleCustom() {
  formError.value = ''
  if (customOpen.value) {
    customOpen.value = false
    return
  }
  if (filter.value.days) {
    Object.assign(range, { from: report.value?.from || '', to: report.value?.to || '' })
  } else {
    Object.assign(range, { from: filter.value.from, to: filter.value.to })
  }
  customOpen.value = true
  await nextTick()
  startInput.value?.focus()
}

function applyRange() {
  const { from, to } = range
  const days = (Date.parse(to) - Date.parse(from)) / 86400000 + 1
  formError.value = !Number.isFinite(days) || days < 1 || days > 366 ? '请选择有效的起止日期，最多 366 个自然日。' : ''
  if (formError.value) return
  if (from === filter.value.from && to === filter.value.to) trend.reload()
  else router.push({ query: { ...route.query, days: undefined, from, to } })
}

function updateScope(id) {
  if (id !== (filter.value.institutionId || '')) router.push({ query: { ...route.query, institutionId: id || undefined } })
}

function toggleComparison() {
  router.push({ query: { ...route.query, compare: filter.value.compare ? undefined : 'true' } })
}

function downloadCsv() {
  if (!report.value || staleFilter.value || trend.pending.value || !session.account?.siteOwner) return
  const { from, to, institution, comparison } = report.value
  const params = { from, to, institutionId: institution?.id, compare: comparison ? true : undefined, comparisonThrough: comparison?.currentTo }
  return download.run(async signal => {
    const { blob, headers } = await exportPlatformReport(params, signal)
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
  <div class="admin-dash" :data-page-enter-state="overview ? 'ready' : snapshot.pending.value ? 'pending' : 'settled'">
    <header class="admin-dash-heading" data-page-enter="shell">
      <h1>管理看板</h1>
      <button type="button" class="button button-primary admin-dash-refresh"
        :aria-disabled="refreshing" @click="refresh">
        <RefreshCw :size="16" aria-hidden="true" /> {{ refreshing ? '刷新中…' : '刷新数据' }}
      </button>
    </header>

    <AdminDashboardQueue :snapshot="snapshot.data.value" :pending="snapshot.pending.value"
      :error="snapshot.error.value" @retry="snapshot.reload" />

    <section class="admin-dash-trend" aria-labelledby="dash-trend-title">
      <header class="admin-dash-section-head" data-page-enter="shell">
        <h2 id="dash-trend-title"><ChartNoAxesCombined :size="19" aria-hidden="true" />区间趋势</h2>
        <div class="admin-dash-controls" role="group" aria-label="统计区间">
          <button type="button" :aria-pressed="filter.days === 7" @click="selectPreset(7)">最近 7 日</button>
          <button type="button" :aria-pressed="filter.days === 30" @click="selectPreset(30)">最近 30 日</button>
          <button type="button" :aria-pressed="!filter.days" aria-controls="dash-range" :aria-expanded="customOpen" @click="toggleCustom">自定义</button>
        </div>
      </header>
      <div class="admin-dash-analytics-tools" data-page-enter="shell">
        <AdminReportScope :selected="filter.institutionId" :label="scopeLabel"
          @select="updateScope" />
        <div class="admin-dash-analytics-actions">
          <button type="button" class="button button-quiet admin-dash-compare" :aria-pressed="!!filter.compare"
            @click="toggleComparison"><ArrowLeftRight :size="15" aria-hidden="true" />对比上一等长区间</button>
          <button v-if="session.account?.siteOwner" type="button" class="button button-quiet" :disabled="!report || staleFilter || trend.pending.value || download.pending.value"
            @click="downloadCsv"><Download :size="16" aria-hidden="true" /> {{ download.pending.value ? '导出中…' : '导出 CSV' }}</button>
        </div>
      </div>
      <form v-show="customOpen" id="dash-range" class="actions admin-dash-range" @input="formError = ''" @submit.prevent="applyRange">
        <label class="form-field">开始日期<input ref="startInput" v-model="range.from" type="date" required
          :aria-invalid="formError ? true : undefined" :aria-describedby="formError ? 'dash-range-error' : undefined" /></label>
        <label class="form-field">结束日期<input v-model="range.to" type="date" required
          :aria-invalid="formError ? true : undefined" :aria-describedby="formError ? 'dash-range-error' : undefined" /></label>
        <button type="submit" class="button button-primary">查看区间</button>
      </form>
      <p v-if="formError" id="dash-range-error" class="field-error" role="alert">{{ formError }}</p>
      <WriteState :error="download.error.value" />

      <template v-if="report">
        <div class="admin-dash-meta">
          <p class="admin-dash-period">{{ report.from }} 至 {{ report.to }}（含首尾） · {{ report.timeZone }}
            <span v-if="includesToday"> · 今日数据未满一日</span>
          </p>
          <p class="admin-dash-as-of">
            统计生成于 <time :datetime="report.generatedAt">{{ formatTime(report.generatedAt, report.timeZone) }}</time>
          </p>
        </div>
        <p v-if="trend.pending.value" class="admin-dash-context" role="status">正在更新趋势，暂显示上次统计。</p>
        <div v-if="trend.error.value" class="admin-dash-notice">
          <p role="status">趋势刷新失败，仍显示上次成功读取的数据。</p>
          <button class="button button-quiet" type="button" @click="trend.reload">重试趋势</button>
        </div>
        <p v-if="staleFilter" class="admin-dash-context">当前图表仍显示上一份统计：{{ report.institution?.name || '全部机构' }}。</p>
        <div class="admin-dash-view" data-page-enter="body">
          <div class="admin-dash-controls" role="group" aria-label="趋势类型">
            <button type="button" :aria-pressed="!monetary" @click="monetary = false">订单趋势</button>
            <button type="button" :aria-pressed="monetary" @click="monetary = true">模拟账务趋势</button>
          </div>
          <dl class="admin-dash-summary">
            <div v-for="[key, label] in summary" :key="key">
              <dt>{{ label }}</dt>
              <dd><MoneyAmount v-if="monetary" :value="report.totals[key]" /><template v-else>{{ number.format(report.totals[key]) }}</template></dd>
            </div>
          </dl>
        </div>
        <section v-if="trend.dataSource.value?.compare" class="admin-dash-comparison" aria-labelledby="dash-comparison-title">
          <h3 id="dash-comparison-title">等长区间对比</h3>
          <template v-if="report.comparison">
            <p class="admin-dash-context">本期 {{ report.comparison.currentFrom }} 至 {{ report.comparison.currentTo }} ·
              上期 {{ report.comparison.previousFrom }} 至 {{ report.comparison.previousTo }}。只比较已结束的自然日。</p>
            <div class="table-wrap" role="region" aria-label="区间对比数据" tabindex="0">
              <table>
                <thead><tr><th scope="col">指标</th><th scope="col">本期</th><th scope="col">上期</th><th scope="col">变化</th></tr></thead>
                <tbody><tr v-for="row in comparisonRows" :key="row.key">
                  <th scope="row">{{ row.label }}</th>
                  <td><MoneyAmount v-if="monetary" :value="row.current" /><template v-else>{{ row.current }}</template></td>
                  <td><MoneyAmount v-if="monetary" :value="row.previous" /><template v-else>{{ row.previous }}</template></td>
                  <td>{{ row.difference }} <span class="admin-dash-context">{{ row.percent ?? '（上期非正，仅示差额）' }}</span></td>
                </tr></tbody>
              </table>
            </div>
          </template>
          <p v-else class="admin-dash-context">没有可比较的完整区间。请选择包含已结束自然日的日期范围。</p>
        </section>
        <ReportChart v-if="hasChartData" :days="report.days" :monetary="monetary" platform
          @event-point="(date, metric) => !staleFilter && drilldown?.show(date, metric)" />
        <div v-else class="admin-dash-chart-empty" role="status">
          <ChartColumn :size="34" aria-hidden="true" />
          <strong>{{ monetary ? '所选区间没有模拟支付或退款记录。' : '所选区间没有新建或完成订单。' }}</strong>
          <p>试试其他日期或机构范围。</p>
        </div>
        <div class="admin-dash-chart-note">
          <p class="admin-dash-context">
            {{ monetary ? `模拟支付净额 = 支付额 − 退款额，不代表平台收益；${report.institution ? '充值无法归属到单家机构。' : '充值额单独统计。'}` : '新建按创建日统计，完成按离店完成日统计，两者不是同一批订单的转化率。' }}
          </p>
          <RouterLink :to="{ name: 'admin-orders' }">查看全平台订单 <ArrowUpRight :size="14" aria-hidden="true" /></RouterLink>
        </div>
        <AdminReportDrilldown v-if="!staleFilter" ref="drilldown" :report="report" />
        <details class="admin-dash-details">
          <summary>每日统计明细 <ChevronDown :size="16" aria-hidden="true" /></summary>
          <div class="table-wrap" tabindex="0" role="region" aria-label="每日统计表">
            <table>
              <caption>按自然日统计（金额：{{ report.currency }}，模拟钱包）</caption>
              <thead><tr><th scope="col">日期</th><th v-for="[key, label] in detailMetrics" :key="key" scope="col">{{ label }}</th></tr></thead>
              <tbody>
                <tr v-for="day in report.days" :key="day.date">
                  <th scope="row">{{ day.date }}</th>
                  <td v-for="[key, , money] in detailMetrics" :key="key">
                    <MoneyAmount v-if="money" :value="day.metrics[key]" /><template v-else>{{ day.metrics[key] }}</template>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </details>
      </template>
      <ReadState v-else :pending="trend.pending.value" :error="trend.error.value" @retry="trend.reload" />
    </section>

    <div class="admin-dash-side">
      <section v-if="overview" class="admin-dash-overview" aria-labelledby="dash-overview-title" data-page-enter="body">
        <header class="admin-dash-section-head">
          <h2 id="dash-overview-title"><Users :size="19" aria-hidden="true" />平台概览</h2>
        </header>
        <AccountRoleChart :roles="accountRoles" />
        <dl class="admin-dash-summary">
          <div v-for="[key, label, query] in accounts" :key="key">
            <dt><RouterLink :to="{ name: 'admin-accounts', query }">{{ label }} <ArrowUpRight :size="13" aria-hidden="true" /></RouterLink></dt><dd>{{ number.format(overview[key]) }}</dd>
          </div>
          <div v-for="[key, label] in institutions" :key="key">
            <dt>{{ label }}</dt><dd>{{ number.format(overview[key]) }}</dd>
          </div>
        </dl>
        <p class="admin-dash-context">当前账号与机构状态，不计历史送审批次。</p>
      </section>
      <details class="admin-dash-reconcile">
        <summary>
          <ScanLine :size="18" aria-hidden="true" />预约对账与投递状态
          <span v-if="reconciliation.pending.value">读取中…</span>
          <span v-else-if="reconciliation.error.value" class="field-error">读取失败</span>
          <span v-else-if="flaggedChecks" class="dash-flagged">{{ flaggedChecks }} 项有记录</span>
          <CircleCheck v-else-if="reconciliation.data.value" :size="17" aria-label="无异常" />
          <ChevronDown :size="16" aria-hidden="true" />
        </summary>
        <ReadState :pending="reconciliation.pending.value" :error="reconciliation.error.value" @retry="reconciliation.reload">
          <dl v-if="reconciliation.data.value" class="admin-dash-checks">
            <template v-for="(label, key) in checks" :key="key">
              <dt>{{ label }}</dt><dd :class="{ 'field-error': reconciliation.data.value[key] > 0 }">{{ reconciliation.data.value[key] }}</dd>
            </template>
            <dt>最早待投递通知</dt>
            <dd>{{ reconciliation.data.value.oldestQueuedNotificationSeconds == null ? '无积压' : reconciliation.data.value.oldestQueuedNotificationSeconds + ' 秒前' }}</dd>
          </dl>
        </ReadState>
      </details>
    </div>
  </div>
</template>
