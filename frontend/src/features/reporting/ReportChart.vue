<script setup>
import { computed, ref, watch } from 'vue'
import { formatMoney } from '@/shared/lib/money'
import ChartLegend from './ChartLegend.vue'
import { chartColors, chartFocusInk, chartMotion, useReportChart } from './chart-motion'
import { reportMetrics } from './metrics'
import './report-chart.css'

const props = defineProps({ days: { type: Array, required: true }, monetary: Boolean, platform: Boolean })
const emit = defineEmits(['event-point'])
const host = ref(null)
const legendKey = ref('')
const previewKey = ref('')
const pin = ref(null)

const bars = computed(() => props.platform && props.days.length <= 14)
const series = computed(() => {
  const keys = props.monetary
    ? (props.platform ? ['paidAmount', 'refundedAmount'] : ['paidAmount', 'refundedAmount', 'netAmount'])
    : ['createdOrders', 'completedOrders']
  const type = bars.value ? 'bar' : 'line'
  return reportMetrics.filter(([key]) => keys.includes(key)).map(([key, label], index) =>
    ({ id: `${key}:${type}`, key, label, type, color: chartColors[index], dashed: type === 'line' && index === 1 }))
})
const focused = computed(() => pin.value?.key || legendKey.value)
const displayedFocus = computed(() => previewKey.value || focused.value)
const selectedDescription = computed(() => {
  if (pin.value) {
    const datum = props.days.find(day => day.date === pin.value.date)
    const item = series.value.find(item => item.key === pin.value.key)
    if (datum && item) return `${pin.value.date} · ${item.label}：${format(datum.metrics[item.key])}`
  }
  const item = series.value.find(item => item.key === legendKey.value)
  return item ? `已聚焦${item.label}` : ''
})
let lastWindow

function format(value) {
  return props.monetary ? formatMoney(value) : String(value)
}

function seriesStyles(item) {
  const value = !displayedFocus.value || displayedFocus.value === item.key ? 1 : .27
  return {
    itemStyle: { color: item.color, opacity: value, ...(item.type === 'bar' ? { borderRadius: [5, 5, 0, 0] } : {}) },
    ...(item.type === 'line' ? {
      lineStyle: { color: item.color, type: item.dashed ? 'dashed' : 'solid', width: props.platform ? 2 : 2.5, opacity: value },
      ...(!props.platform && item.key === 'createdOrders' ? {
        areaStyle: { opacity: value, color: { type: 'linear', x: 0, y: 0, x2: 0, y2: 1,
          colorStops: [{ offset: 0, color: '#43866230' }, { offset: 1, color: '#43866203' }] } },
      } : {}),
    } : {}),
  }
}

function render(chart, reduced, reset) {
  const zoom = props.days.length > 14
  const windowKey = props.days.map(({ date }) => date).join('/')
  const resetZoom = reset || lastWindow !== windowKey
  lastWindow = windowKey
  const motion = chartMotion(reduced, props.days.length, bars.value)
  chart.setOption({
    ...motion,
    grid: { left: props.platform ? 49 : props.monetary ? 46 : 32, right: 14, top: 30, bottom: zoom ? 48 : 29 },
    tooltip: {
      trigger: 'axis', renderMode: 'richText', confine: true, transitionDuration: 0,
      axisPointer: { type: bars.value ? 'shadow' : 'line', animation: !reduced,
        shadowStyle: { color: 'rgba(65, 104, 75, .09)' }, lineStyle: { color: '#849481' } },
      formatter: items => [items[0]?.axisValue, ...items.map(item => {
        const metric = series.value.find(metric => metric.id === item.seriesId) || series.value[item.seriesIndex]
        const datum = props.days[item.dataIndex]
        return metric && datum ? `${metric.label}  ${format(datum.metrics[metric.key])}` : ''
      })].filter(Boolean).join('\n'),
    },
    xAxis: { type: 'category', axisTick: { show: false }, axisLine: { lineStyle: { color: props.platform ? '#86978c' : '#a9bcb0' } },
      data: props.days.map(({ date }) => date), axisLabel: { hideOverlap: true, color: '#53645b', formatter: date => date.slice(5) } },
    yAxis: { type: 'value', name: props.monetary ? '元' : '单', minInterval: props.monetary ? .01 : 1,
      splitLine: { lineStyle: { type: 'dashed', color: '#dce5df' } },
      axisLabel: { formatter: value => Intl.NumberFormat('zh-CN', { notation: 'compact' }).format(value) } },
    dataZoom: [{ id: 'days-window', type: 'slider', show: zoom, height: 16, brushSelect: false,
      ...(resetZoom ? { start: 0, end: 100 } : {}) }],
    series: series.value.map(item => ({
      id: item.id, name: item.label, type: item.type, clip: true, selectedMode: 'single',
      ...motion,
      symbol: item.dashed ? 'diamond' : 'circle', symbolSize: zoom ? 5 : 7, showSymbol: props.platform || !zoom,
      barMaxWidth: 26,
      smooth: !props.platform && !zoom ? .18 : false, smoothMonotone: 'x',
      ...seriesStyles(item),
      emphasis: { focus: 'series', blurScope: 'coordinateSystem', scale: false,
        itemStyle: { opacity: 1, borderColor: chartFocusInk, borderWidth: 1, shadowBlur: 5, shadowColor: 'rgba(38,61,43,.23)' },
        lineStyle: { opacity: 1, width: 3 } },
      blur: { itemStyle: { opacity: .26 }, lineStyle: { opacity: .26 } },
      select: { itemStyle: { opacity: 1, borderColor: chartFocusInk, borderWidth: 2 } },
      data: props.days.map(({ date, metrics }) => ({
        id: date, name: date, value: Number(metrics[item.key]), selected: pin.value?.key === item.key && pin.value?.date === date,
      })),
    })),
  }, reset ? { notMerge: true } : { replaceMerge: ['series'] })
}

const surface = useReportChart(host, render, point => {
  if (point.componentType !== 'series') return
  const item = series.value.find(item => item.id === point.seriesId)
  const date = props.days[point.dataIndex]?.date
  if (!item || !date) return
  legendKey.value = ''
  previewKey.value = ''
  setPin({ date, key: item.key })
  if (props.platform) emit('event-point', date, item.key)
})

function setPin(next) {
  const previous = pin.value
  pin.value = next
  // Apply after ECharts' own click toggle, so a second click does not clear a pinned reading.
  queueMicrotask(() => {
    if (pin.value !== next) return
    const chart = surface.instance()
    if (!chart) return
    for (const [action, target] of [['unselect', previous], ['select', next]]) {
      if (!target) continue
      const seriesId = series.value.find(item => item.key === target.key)?.id
      const dataIndex = props.days.findIndex(day => day.date === target.date)
      if (seriesId && dataIndex >= 0) chart.dispatchAction({ type: action, seriesId, dataIndex })
    }
  })
}

function choose(key) {
  const next = focused.value === key ? '' : key
  setPin(null)
  legendKey.value = next
  previewKey.value = ''
}

watch(displayedFocus, () => {
  surface.instance()?.setOption({ series: series.value.map(item => ({ id: item.id, ...seriesStyles(item) })) })
}, { flush: 'post' })
watch([() => props.days, series], () => {
  if (!series.value.some(item => item.key === legendKey.value)) legendKey.value = ''
  if (!series.value.some(item => item.key === previewKey.value)) previewKey.value = ''
  if (pin.value && (!series.value.some(item => item.key === pin.value.key) || !props.days.some(day => day.date === pin.value.date))) pin.value = null
  surface.update()
}, { flush: 'post' })
</script>

<template>
  <div class="report-chart-widget">
    <ChartLegend :items="series" :focused="focused" @choose="choose" @preview="previewKey = $event" />
    <div ref="host" class="report-chart" role="img"
      :aria-label="monetary ? '按日模拟账务趋势，精确金额见下方表格' : '按日订单趋势，详细数据见下方表格'"></div>
    <p class="report-chart-reading" role="status">{{ selectedDescription }}</p>
  </div>
</template>
