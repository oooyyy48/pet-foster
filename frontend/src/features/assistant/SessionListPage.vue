<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { pageNumber } from '@/shared/lib/fields'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { listSessions, createSession } from './api'
import { assistantTime, intents, sessionStatuses } from './labels'

const route = useRoute()
const router = useRouter()
const page = computed(() => pageNumber(route.query.page))
const sessions = useRead(page, listSessions)
const create = useWrite()
function start() {
  return create.run(async (signal) => {
    const session = await createSession(signal)
    if (!signal.aborted) await router.push({ name: 'customer-assistant-chat', params: { id: session.id } })
  })
}
</script>
<template>
  <header class="page-heading" data-page-enter="shell">
    <h1>AI 客服</h1>
    <button type="button" class="button button-primary" :disabled="create.pending.value" @click="start">新建会话</button>
  </header>
  <p>查询本人预约进度，或了解入住准备、取消与退款办理方式。</p>
  <WriteState :error="create.error.value" />
  <ReadState page-entrance :pending="sessions.pending.value" :error="sessions.error.value" @retry="sessions.reload">
    <StatusBlock v-if="!sessions.data.value?.items.length" title="暂无客服会话" message="新建会话后即可提问。" />
    <ul v-else class="records plain-list work-section">
      <li v-for="session in sessions.data.value.items" :key="session.id" class="page-heading" data-page-enter="row">
        <div><RouterLink :to="{ name: 'customer-assistant-chat', params: { id: session.id } }">会话 {{ session.id }}</RouterLink>
          <p>{{ assistantTime(session.lastMessageAt || session.createdAt) }}<template v-if="session.latestIntent"> · {{ intents[session.latestIntent] }}</template></p></div>
        <span class="order-status">{{ sessionStatuses[session.status] }}</span>
      </li>
    </ul>
    <PageLinks v-if="sessions.data.value" :result="sessions.data.value" :to-page="(page) => ({ query: { page } })" />
  </ReadState>
</template>
