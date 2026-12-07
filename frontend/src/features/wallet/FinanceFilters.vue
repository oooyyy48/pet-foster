<script setup>
import { computed, useId } from 'vue'
import { CalendarDays, Building2, Filter, RotateCcw } from 'lucide-vue-next'
import FinanceSelect from './FinanceSelect.vue'
import './finance.css'

const props = defineProps({
  draft: { type: Object, required: true },
  institutions: { type: Array, default: null },
  statusOptions: { type: Object, default: null },
})
defineEmits(['apply', 'reset', 'change'])
const id = useId()
const institutionOptions = computed(() => [
  { value: '', label: '全部机构' },
  ...(props.institutions || []).map((item) => ({ value: String(item.id), label: item.name })),
])
const statusList = computed(() => [
  { value: '', label: '全部状态' },
  ...Object.entries(props.statusOptions || {}).map(([value, label]) => ({ value, label })),
])
</script>

<template>
  <form class="finance-filters" @submit.prevent="$emit('apply')">
    <label class="form-field"><span><CalendarDays :size="15" aria-hidden="true" /> 开始日期</span>
      <input :value="draft.from" type="date" :max="draft.to || undefined" @input="$emit('change', 'from', $event.target.value)" />
    </label>
    <label class="form-field"><span><CalendarDays :size="15" aria-hidden="true" /> 结束日期</span>
      <input :value="draft.to" type="date" :min="draft.from || undefined" @input="$emit('change', 'to', $event.target.value)" />
    </label>
    <div v-if="institutions" class="form-field"><span :id="id + '-institution'"><Building2 :size="15" aria-hidden="true" /> 机构</span>
      <FinanceSelect :labelledby="id + '-institution'" :model-value="String(draft.institutionId ?? '')" :options="institutionOptions"
        @update:model-value="$emit('change', 'institutionId', $event)" />
    </div>
    <div v-if="statusOptions" class="form-field"><span :id="id + '-status'">状态</span>
      <FinanceSelect :labelledby="id + '-status'" :model-value="String(draft.status ?? '')" :options="statusList"
        @update:model-value="$emit('change', 'status', $event)" />
    </div>
    <div class="finance-actions">
      <button class="button button-primary finance-inline" type="submit"><Filter :size="15" aria-hidden="true" /> 筛选</button>
      <button class="button button-quiet finance-inline" type="button" @click="$emit('reset')"><RotateCcw :size="15" aria-hidden="true" /> 重置</button>
    </div>
  </form>
</template>
