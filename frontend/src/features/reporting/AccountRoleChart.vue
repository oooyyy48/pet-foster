<script setup>
import { computed, ref, watch } from 'vue'
import ChartLegend from './ChartLegend.vue'
import { chartColors, chartFocusInk, chartMotion, useReportChart } from './chart-motion'
import './report-chart.css'

const props = defineProps({ roles: { type: Array, required: true } })
const host = ref(null)
const focusKey = ref('')
const previewKey = ref('')
const items = computed(() => props.roles.map((item, index) => ({ ...item, color: chartColors[index] })))
const active = computed(() => items.value.find(item => item.key === focusKey.value))
const total = computed(() => items.value.reduce((sum, item) => sum + item.value, 0))
const number = new Intl.NumberFormat('zh-CN')
const compact = new Intl.NumberFormat('zh-CN', { notation: 'compact', maximumFractionDigits: 1 })
const percent = new Intl.NumberFormat('zh-CN', { style: 'percent', maximumFractionDigits: 1 })
const describe = item => `${item.label}：${number.format(item.value)} 个 · ${percent.format(total.value ? item.value / total.value : 0)}`

function choose(key) {
  focusKey.value = focusKey.value === key ? '' : key
  previewKey.value = ''
}

function render(chart, reduced, reset) {
  const highlighted = previewKey.value || focusKey.value
  const motion = chartMotion(reduced, items.value.length)
  chart.setOption({
    ...motion,
    tooltip: { trigger: 'item', renderMode: 'richText', confine: true, transitionDuration: 0,
      formatter: point => {
        const item = items.value.find(item => item.key === point.data?.id)
        return item ? describe(item) : ''
      } },
    series: [{
      id: 'account-roles', type: 'pie', radius: ['61%', '91%'], startAngle: 90, clockwise: true,
      ...motion,
      animationType: 'expansion', animationTypeUpdate: 'transition', stillShowZeroSum: false,
      label: { show: false }, labelLine: { show: false },
      emphasis: { focus: 'self', scale: false, itemStyle: {
        opacity: 1, borderColor: chartFocusInk, borderWidth: 1.5, shadowBlur: 5, shadowColor: 'rgba(38,61,43,.22)',
      } },
      blur: { itemStyle: { opacity: .25 } },
      data: items.value.map(item => ({
        id: item.key, name: item.label, value: item.value,
        itemStyle: { color: item.color, opacity: !highlighted || highlighted === item.key ? 1 : .25,
          borderColor: focusKey.value === item.key ? chartFocusInk : '#fffdf8', borderWidth: 1.5 },
      })),
    }],
  }, reset ? { notMerge: true } : undefined)
}

const surface = useReportChart(host, render, point => { if (point.data?.id) choose(point.data.id) })
watch([items, focusKey, previewKey], surface.update, { flush: 'post' })
</script>

<template>
  <section class="report-role-chart" aria-labelledby="account-role-chart-title">
    <h3 id="account-role-chart-title">账号角色构成</h3>
    <p>按账号角色统计，包含停用账号。停用是账号状态，不作为独立类别。</p>
    <div class="report-role-content">
      <div class="report-role-graphic">
        <div ref="host" class="report-role-canvas" role="img"
          :aria-label="total ? `账号角色分布；${items.map(describe).join('；')}` : '暂无账号数据'"></div>
        <div class="report-role-center" aria-hidden="true">
          <strong>{{ (active?.value ?? total) < 100000 ? number.format(active?.value ?? total) : compact.format(active?.value ?? total) }}</strong>
          <span>{{ active?.label || (total ? '账号总数' : '暂无账号') }}</span>
        </div>
      </div>
      <div>
        <ChartLegend :items="items" :focused="focusKey" @choose="choose" @preview="previewKey = $event" />
        <p class="report-chart-reading" role="status">{{ active ? describe(active) : '' }}</p>
      </div>
    </div>
  </section>
</template>
