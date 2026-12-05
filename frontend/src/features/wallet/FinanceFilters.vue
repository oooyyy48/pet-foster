<script setup>
import { useId } from 'vue'
import { CalendarDays, Building2 } from 'lucide-vue-next'

defineProps({
  draft: { type: Object, required: true },
  institutions: { type: Array, default: null },
  statusOptions: { type: Object, default: null },
})
defineEmits(['apply', 'reset', 'change'])
const id = useId()
</script>

<template>
  <form class="finance-filters" @submit.prevent="$emit('apply')">
    <label class="form-field"><span><CalendarDays :size="15" aria-hidden="true" /> 开始日期</span>
      <input :value="draft.from" type="date" :max="draft.to || undefined" @input="$emit('change', 'from', $event.target.value)" />
    </label>
    <label class="form-field"><span><CalendarDays :size="15" aria-hidden="true" /> 结束日期</span>
      <input :value="draft.to" type="date" :min="draft.from || undefined" @input="$emit('change', 'to', $event.target.value)" />
    </label>
    <label v-if="institutions" class="form-field"><span :id="id + '-institution'"><Building2 :size="15" aria-hidden="true" /> 机构</span>
      <select :aria-labelledby="id + '-institution'" :value="draft.institutionId" @change="$emit('change', 'institutionId', $event.target.value)"><option value="">全部机构</option>
        <option v-for="item in institutions" :key="item.id" :value="item.id">{{ item.name }}</option>
      </select>
    </label>
    <label v-if="statusOptions" class="form-field"><span :id="id + '-status'">状态</span>
      <select :aria-labelledby="id + '-status'" :value="draft.status" @change="$emit('change', 'status', $event.target.value)"><option value="">全部状态</option>
        <option v-for="(label, value) in statusOptions" :key="value" :value="value">{{ label }}</option>
      </select>
    </label>
    <div class="finance-actions">
      <button class="button button-primary" type="submit">筛选</button>
      <button class="button button-quiet" type="button" @click="$emit('reset')">重置</button>
    </div>
  </form>
</template>
