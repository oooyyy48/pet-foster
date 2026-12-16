<script setup>
import { computed } from 'vue'
import { ArrowUpRight, ChevronDown, CircleCheck, ClipboardCheck, MessageSquare, RotateCcw, TriangleAlert } from 'lucide-vue-next'
import { complaintCategories, complaintStatuses } from '@/features/community/complaint-status'
import { exceptions } from '@/features/orders/exceptions'
import { formatTime } from '@/shared/lib/fields'
import ReadState from '@/shared/ui/ReadState.vue'
import { formatQueueAge } from './metrics'

const props = defineProps({
  snapshot: { type: Object, default: null },
  pending: Boolean,
  error: { type: Object, default: null },
})
defineEmits(['retry'])

const queues = [
  {
    key: 'pendingInstitutions', preview: 'institutionReviews', label: '待审核机构', action: '查看机构审核',
    icon: ClipboardCheck, route: 'admin-institution-reviews', detail: 'admin-institution-review', query: { status: 'PENDING' },
  },
  {
    key: 'pendingRefunds', preview: 'refunds', label: '待审退款', action: '查看退款审核',
    icon: RotateCcw, route: 'admin-refunds', detail: 'admin-refund', query: { status: 'PENDING' },
  },
  {
    key: 'openComplaints', preview: 'complaints', label: '未结投诉', action: '查看未结投诉',
    icon: MessageSquare, route: 'admin-complaints', detail: 'admin-complaint', query: { unresolved: 'true' },
  },
]
const overview = computed(() => props.snapshot?.overview)
const counts = computed(() => props.snapshot?.orderExceptions)
const exceptionsPresent = computed(() => Object.keys(exceptions).some(key => counts.value?.[key] > 0))
const queuesEmpty = computed(() => queues.every(({ key }) => overview.value?.[key] === 0))

function previewLabel(queue, item) {
  if (queue.preview === 'complaints') return `${complaintCategories[item.label] || item.label} · 工单 ${item.id}`
  return item.label || `记录 ${item.id}`
}
</script>

<template>
  <section class="admin-dash-queue" aria-labelledby="dash-queue-title">
    <header class="admin-dash-section-head" data-page-enter="shell">
      <h2 id="dash-queue-title">当前待办</h2>
      <p>全平台 · 不受日期和机构筛选影响</p>
      <p v-if="snapshot" class="admin-dash-as-of">更新于 <time :datetime="snapshot.generatedAt">{{ formatTime(snapshot.generatedAt, snapshot.timeZone) }}</time></p>
    </header>
    <template v-if="overview">
      <div v-if="error" class="admin-dash-notice">
        <p role="status">待办刷新失败，仍显示上次成功读取的数据。</p>
        <button class="button button-quiet" type="button" @click="$emit('retry')">重试待办</button>
      </div>
      <p v-if="queuesEmpty && counts && !exceptionsPresent" class="admin-dash-empty" role="status"><CircleCheck :size="17" aria-hidden="true" />当前没有待处理事项。</p>
      <p v-else-if="queuesEmpty" class="admin-dash-empty" role="status"><CircleCheck :size="17" aria-hidden="true" />当前没有待审机构、待审退款或未结投诉。</p>
      <ul class="admin-dash-queue-list">
        <li v-for="queue in queues" :key="queue.key" data-page-enter="row">
          <RouterLink :to="{ name: queue.route, query: queue.query }" class="admin-dash-queue-link"
            :class="{ 'has-backlog': overview[queue.key] > 0 }">
            <component :is="queue.icon" class="admin-dash-queue-icon" :size="22" aria-hidden="true" />
            <span>{{ queue.label }}</span>
            <strong>{{ overview[queue.key] }}</strong>
            <span class="admin-dash-queue-action">{{ queue.action }} <ArrowUpRight :size="14" aria-hidden="true" /></span>
          </RouterLink>
        </li>
      </ul>
      <details v-if="snapshot.todos && !queuesEmpty" class="admin-dash-queue-details">
        <summary>
          <span>查看最早待办 <small>每类最多 3 条</small></span>
          <ChevronDown :size="16" aria-hidden="true" />
        </summary>
        <div class="admin-dash-queue-previews">
          <section v-for="queue in queues" :key="queue.key" :aria-labelledby="`oldest-${queue.key}`">
            <h3 :id="`oldest-${queue.key}`">{{ queue.label }}</h3>
            <ul v-if="snapshot.todos[queue.preview]?.length">
              <li v-for="entry in snapshot.todos[queue.preview]" :key="entry.id">
                <RouterLink :to="{ name: queue.detail, params: { id: entry.id }, query: queue.query }">
                  <span :class="{ 'record-number': queue.preview === 'refunds' }">{{ previewLabel(queue, entry) }}</span><ArrowUpRight :size="13" aria-hidden="true" />
                </RouterLink>
                <p>
                  <template v-if="queue.preview === 'complaints'">{{ complaintStatuses[entry.status] }} · 未结 </template>
                  <template v-else>已等待 </template>
                  <span :title="`进入队列：${formatTime(entry.queuedAt, snapshot.timeZone)}`">{{ formatQueueAge(entry.waitSeconds) }}</span>
                </p>
              </li>
            </ul>
            <p v-else class="admin-dash-no-preview">该队列暂无待办。</p>
          </section>
        </div>
      </details>

      <div class="admin-dash-exceptions">
        <h3><TriangleAlert :size="16" aria-hidden="true" />异常订单</h3>
        <ul class="admin-dash-exception-list">
          <li v-for="(label, exception) in exceptions" :key="exception">
            <RouterLink :to="{ name: 'admin-orders', query: { exception } }"
              :class="{ 'has-backlog': counts?.[exception] > 0 }">
              <span>{{ label }}</span>
              <strong v-if="counts">{{ counts[exception] }} 单</strong>
              <ArrowUpRight :size="14" aria-hidden="true" />
            </RouterLink>
          </li>
        </ul>
        <p class="admin-dash-exception-note">
          {{ !counts ? '异常计数暂不可用，可打开对应列表。' : exceptionsPresent ? '同一订单可能符合多个异常类别。' : '当前没有异常订单。' }}
        </p>
      </div>
    </template>
    <ReadState v-else :pending="pending" :error="error" @retry="$emit('retry')" />
  </section>
</template>
