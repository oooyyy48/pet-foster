<script setup>
import { computed } from 'vue'
import { useRead } from '@/shared/composables/request'
import { dateRangeError } from '@/shared/lib/fields'
import { ApiError } from '@/shared/api/api-error'
import ReadState from '@/shared/ui/ReadState.vue'
import { availability } from './api'

const props = defineProps({ id: { type: String, required: true }, dates: { type: Object, required: true } })
const query = computed(() => ({ id: props.id, ...props.dates }))
const { data, pending, error, reload } = useRead(query, ({ id, checkIn, checkOut }, signal) => {
  const message = dateRangeError(checkIn, checkOut)
  if (message) throw new ApiError('INVALID_RANGE', message)
  return availability(id, { checkIn, checkOut }, signal)
})
</script>

<template>
  <ReadState :pending="pending" :error="error" @retry="reload">
    <div v-if="data" class="availability">
      <p role="status" class="availability-summary">{{ data.bookable ? '所选日期可预约' : '所选日期不可预约' }}</p>
      <ul class="plain-list"><li v-for="day in data.days" :key="day.stayDate">
        {{ day.stayDate }} · {{ day.open ? (day.available ? '剩余 ' + day.available + ' 个名额' : '无剩余名额') : '未开放' }}
      </li></ul>
    </div>
  </ReadState>
</template>
