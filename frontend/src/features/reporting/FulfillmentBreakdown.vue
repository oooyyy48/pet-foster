<script setup>
import { computed, ref } from 'vue'
import { ChevronRight, CreditCard } from 'lucide-vue-next'
import { fulfillmentQueues } from './fulfillment'

const props = defineProps({
  counts: Object,
  selected: { type: String, required: true },
})
defineEmits(['select'])
const preview = ref('')
// One booking can need both a daily record and checkout. Sum tasks, not bookings.
const total = computed(() => fulfillmentQueues.reduce((sum, item) => sum + (props.counts?.[item.count] ?? 0), 0))
const segments = computed(() => {
  let offset = 0
  return fulfillmentQueues.map(item => {
    const value = props.counts?.[item.count] ?? 0
    const share = total.value ? value / total.value * 100 : 0
    const slice = { ...item, value, share, offset }
    offset += share
    return slice
  })
})
const highlighted = computed(() => segments.value.find(item => item.key === preview.value))
const percentage = value => value > 0 && value < 1 ? '<1%' : Math.round(value) + '%'
</script>

<template>
  <section class="desk-panel breakdown" aria-labelledby="distribution-heading">
    <h2 id="distribution-heading">待办分布</h2>
    <div class="distribution">
      <div class="ring" role="img" :aria-label="counts ? '共 ' + total + ' 项待办' : '待办统计暂不可用'">
        <svg :key="!!counts" viewBox="0 0 120 120" aria-hidden="true">
          <circle v-if="!total" cx="60" cy="60" r="51" />
          <circle v-for="item in segments" :key="item.key" cx="60" cy="60" r="51"
            pathLength="100" :data-queue="item.key" :class="{ dim: preview && preview !== item.key }"
            :stroke-dasharray="`${item.share} 100`" :stroke-dashoffset="-item.offset" />
        </svg>
        <div aria-hidden="true">
          <strong>{{ !counts ? '—' : highlighted ? percentage(highlighted.share) : total }}</strong>
          {{ highlighted?.label || '待办总数' }}
        </div>
      </div>
      <div class="legend" role="group" aria-label="按待办类型查看" @mouseleave="preview = ''" @focusout="preview = ''">
        <button v-for="item in segments" :key="item.key" :data-queue="item.key" type="button"
          :aria-pressed="selected === item.key" aria-controls="task-title" @click="$emit('select', item.key)"
          :aria-label="counts ? `查看${item.label}，${item.value} 项，占 ${percentage(item.share)}` : item.label"
          @mouseenter="preview = item.key" @focus="preview = item.key">
          {{ item.label }} <strong>{{ counts ? item.value : '—' }}</strong>
        </button>
      </div>
    </div>
    <RouterLink class="unpaid" :to="{ name: 'institution-orders', query: { status: 'AWAITING_PAYMENT' } }">
      <CreditCard :size="17" aria-hidden="true" />待支付预约
      <strong>{{ counts?.awaitingPayment ?? '—' }}</strong>
      <ChevronRight :size="16" aria-hidden="true" />
    </RouterLink>
  </section>
</template>

<style scoped>
.breakdown { container-type: inline-size; }
h2 { font-size: 1.05rem; }
.distribution { display: flex; align-items: center; justify-content: space-evenly; gap: 5%; margin-block: .8rem; }
.ring { position: relative; width: min(46%, 9.5rem); flex: none; }
svg { display: block; }
.ring svg { width: 100%; transform: rotate(-90deg); }
circle { fill: none; stroke: var(--tone, var(--line)); stroke-width: 14; }
.dim { opacity: .24; }
.ring div {
  position: absolute; inset: 0; display: grid; place-content: center; justify-items: center;
  font-size: .74rem; color: var(--muted); pointer-events: none;
}
.ring strong { font-size: clamp(1.1rem, 9cqi, 1.75rem); color: var(--ink); line-height: 1.2; }
.legend { flex: 1; max-width: 13rem; }
a, button { display: flex; align-items: center; gap: .48rem; color: var(--muted); text-decoration: none; font-size: .84rem; }
button { width: 100%; border: 0; background: transparent; cursor: pointer; min-height: 2.35rem; padding-inline: .4rem; border-radius: 7px; }
button::before { content: ''; flex: 0 0 9px; height: 9px; background: var(--tone); border-radius: 50%; }
button:is(:hover, :focus-visible, [aria-pressed="true"]) { color: var(--ink); background: var(--tint); }
:is(a, button) strong { margin-left: auto; color: var(--ink); font-size: .93rem; }
.unpaid { border-top: 1px solid var(--line); padding-top: .8rem; min-height: 44px; color: var(--accent); font-weight: 600; }
.unpaid:hover { text-decoration: underline; }
@media (prefers-reduced-motion: no-preference) {
  circle { transition: stroke-dasharray .38s ease, stroke-dashoffset .38s ease, opacity .18s ease; }
  button { transition: background-color .16s ease; }
}
@media (pointer: coarse) { button { min-height: 44px; } }
@container (max-width: 245px) {
  .distribution { gap: .35rem; }
  .ring { width: 42%; }
  button { gap: .3rem; font-size: .8rem; }
}
</style>
