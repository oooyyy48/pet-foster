<script setup>
import { onMounted, onUnmounted, ref, watch } from 'vue'
import { ChevronRight, ClipboardList, EyeOff, Flag, MessageSquareReply, RotateCcw, Star, Store } from 'lucide-vue-next'
import { formatTime } from '@/shared/lib/fields'
import { reviewStatuses, reportStatuses } from './review-status'

const props = defineProps({ item: { type: Object, required: true }, admin: Boolean })
defineEmits(['act'])
const expanded = ref(false)
const content = ref(null)
const reply = ref(null)
const truncated = ref(false)
let observer
function measure() {
  if (!expanded.value) {
    truncated.value = [content.value, reply.value].some(el => el && el.scrollHeight > el.clientHeight + 1)
  }
}
onMounted(() => {
  observer = new ResizeObserver(measure)
  observer.observe(content.value)
  if (reply.value) observer.observe(reply.value)
})
watch(reply, (current, previous) => {
  if (previous) observer?.unobserve(previous)
  if (current) observer?.observe(current)
})
watch([expanded, () => props.item.content, () => props.item.reply], measure, { flush: 'post' })
onUnmounted(() => observer?.disconnect())
const date = value => formatTime(value, 'Asia/Shanghai')
</script>

<template>
  <li class="rv-entry" :class="{ 'rv-urgent': admin && item.reportStatus === 'PENDING', 'rv-clamped': !expanded }">
    <div class="rv-person">
      <span class="rv-avatar" aria-hidden="true">{{ Array.from(item.nickname || '宠')[0] }}</span>
      <div class="rv-identity">
        <strong>{{ item.nickname || '宠物主人' }}</strong>
        <span class="rv-stars" role="img" :aria-label="`${item.stars} / 5 分`">
          <Star v-for="n in 5" :key="n" :class="{ filled: n <= item.stars }" />
        </span>
        <time class="rv-meta" :datetime="item.createdAt">{{ date(item.createdAt) }}</time>
      </div>
      <span v-if="admin || item.status === 'HIDDEN'" class="rv-badge" :data-tone="item.status">{{ reviewStatuses[item.status] }}</span>
      <span v-else class="rv-badge" :data-tone="item.reply ? 'done' : 'pending'">{{ item.reply ? '已回复' : '待回复' }}</span>
    </div>
    <div class="rv-thread">
      <div v-if="admin" class="rv-store"><Store :size="15" aria-hidden="true" />{{ item.institutionName }}</div>
      <p ref="content" class="rv-content">{{ item.content }}</p>
      <div v-if="item.status === 'HIDDEN'" class="rv-note rv-hidden">
        <strong>已被平台下架</strong><p v-if="item.hiddenReason">{{ item.hiddenReason }}</p>
      </div>
      <div v-else-if="item.reportStatus === 'PENDING'" class="rv-note rv-report">
        <strong>{{ admin ? '待处理举报' : reportStatuses.PENDING }}</strong>
        <time v-if="item.reportCreatedAt" :datetime="item.reportCreatedAt">{{ date(item.reportCreatedAt) }}</time>
        <p>{{ admin ? item.reportReason : '下架申请已提交，等待平台核查。' }}</p>
      </div>
      <p v-else-if="!admin && item.reportStatus === 'DISMISSED'" class="rv-meta">{{ reportStatuses.DISMISSED }}，评价继续展示。</p>
      <div v-if="item.reply" class="rv-note rv-reply">
        <strong>机构回复</strong>
        <time v-if="item.repliedAt" :datetime="item.repliedAt">{{ date(item.repliedAt) }}</time>
        <p ref="reply">{{ item.reply }}</p>
      </div>
      <button v-if="truncated || expanded" type="button" class="rv-more" :aria-expanded="expanded" @click="expanded = !expanded">
        {{ expanded ? '收起内容' : '展开全文' }}
      </button>
      <footer class="rv-footer">
        <RouterLink v-if="item.orderId" class="rv-order"
          :to="{ name: admin ? 'admin-order' : 'institution-order', params: { id: item.orderId } }">
          <ClipboardList :size="17" aria-hidden="true" />
          <span>查看关联订单 #{{ item.orderId }}</span>
          <ChevronRight :size="16" aria-hidden="true" />
        </RouterLink>
        <div class="rv-actions">
          <template v-if="admin">
            <button v-if="item.reportStatus === 'PENDING'" type="button" class="button button-quiet" @click="$emit('act', 'DISMISS_REPORTS')">驳回举报</button>
            <button v-if="item.status === 'VISIBLE'" type="button" class="button rv-hide" @click="$emit('act', 'HIDE')">
              <EyeOff :size="15" aria-hidden="true" />下架评价
            </button>
            <button v-else type="button" class="button button-primary" @click="$emit('act', 'RESTORE')">
              <RotateCcw :size="15" aria-hidden="true" />恢复展示
            </button>
          </template>
          <template v-else>
            <button v-if="item.status === 'VISIBLE' && item.reportStatus !== 'PENDING'" type="button" class="button rv-flag" @click="$emit('act', 'REPORT')">
              <Flag :size="15" aria-hidden="true" />申请下架
            </button>
            <button v-if="!item.reply" type="button" class="button button-primary" @click="$emit('act', 'REPLY')">
              <MessageSquareReply :size="16" aria-hidden="true" />回复评价
            </button>
          </template>
        </div>
      </footer>
    </div>
  </li>
</template>
