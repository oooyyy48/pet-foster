<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead } from '@/shared/composables/request'
import { pageNumber } from '@/shared/lib/fields'
import { offsetDateTimes } from '@/shared/lib/zoned-time'
import PageLinks from '@/shared/ui/PageLinks.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { adminRead } from './api'
import { assistantTime, failureNames, intents, runStatuses, sessionStatuses } from './labels'

const route = useRoute()
const router = useRouter()
const path = route.meta.assistantList
const knowledge = path === 'knowledge'
const runs = path === 'runs'
const filters = knowledge ? { category: '', enabled: '' } : {
  ...(!runs && { status: '' }),
  intent: '',
  [runs ? 'status' : 'runStatus']: '',
  ...(runs && { conversationId: '' }),
  from: '',
  to: '',
}
const draft = ref({ ...filters })
const error = ref('')
const timeZone = 'Asia/Shanghai'
const query = computed(() => Object.fromEntries(Object.keys(filters)
  .filter((key) => typeof route.query[key] === 'string' && route.query[key])
  .map((key) => [key, route.query[key]])))
const params = computed(() => {
  const values = { ...query.value, page: pageNumber(route.query.page) }
  for (const key of ['from', 'to']) {
    if (values[key]) values[key] = offsetDateTimes(values[key], timeZone)[0]
  }
  return values
})
const result = useRead(params, (values, signal) => adminRead(path, values, signal))
const page = computed(() => result.data.value)
const stateFilters = knowledge ? [{ key: 'enabled', label: '启用状态', options: { true: '已启用', false: '已停用' } }] : [
  ...(!runs ? [{ key: 'status', label: '会话状态', options: sessionStatuses }] : []),
  { key: 'intent', label: '咨询类型', options: intents },
  { key: runs ? 'status' : 'runStatus', label: '运行状态', options: runStatuses },
]

watch(query, (value) => {
  draft.value = { ...filters, ...value }
  error.value = ''
}, { immediate: true })

function search() {
  const values = Object.fromEntries(Object.entries(draft.value)
    .filter(([, value]) => value.trim()).map(([key, value]) => [key, value.trim()]))
  if (values.from && values.to && values.from >= values.to) {
    error.value = '结束时间须晚于开始时间。'
    return
  }
  error.value = ''
  router.push({ query: values })
}
</script>

<template>
  <header class="page-heading" data-page-enter="shell">
    <h1>{{ route.meta.title }}</h1>
    <RouterLink v-if="knowledge" class="button button-primary" :to="{ name: 'admin-assistant-knowledge-new' }">新建知识</RouterLink>
  </header>
  <form class="work-section work-form" data-page-enter="shell" @submit.prevent="search">
    <div class="field-grid">
      <label v-if="knowledge" class="form-field">分类<input v-model="draft.category" maxlength="64" /></label>
      <label v-for="field in stateFilters" :key="field.key" class="form-field">{{ field.label }}
        <select v-model="draft[field.key]">
          <option value="">全部</option>
          <option v-for="(label, value) in field.options" :key="value" :value="value">{{ label }}</option>
        </select>
      </label>
      <label v-if="runs" class="form-field">会话 ID
        <input v-model="draft.conversationId" inputmode="numeric" pattern="[1-9][0-9]*" maxlength="19" />
      </label>
      <template v-if="!knowledge">
        <label class="form-field">开始时间（北京时间，含）<input v-model="draft.from" type="datetime-local" /></label>
        <label class="form-field">结束时间（北京时间，不含）<input v-model="draft.to" type="datetime-local" /></label>
      </template>
    </div>
    <p v-if="error" class="form-error" role="alert">{{ error }}</p>
    <div class="actions assistant-actions">
      <button class="button button-primary" type="submit">筛选</button>
      <button class="button button-quiet" type="button" @click="draft = { ...filters }; search()">清空筛选</button>
    </div>
  </form>

  <ReadState page-entrance :pending="result.pending.value" :error="result.error.value" @retry="result.reload">
    <StatusBlock v-if="!page?.items.length" title="没有符合条件的记录" />
    <ul v-else class="records plain-list work-section">
      <li v-for="item in page.items" :key="item.id" data-page-enter="row">
        <div v-if="knowledge" class="inline-row">
          <div>
            <RouterLink :to="{ name: 'admin-assistant-knowledge-edit', params: { id: item.id } }">{{ item.question }}</RouterLink>
            <p>{{ item.category }} · 更新于 {{ assistantTime(item.updatedAt) }}</p>
          </div>
          <span class="order-status">{{ item.enabled ? '已启用' : '已停用' }}</span>
        </div>
        <div v-else-if="runs" class="inline-row">
          <div>
            <RouterLink :to="{ name: 'admin-assistant-run', params: { id: item.id } }">运行 {{ item.id }}</RouterLink>
            <p>会话 {{ item.conversationId }} · {{ intents[item.intent] || '待识别' }} · {{ assistantTime(item.startedAt) }}</p>
            <p v-if="item.failureCategory">{{ failureNames[item.failureCategory] || item.failureCategory }}</p>
          </div>
          <span class="order-status">{{ runStatuses[item.status] }}</span>
        </div>
        <div v-else class="inline-row">
          <div>
            <RouterLink :to="{ name: 'admin-assistant-conversation', params: { id: item.id } }">会话 {{ item.id }}</RouterLink>
            <p>{{ intents[item.latestIntent] || '暂无咨询' }} · {{ assistantTime(item.lastMessageAt || item.createdAt) }}</p>
          </div>
          <span class="order-status">{{ sessionStatuses[item.status] }}{{ item.latestRunStatus ? ' · ' + runStatuses[item.latestRunStatus] : '' }}</span>
        </div>
      </li>
    </ul>
    <PageLinks v-if="page" :result="page" :to-page="(number) => ({ query: { ...query, page: number } })" />
  </ReadState>
</template>
