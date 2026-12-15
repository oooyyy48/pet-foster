<script setup>
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { Bell, CheckCheck, RefreshCw, ChevronRight } from 'lucide-vue-next'
import { useRead, useWrite } from '@/shared/composables/request'
import { useSessionStore } from '@/features/auth/session.store'
import { notificationTarget } from '@/features/notifications/targets'
import { listNotifications, markRead } from '@/features/notifications/api'
import { formatTime } from '@/shared/lib/fields'
import { http } from '@/shared/api/http'
import { useMessages } from './message.store'

const session = useSessionStore(), store = useMessages(), router = useRouter()
const unreadOnly = ref(false), page = ref(1), category = ref('')
const categories = { ORDER_STATUS: '订单状态', HEALTH_ABNORMAL: '健康异常', COMPLAINT: '投诉进展',
  INSTITUTION_REVIEW: '机构审核', SERVICE_CAPACITY: '档期提醒', REVIEW: '寄养评价', REVIEW_REPLY: '评价回复', REVIEW_REPORT: '评价举报' }
const filter = computed(() => ({ page: page.value, unreadOnly: unreadOnly.value, category: category.value || undefined }))
const { data, error, pending, reload } = useRead(filter, listNotifications, { keepDataOnReload: true })
const write = useWrite()
watch([unreadOnly, category], () => { page.value = 1 })
watch(data, value => { if (value && !value.items.length && page.value > 1) page.value-- })
watch(() => store.notices, reload)
const target = entry => notificationTarget(session.account?.role, entry)
function read(entry, jump = false) {
  write.run(async signal => {
    if (!entry) await http.patch('/notifications/read-all', undefined, { signal })
    else if (!entry.readAt) await markRead(entry.id, signal)
    if (signal.aborted) return
    store.refresh()
    reload()
    if (jump && target(entry)) {
      store.close()
      await router.push(target(entry))
    }
  })
}
</script>

<template>
  <header class="mc-head"><span class="mc-avatar mc-bell"><Bell :size="20" /></span><h2>站内通知</h2>
    <button class="mc-icon" type="button" aria-label="刷新通知" :disabled="pending" @click="reload"><RefreshCw :size="16" /></button>
  </header>
  <div class="mc-filters">
    <select v-model="category" aria-label="通知分类"><option value="">全部类型</option><option v-for="(label, key) in categories" :key="key" :value="key">{{ label }}</option></select>
    <label><input v-model="unreadOnly" type="checkbox" />仅未读</label>
    <button type="button" :disabled="write.pending.value" @click="read(null)"><CheckCheck :size="16" />一键已读</button>
  </div>
  <div class="mc-scroll mc-notices">
    <p v-if="error || write.error.value" role="alert">{{ (error || write.error.value).message }}</p>
    <p v-else-if="!data?.items.length" class="mc-empty"><Bell :size="30" />{{ pending ? '读取通知中…' : unreadOnly ? '暂无未读通知' : '暂无站内通知' }}</p>
    <article v-for="entry in data?.items" :key="entry.id" :data-notification-id="entry.id" :class="{ fresh: !entry.readAt }">
      <small>{{ categories[entry.category] || '平台通知' }} · {{ formatTime(entry.createdAt,'Asia/Shanghai') }}</small>
      <h3>{{ entry.title }}</h3><p>{{ entry.content }}</p>
      <footer><button v-if="target(entry)" type="button" @click="read(entry,true)">查看详情<ChevronRight :size="14" /></button>
        <button v-if="!entry.readAt" type="button" @click="read(entry)">标记已读</button><small v-else>已读</small>
      </footer>
    </article>
    <footer v-if="data && (page > 1 || data.total > data.pageSize)">
      <button type="button" :disabled="page === 1" @click="page--">上一页</button>第 {{ page }} 页
      <button type="button" :disabled="page * data.pageSize >= data.total" @click="page++">下一页</button>
    </footer>
  </div>
</template>
