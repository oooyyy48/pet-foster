<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { ApiError } from '@/shared/api/api-error'
import { formatTime } from '@/shared/lib/fields'
import { useUnreadStore } from '@/features/notifications/unread.store'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { commentOnComplaint, decideComplaint, getComplaint } from './api'
import { complaintCategories, complaintClosed, complaintStatuses } from './complaint-status'

const route = useRoute()
const unread = useUnreadStore()
const role = computed(() => route.meta.complaintRole)
const key = computed(() => [role.value, route.params.id])
const detail = useRead(key, ([role, id], signal) => getComplaint(role, id, signal), { keepDataOnReload: true })
const complaint = computed(() => detail.data.value?.complaint)
const active = computed(() => complaint.value && !complaintClosed(complaint.value.status))
const history = computed(() => detail.data.value?.history.filter((entry) => role.value === 'admin' || entry.type !== 'ADMIN_NOTE') || [])
const statusOptions = computed(() => [
  ...(complaint.value?.status === 'OPEN' ? ['IN_PROGRESS'] : []), 'RESOLVED', 'REJECTED',
])
const write = useWrite()
const comment = ref('')
const reason = ref('')
const status = ref('')
const entryNames = { INSTITUTION_RESPONSE: '机构说明', ADMIN_NOTE: '内部备注', STATUS_CHANGE: '状态更新' }
watch(key, () => { comment.value = ''; reason.value = ''; status.value = '' })
watch(statusOptions, (options) => { if (!options.includes(status.value)) status.value = '' })

function submit(decide) {
  const [actor, id] = key.value
  return write.run(async (signal) => {
    const content = decide ? reason.value : comment.value
    if (!content) throw new ApiError('COMPLAINT_CONTENT', '请填写处理内容。')
    try {
      if (decide) {
        await decideComplaint(id, { status: status.value, reason: content }, signal)
        reason.value = ''
        status.value = ''
      } else {
        await commentOnComplaint(actor, id, content, signal)
        comment.value = ''
      }
      unread.refresh()
    } finally {
      if (!signal.aborted && key.value[0] === actor && key.value[1] === id) detail.reload()
    }
  }, decide ? '处理结果已保存。' : '内容已提交。')
}
</script>
<template>
  <RouterLink v-if="role !== 'customer'" :to="{ name: role + '-complaints', query: route.query }">返回投诉列表</RouterLink>
  <h1 data-page-enter="shell">投诉详情</h1>
  <WriteState :error="write.error.value" :notice="write.notice.value" />
  <ReadState page-entrance :pending="detail.pending.value && !complaint" :error="detail.error.value" private-resource @retry="detail.reload">
    <template v-if="complaint">
      <section class="work-section" data-page-enter="body">
        <div class="page-heading"><h2>{{ complaintCategories[complaint.category] || complaint.category }}</h2><span class="order-status">{{ complaintStatuses[complaint.status] }}</span></div>
        <p>工单 {{ complaint.id }} · {{ formatTime(complaint.createdAt, 'Asia/Shanghai') }}</p>
        <p class="preserve-lines">{{ complaint.description }}</p>
        <RouterLink class="button button-quiet work-form" :to="{ name: role + '-order', params: { id: complaint.orderId } }">{{ role === 'customer' ? '返回预约详情' : '查看关联预约' }}</RouterLink>
      </section>
      <section v-if="complaintClosed(complaint.status)" class="work-section" data-page-enter="body">
        <h2>处理结论</h2><p class="preserve-lines">{{ complaint.resolution }}</p>
        <p v-if="complaint.closedAt">{{ formatTime(complaint.closedAt, 'Asia/Shanghai') }}</p>
      </section>
      <section class="work-section" data-page-enter="body">
        <h2>处理历史</h2>
        <p v-if="!history.length">暂无处理记录。</p>
        <ol v-else class="order-timeline plain-list">
          <li v-for="entry in history" :key="entry.id">
            <strong>{{ entryNames[entry.type] || entry.type }}</strong>
            <span v-if="entry.toStatus"> · {{ complaintStatuses[entry.fromStatus] }} → {{ complaintStatuses[entry.toStatus] }}</span>
            <time :datetime="entry.createdAt">{{ formatTime(entry.createdAt, 'Asia/Shanghai') }}</time>
            <p class="preserve-lines">{{ entry.content }}</p>
          </li>
        </ol>
      </section>
      <template v-if="active && role !== 'customer'">
        <form v-if="role === 'admin'" class="work-section work-form" @submit.prevent="submit(true)">
          <h2>推进或仲裁</h2>
          <fieldset class="form-reset" :disabled="write.pending.value || detail.pending.value">
            <label class="form-field compact-field">处理状态<select v-model="status" required><option value="" disabled>请选择</option><option v-for="value in statusOptions" :key="value" :value="value">{{ complaintStatuses[value] }}</option></select></label>
            <label class="form-field">处理理由<textarea v-model.trim="reason" required maxlength="4000" rows="4" /></label>
            <button type="submit" class="button button-primary">保存处理结果</button>
          </fieldset>
        </form>
        <form class="work-section work-form" @submit.prevent="submit(false)">
          <h2>{{ role === 'admin' ? '添加内部备注' : '提交机构说明' }}</h2>
          <fieldset class="form-reset" :disabled="write.pending.value || detail.pending.value">
            <label class="form-field">{{ role === 'admin' ? '内部备注内容' : '说明内容' }}<textarea v-model.trim="comment" required maxlength="4000" rows="4" /></label>
            <button type="submit" class="button button-quiet">{{ role === 'admin' ? '保存内部备注' : '提交说明' }}</button>
          </fieldset>
        </form>
      </template>
    </template>
  </ReadState>
</template>
