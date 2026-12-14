<script setup>
import { computed } from 'vue'
import { Clock3 } from 'lucide-vue-next'
import { days } from './fields'

const props = defineProps({ hours: Object, timeZone: String, heading: { type: String, default: 'h2' } })

function minutes(time) {
  const [hour, minute] = time.split(':').map(Number)
  return hour * 60 + minute
}

const schedule = computed(() => days.map(([key, label]) => {
  const value = props.hours?.[key]
  if (!value || value === 'CLOSED') return { label }
  const [start, end] = value.split('-')
  const interval = end && {
    left: minutes(start) / 1440 * 100 + '%',
    width: (minutes(end) - minutes(start)) / 1440 * 100 + '%',
  }
  return { label, value, interval }
}))
</script>

<template>
  <div class="weekly-hours">
    <div class="hours-heading">
      <component :is="heading"><Clock3 :size="19" aria-hidden="true" />营业时间</component>
      <span>每周营业 {{ schedule.filter(day => day.value).length }} 天</span>
    </div>
    <dl>
      <div v-for="day in schedule" :key="day.label" :class="{ off: !day.value }">
        <dt>{{ day.label }}</dt>
        <dd>
          <span class="day-line" aria-hidden="true"><i v-if="day.interval" :style="day.interval" /></span>
          {{ day.value || '休息' }}
        </dd>
      </div>
    </dl>
    <p v-if="timeZone">机构时区 <span>{{ timeZone }}</span></p>
  </div>
</template>

<style scoped>
.weekly-hours { min-width: 0; font-variant-numeric: tabular-nums; }
.hours-heading, h2, h3, dl > div, dd, p { display: flex; align-items: center; gap: .6rem; }
.hours-heading, p { justify-content: space-between; flex-wrap: wrap; }
h2, h3 { margin: 0; font-size: 1.12rem; line-height: 1.4; }
svg, .hours-heading span { color: var(--accent); }
.hours-heading span, p { font-size: .84rem; }
dl { display: grid; gap: .12rem; margin: .8rem 0 0; font-size: .92rem; }
dl > div { gap: 1rem; padding-block: .28rem; }
dt { flex: none; }
dd { flex: 1; justify-content: end; margin: 0; font-weight: 600; gap: 1rem; }
.day-line { flex: 1; height: 6px; background: var(--tint); position: relative; border-radius: 4px; }
i { position: absolute; height: 100%; background: #659675; border-radius: inherit; }
.off { color: var(--muted); }
.off dd { font-weight: 400; }
.off .day-line { background: none; border-bottom: 1px dashed var(--line); border-radius: 0; height: 1px; }
p { border-top: 1px solid var(--line); margin-top: .75rem; padding-top: .8rem; overflow-wrap: anywhere; }
</style>
