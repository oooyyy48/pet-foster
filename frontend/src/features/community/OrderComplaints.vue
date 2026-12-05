<script setup>
import { computed, ref } from 'vue'
import { useRead, useWrite } from '@/shared/composables/request'
import { ApiError } from '@/shared/api/api-error'
import { formatTime } from '@/shared/lib/fields'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { openComplaint, orderComplaints } from './api'
import { complaintCategories, complaintStatuses } from './complaint-status'

const props = defineProps({ order: { type: Object, required: true } })
const id = computed(() => props.order.id)
const records = useRead(id, orderComplaints)
const write = useWrite()
const editing = ref(false)
const category = ref('')
const description = ref('')
function submit() {
  return write.run(async (signal) => {
    if (!description.value) throw new ApiError('COMPLAINT_REQUIRED', '请填写投诉说明。')
    await openComplaint(id.value, { category: category.value, description: description.value }, signal)
    description.value = ''
    category.value = ''
    editing.value = false
    records.reload()
  }, '投诉已提交。')
}
</script>
<template>
  <section class="work-section">
    <div class="page-heading"><h2 tabindex="-1">订单投诉</h2><button v-if="!editing" type="button" class="button button-quiet" @click="editing = true">提交投诉</button></div>
    <form v-if="editing" class="work-form" @submit.prevent="submit">
      <fieldset class="form-reset" :disabled="write.pending.value">
        <label class="form-field compact-field">投诉类型<select v-model="category" required>
          <option value="" disabled>请选择</option><option v-for="(label, value) in complaintCategories" :key="value" :value="value">{{ label }}</option>
        </select></label>
        <label class="form-field">投诉说明<textarea v-model.trim="description" required maxlength="4000" rows="4" /></label>
        <div class="actions work-form"><button class="button button-primary" type="submit">确认提交投诉</button><button class="button button-quiet" type="button" @click="editing = false">返回</button></div>
      </fieldset>
    </form>
    <WriteState :error="write.error.value" :notice="write.notice.value" />
    <ReadState :pending="records.pending.value" :error="records.error.value" @retry="records.reload">
      <p v-if="!records.data.value?.length">暂无投诉记录。</p>
      <ul v-else class="records plain-list">
        <li v-for="item in records.data.value" :key="item.id">
          <RouterLink :to="{ name: 'customer-complaint', params: { id: item.id } }">查看投诉 · {{ complaintCategories[item.category] || item.category }}</RouterLink>
          <p>{{ complaintStatuses[item.status] }} · {{ formatTime(item.createdAt, order.timeZone) }}</p>
        </li>
      </ul>
    </ReadState>
  </section>
</template>
