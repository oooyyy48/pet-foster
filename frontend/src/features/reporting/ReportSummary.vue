<script setup>
import { computed } from 'vue'
import { ClipboardPlus, CircleCheckBig, CreditCard, Undo2 } from 'lucide-vue-next'
import { reportMetrics } from './metrics'

const props = defineProps({ report: { type: Object, required: true } })
const cards = computed(() => reportMetrics.slice(0, 4).map(([key, label], i) => {
  const values = props.report.days.map(day => Number(day.metrics[key]))
  const peak = Math.max(1, ...values)
  const points = values.map((value, index) => {
    const x = values.length === 1 ? 48 : index * 96 / (values.length - 1)
    return [x, 30 - value / peak * 26]
  })
  return { key, label, icon: [ClipboardPlus, CircleCheckBig, CreditCard, Undo2][i],
    points: points.join(' '), unit: i < 2 ? '单' : '笔' }
}))
</script>

<template>
  <dl class="order-kpis" aria-label="订单概览">
    <div v-for="card in cards" :key="card.key" class="book-panel" data-page-enter="body">
      <dt><span><component :is="card.icon" :size="17" aria-hidden="true" /></span>{{ card.label }}</dt>
      <dd>
        <strong>{{ report.totals[card.key] }}</strong>{{ card.unit }}
        <svg v-if="report.days.length > 1" viewBox="0 0 96 34" aria-hidden="true">
          <polyline :points="card.points" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round" stroke-linecap="round" />
        </svg>
      </dd>
    </div>
  </dl>
</template>

<style scoped>
.order-kpis { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: var(--gap); margin: 0; }
.order-kpis div { --tone: #34755a; padding: var(--pad); }
.order-kpis div:nth-child(2) { --tone: #3775a7; }
.order-kpis div:nth-child(3) { --tone: #ac721a; }
.order-kpis div:nth-child(4) { --tone: #bc5947; }
dt, dd { display: flex; align-items: center; gap: .55rem; color: var(--muted); font-size: .88rem; }
dt span { display: grid; place-items: center; width: 2rem; height: 2rem; border-radius: 10px; color: var(--tone); background: color-mix(in srgb, var(--tone) 11%, white); }
dd { margin: .9rem 0 0; align-items: baseline; gap: .38rem; font-size: .8rem; }
dd strong { font-size: clamp(1.6rem, 3cqi, 2rem); color: var(--ink); line-height: 1.15; }
dd svg { align-self: center; width: 44%; max-width: 6.5rem; min-width: 0; margin-left: auto; color: var(--tone); overflow: visible; }
@container (max-width: 40rem) {
  .order-kpis { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: .65rem; }
  .order-kpis div { padding: .8rem; }
  dt { font-size: .82rem; }
  dd { margin-top: .55rem; }
}
</style>
