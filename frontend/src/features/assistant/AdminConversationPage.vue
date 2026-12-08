<script setup>
import { ref, shallowRef } from 'vue'
import { useRoute } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { ApiError } from '@/shared/api/api-error'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { adminRead, readPrivateMessages } from './api'
import { assistantTime, intents, mergeMessages, runStatuses, sessionStatuses } from './labels'
import MessageList from './MessageList.vue'

const id = useRoute().params.id
const summary = useRead(() => id, (value, signal) => adminRead('conversations/' + value, undefined, signal))
const read = useWrite()
const reason = ref('')
const approvedReason = ref('')
const page = shallowRef(null)
const items = shallowRef([])

function hideMessages() {
  page.value = null
  items.value = []
  approvedReason.value = ''
  reason.value = ''
}

function reveal(number) {
  return read.run(async (signal) => {
    const enteredReason = (number === 1 ? reason.value : approvedReason.value).trim()
    if (!enteredReason) throw new ApiError('REASON_REQUIRED', '请填写查看理由。')
    try {
      const result = await readPrivateMessages(id, number, enteredReason, signal)
      if (signal.aborted) return
      page.value = result
      approvedReason.value = enteredReason
      reason.value = ''
      items.value = mergeMessages(number === 1 ? [] : items.value, result.items)
    } catch (error) {
      if (error.status === 403) hideMessages()
      throw error
    }
  })
}
</script>

<template>
  <RouterLink :to="{ name: 'admin-assistant-conversations' }">返回会话摘要</RouterLink>
  <header class="page-heading" data-page-enter="shell"><h1>客服会话 {{ id }}</h1></header>
  <ReadState page-entrance :pending="summary.pending.value" :error="summary.error.value" @retry="summary.reload">
    <section v-if="summary.data.value" class="work-section" data-page-enter="body">
      <h2>会话摘要</h2>
      <dl class="data-list">
        <dt>会话状态</dt><dd>{{ sessionStatuses[summary.data.value.status] }}</dd>
        <dt>最近咨询类型</dt><dd>{{ intents[summary.data.value.latestIntent] || '—' }}</dd>
        <dt>最近运行状态</dt><dd>{{ runStatuses[summary.data.value.latestRunStatus] || '—' }}</dd>
        <dt>创建时间</dt><dd>{{ assistantTime(summary.data.value.createdAt) }}</dd>
        <dt>最近消息时间</dt><dd>{{ assistantTime(summary.data.value.lastMessageAt) }}</dd>
      </dl>
      <RouterLink :to="{ name: 'admin-assistant-runs', query: { conversationId: id } }">查看该会话的运行记录</RouterLink>
    </section>
    <section class="work-section">
      <h2>消息正文</h2>
      <p>查看消息需要专门权限。每次读取都会记录查看理由和审计日志。</p>
      <form v-if="!page" class="work-form" @submit.prevent="reveal(1)">
        <label class="form-field assistant-field">查看理由<textarea v-model="reason" required maxlength="1000" rows="2" /></label>
        <button class="button button-primary" type="submit" :disabled="read.pending.value">查看消息正文</button>
      </form>
      <template v-else>
        <div class="actions assistant-actions">
          <button v-if="page.page < 100000 && page.page * page.pageSize < page.total" type="button" class="button button-quiet"
            :disabled="read.pending.value" @click="reveal(page.page + 1)">加载更早消息</button>
          <button type="button" class="button button-quiet" :disabled="read.pending.value" @click="hideMessages">隐藏消息正文</button>
        </div>
        <MessageList v-if="items.length" :items="items" />
        <p v-else>该会话暂无消息。</p>
      </template>
      <p v-if="read.error.value?.status === 403" class="form-error" role="alert">当前管理员没有客服消息明文查看权限（403）。</p>
      <WriteState v-else :error="read.error.value" />
    </section>
  </ReadState>
</template>
