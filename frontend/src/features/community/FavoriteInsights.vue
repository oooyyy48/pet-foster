<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { init, use } from 'echarts/core'
import { BarChart } from 'echarts/charts'
import { GridComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { summarizeBands } from './favorites-presentation'

use([BarChart, GridComponent, TooltipComponent, CanvasRenderer])

const props = defineProps({ items: { type: Array, required: true } })
const host = ref(null)
const bands = computed(() => summarizeBands(props.items))
const rated = computed(() => bands.value.reduce((sum, band) => sum + (band.key === 'none' ? 0 : band.count), 0))
const describe = computed(() => bands.value.map((band) => `${band.label} ${band.count} 家`).join('；'))

let chart
let observer
let media
let frame = 0

function render(reset) {
  if (!chart) return
  const reduce = media.matches
  const data = [...bands.value].reverse()
  const max = Math.max(1, ...data.map((band) => band.count))
  chart.setOption({
    animation: !reduce,
    animationDuration: reduce ? 0 : 520,
    animationEasing: 'cubicOut',
    animationDelay: reduce ? 0 : (index) => index * 60,
    grid: { top: 4, bottom: 4, left: 0, right: 34, containLabel: true },
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      renderMode: 'richText',
      confine: true,
      transitionDuration: 0,
      formatter: (points) => {
        const band = data.find((item) => item.label === points[0]?.axisValue)
        if (!band) return ''
        const share = coefficients(band)
        return `${band.label}：${band.count} 家（${share}）`
      },
    },
    xAxis: { type: 'value', show: false, max },
    yAxis: {
      type: 'category',
      inverse: true,
      data: data.map((band) => band.label),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: '#6b6357', fontSize: 12, margin: 12 },
    },
    series: [{
      type: 'bar',
      barWidth: 12,
      data: data.map((band) => ({
        value: band.count,
        itemStyle: { color: band.color, borderRadius: [0, 8, 8, 0] },
      })),
      label: {
        show: true,
        position: 'right',
        distance: 8,
        color: '#4a443a',
        fontSize: 12,
        fontWeight: 650,
        formatter: ({ value }) => (value ? String(value) : '0'),
      },
      emphasis: { itemStyle: { shadowBlur: 8, shadowColor: 'rgba(56, 81, 57, .22)' } },
    }],
  }, reset ? { notMerge: true } : undefined)
}

function coefficients(band) {
  const total = props.items.length || 1
  return `${Math.round((band.count / total) * 100)}%`
}

function rerender() {
  render(true)
}

onMounted(() => {
  media = window.matchMedia('(prefers-reduced-motion: reduce)')
  chart = init(host.value)
  render(true)
  media.addEventListener('change', rerender)
  observer = new ResizeObserver(() => {
    cancelAnimationFrame(frame)
    frame = requestAnimationFrame(() => {
      const { clientWidth, clientHeight } = host.value || {}
      if (chart && clientWidth && clientHeight && (clientWidth !== chart.getWidth() || clientHeight !== chart.getHeight())) chart.resize()
    })
  })
  observer.observe(host.value)
})

watch(bands, () => render(false), { flush: 'post' })

onUnmounted(() => {
  media?.removeEventListener('change', rerender)
  observer?.disconnect()
  cancelAnimationFrame(frame)
  chart?.dispose()
  chart = undefined
})
</script>

<template>
  <figure class="fav-chart">
    <figcaption>
      <h2>收藏评分分布</h2>
      <p>{{ rated ? `已评分的 ${rated} 家机构按评分档位分布` : '收藏的机构还没有收到评价' }}</p>
    </figcaption>
    <div ref="host" class="fav-chart-canvas" role="img" :aria-label="'收藏机构评分分布：' + describe"></div>
  </figure>
</template>
