<script setup>
import { useRoute } from 'vue-router'
import { useRead } from '@/shared/composables/request'
import ReadState from '@/shared/ui/ReadState.vue'
import { adminRead } from './api'
import { answerSources, assistantTime, failureNames, intents, runStatuses } from './labels'

const id = useRoute().params.id
const { data, error, pending, reload } = useRead(() => id, (value, signal) => adminRead('runs/' + value, undefined, signal))
</script>

<template>
  <RouterLink :to="{ name: 'admin-assistant-runs' }">返回运行记录</RouterLink>
  <header class="page-heading" data-page-enter="shell">
    <h1>客服运行 {{ id }}</h1>
    <button type="button" class="button button-quiet" :disabled="pending" @click="reload">刷新运行</button>
  </header>
  <ReadState page-entrance :pending="pending" :error="error" @retry="reload">
    <dl v-if="data" class="data-list work-section" data-page-enter="body">
      <dt>会话</dt><dd><RouterLink :to="{ name: 'admin-assistant-conversation', params: { id: data.conversationId } }">会话 {{ data.conversationId }}</RouterLink></dd>
      <dt>运行状态</dt><dd>{{ runStatuses[data.status] }}</dd>
      <dt>咨询类型</dt><dd>{{ intents[data.intent] || '待识别' }}</dd>
      <dt>处理分支</dt><dd>{{ data.branch || '—' }}</dd>
      <dt>答复来源</dt><dd>{{ answerSources[data.answerSource] || '—' }}</dd>
      <template v-if="data.knowledgeId">
        <dt>引用知识</dt><dd><RouterLink :to="{ name: 'admin-assistant-knowledge-edit', params: { id: data.knowledgeId } }">知识 #{{ data.knowledgeId }}</RouterLink></dd>
        <dt>引用版本时间</dt><dd>{{ assistantTime(data.knowledgeUpdatedAt) }}</dd>
      </template>
      <dt>模型</dt><dd>{{ data.modelId || '—' }}</dd>
      <dt>工作流运行 ID</dt><dd>{{ data.graphRunId || '—' }}</dd>
      <dt>开始时间</dt><dd>{{ assistantTime(data.startedAt) }}</dd>
      <dt>结束时间</dt><dd>{{ assistantTime(data.finishedAt) }}</dd>
      <dt>耗时</dt><dd>{{ data.durationMs == null ? '—' : data.durationMs + ' 毫秒' }}</dd>
      <dt>失败分类</dt><dd>{{ failureNames[data.failureCategory] || data.failureCategory || '—' }}</dd>
      <dt>错误摘要</dt><dd>{{ data.errorSummary || '—' }}</dd>
    </dl>
  </ReadState>
</template>
