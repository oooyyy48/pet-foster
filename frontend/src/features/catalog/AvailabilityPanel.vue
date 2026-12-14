<script setup>
import { computed } from 'vue'
import { useRead } from '@/shared/composables/request'
import { dateRangeError } from '@/shared/lib/fields'
import { ApiError } from '@/shared/api/api-error'
import ReadState from '@/shared/ui/ReadState.vue'
import { availability } from './api'

const props = defineProps({ detailed: Boolean, id: { type: String, required: true }, dates: { type: Object, required: true } })
const query = computed(() => ({ id: props.id, ...props.dates }))
const { data, pending, error, reload } = useRead(query, ({ id, checkIn, checkOut }, signal) => {
  const message = dateRangeError(checkIn, checkOut)
  if (message) throw new ApiError('INVALID_RANGE', message)
  return availability(id, { checkIn, checkOut }, signal)
})
const peak = computed(() => Math.max(1, ...(data.value?.days || []).map(day => day.open ? day.available : 0)))
</script>

<template>
  <ReadState :pending="pending" :error="error" @retry="reload">
    <div v-if="data" :class="{ detailed, unavailable: !data.bookable }" class="availability">
      <p role="status" class="availability-summary">{{ data.bookable ? '所选日期可预约' : '所选日期不可预约' }}</p>
      <ul class="plain-list"><li v-for="day in data.days" :key="day.stayDate">
        {{ day.stayDate }} · {{ day.open ? (day.available ? '剩余 ' + day.available + ' 个名额' : '无剩余名额') : '未开放' }}
        <span v-if="detailed" aria-hidden="true"><i :style="{ transform: 'scaleX(' + (day.open ? day.available / peak : 0) + ')' }" /></span>
      </li></ul>
    </div>
  </ReadState>
</template>

<style scoped>
.detailed { margin: 0; padding: .85rem 1rem; background: var(--accent-soft); border-radius: 12px; color: var(--accent); font-size: .9rem; }
.detailed.unavailable { background: var(--tint); color: var(--ink); }
.detailed .availability-summary { color: inherit; }
.unavailable .availability-summary { color: var(--error); }
.detailed ul { max-height: 14rem; overflow-y: auto; }
.detailed li { display: grid; align-items: center; gap: .6rem; grid-template-columns: minmax(0, min(14rem, 85%)) minmax(0, 1fr); padding: .2rem 0; }
.detailed span, .detailed i { height: 6px; display: block; border-radius: 6px; background: rgb(69 94 62 / 12%); }
.detailed i { background: #598665; transform-origin: left; }
@media (prefers-reduced-motion: no-preference) {
  .detailed i { animation: capacity .35s cubic-bezier(.22,1,.36,1); }
  @keyframes capacity { from { transform: scaleX(0); } }
}
</style>
