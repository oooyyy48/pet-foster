<script setup>
import { computed, nextTick, ref, shallowRef, watch } from 'vue'
import { ChevronDown } from 'lucide-vue-next'
import { useRead } from '@/shared/composables/request'
import { formatTime } from '@/shared/lib/fields'
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import { getReportEvents } from './api'
import { eventsByMetric, reportEventTypes } from './metrics'

const props = defineProps({ report: { type: Object, required: true } })
const panel = ref(null)
const heading = ref(null)
const day = ref(props.report.to)
const event = ref('CREATED')
const query = shallowRef(null)
const { data, pending, error, reload } = useRead(query, (params, signal) => params && getReportEvents(params, signal))
const monetary = computed(() => ['PAYMENT', 'REFUND'].includes(query.value?.metric))
const lastPage = computed(() => Math.max(1, Math.ceil((data.value?.total || 0) / (data.value?.pageSize || 20))))

watch(() => [props.report.from, props.report.to, props.report.institution?.id].join('/'), () => {
  query.value = null
  day.value = props.report.to
})

function apply(page = 1) {
  const params = { date: day.value, metric: event.value, institutionId: props.report.institution?.id, page }
  if (Object.keys(params).every(key => params[key] === query.value?.[key])) reload()
  else query.value = params
}

async function show(date, chartMetric) {
  const metric = eventsByMetric[chartMetric]
  if (!metric) return
  day.value = date
  event.value = metric
  panel.value.open = true
  apply()
  await nextTick()
  heading.value?.focus()
}
defineExpose({ show })
</script>

<template>
  <details ref="panel" class="admin-dash-drill">
    <summary>查看某日订单与账务记录 <ChevronDown :size="16" aria-hidden="true" /></summary>
    <div class="admin-dash-drill-body">
      <p ref="heading" class="admin-dash-context" tabindex="-1">选择日期和事件，也可在图中点击某天的柱形或点。</p>
      <form class="actions admin-dash-event-form" @submit.prevent="apply()">
        <label class="form-field">记录日期<input v-model="day" type="date" :min="report.from" :max="report.to" required /></label>
        <label class="form-field">事件类型<select v-model="event">
          <option v-for="(label, value) in reportEventTypes" :key="value" :value="value">{{ label }}</option>
        </select></label>
        <button type="submit" class="button button-primary">查看记录</button>
      </form>
      <ReadState v-if="query" :pending="pending" :error="error" @retry="reload">
        <p class="admin-dash-context" role="status">{{ query.date }} · {{ reportEventTypes[query.metric] }} · {{ data?.total || 0 }} 条</p>
        <div v-if="data?.items.length" class="table-wrap" role="region" aria-label="单日事件明细" tabindex="0">
          <table>
            <thead><tr><th scope="col">订单</th><th scope="col">寄养服务</th><th scope="col">发生时间</th><th v-if="monetary" scope="col">模拟金额</th></tr></thead>
            <tbody><tr v-for="item in data.items" :key="item.id">
              <td><RouterLink :to="{ name: 'admin-order', params: { id: item.orderId } }">{{ item.orderNo }}</RouterLink></td>
              <td>{{ item.serviceName }}</td><td>{{ formatTime(item.occurredAt, report.timeZone) }}</td>
              <td v-if="monetary"><MoneyAmount :value="item.amount" /></td>
            </tr></tbody>
          </table>
        </div>
        <p v-else class="admin-dash-empty">所选日期没有此类记录。</p>
        <nav v-if="lastPage > 1" class="actions admin-dash-event-pages" aria-label="单日记录分页">
          <button class="button button-quiet" type="button" :disabled="query.page <= 1"
            @click="query = { ...query, page: query.page - 1 }">上一页</button>
          <span>第 {{ query.page }} / {{ lastPage }} 页</span>
          <button class="button button-quiet" type="button" :disabled="query.page >= lastPage || query.page >= 100000"
            @click="query = { ...query, page: query.page + 1 }">下一页</button>
        </nav>
      </ReadState>
    </div>
  </details>
</template>
