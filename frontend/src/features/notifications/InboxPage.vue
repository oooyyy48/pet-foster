<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useSessionStore } from '@/features/auth/session.store'
import { useUnreadStore } from './unread.store'
import { useRead, useWrite } from '@/shared/composables/request'
import { formatTime, pageNumber } from '@/shared/lib/fields'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { listNotifications, markRead } from './api'
import { notificationTarget } from './targets'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const unread = useUnreadStore()
const filter = computed(() => ({ unreadOnly: route.query.unread === '1', page: pageNumber(route.query.page) }))
const inbox = useRead(filter, listNotifications, { keepDataOnReload: true })
const write = useWrite()
const toPage = (page) => ({ query: { unread: filter.value.unreadOnly ? '1' : undefined, page } })
const target = (entry) => notificationTarget(session.account?.role, entry)
function refresh() {
  inbox.reload()
  unread.refresh()
}
function read(entry, open) {
  return write.run(async (signal) => {
    if (!entry.readAt) {
      await markRead(entry.id, signal)
      refresh()
    }
    if (open && target(entry)) await router.push(target(entry))
  })
}
</script>

<template>
  <header class="page-heading" data-page-enter="shell"><h1>站内通知</h1><button class="button button-quiet" type="button" :disabled="inbox.pending.value" @click="refresh">刷新通知</button></header>
  <label class="form-field compact-field" data-page-enter="shell">显示范围
    <select :value="filter.unreadOnly ? '1' : ''" @change="router.push({ query: { unread: $event.target.value || undefined } })">
      <option value="">全部通知</option><option value="1">仅未读</option>
    </select>
  </label>
  <WriteState :error="write.error.value" />
  <ReadState page-entrance :pending="inbox.pending.value && !inbox.data.value" :error="inbox.error.value" @retry="refresh">
    <StatusBlock v-if="!inbox.data.value?.items.length" :title="filter.unreadOnly ? '暂无未读通知' : '暂无站内通知'" />
    <ul v-else class="records plain-list">
      <li v-for="entry in inbox.data.value.items" :key="entry.id" :data-notification-id="entry.id" data-page-enter="row">
        <div class="page-heading"><h2>{{ entry.title }}</h2><span class="order-status">{{ entry.readAt ? '已读' : '未读' }}</span></div>
        <p class="preserve-lines">{{ entry.content }}</p>
        <p><time :datetime="entry.createdAt">{{ formatTime(entry.createdAt, 'Asia/Shanghai') }}</time></p>
        <div class="actions">
          <RouterLink v-if="target(entry) && entry.readAt" class="button button-quiet" :to="target(entry)">查看详情</RouterLink>
          <button v-else-if="target(entry)" class="button button-quiet" type="button" :disabled="write.pending.value || inbox.pending.value" @click="read(entry, true)">查看详情</button>
          <button v-if="!entry.readAt" class="button button-quiet" type="button" :disabled="write.pending.value || inbox.pending.value" @click="read(entry, false)">标记已读</button>
        </div>
      </li>
    </ul>
    <PageLinks v-if="inbox.data.value" :result="inbox.data.value" :to-page="toPage" />
  </ReadState>
</template>
