<script setup>
import { useRead } from '@/shared/composables/request'
import ReadState from '@/shared/ui/ReadState.vue'
import { adminRead } from './api'
import { answerSources, assistantTime, failureNames, feedbackReasons, intents, modelStatuses, ratings } from './labels'

const { data, error, pending, reload } = useRead(() => 'health', (path, signal) => adminRead(path, undefined, signal))
</script>

<template>
  <header class="page-heading" data-page-enter="shell">
    <h1>客服健康状态</h1>
    <button type="button" class="button button-quiet" :disabled="pending" @click="reload">刷新状态</button>
  </header>
  <ReadState page-entrance :pending="pending" :error="error" @retry="reload">
    <template v-if="data">
    <dl class="data-list work-section" data-page-enter="body">
      <dt>模型配置</dt><dd>{{ data.modelConfigured ? '已配置' : '未配置' }}</dd>
      <dt>模型</dt><dd>{{ data.modelId || '—' }}</dd>
      <dt>模型状态</dt><dd>{{ modelStatuses[data.modelStatus] || data.modelStatus }}</dd>
      <dt>最近模型调用</dt><dd>{{ assistantTime(data.latestModelCallAt) }}</dd>
      <dt>最近失败原因</dt><dd>{{ failureNames[data.latestModelFailure] || data.latestModelFailure || '—' }}</dd>
      <dt>检查点状态</dt><dd>{{ modelStatuses[data.checkpointStatus] || data.checkpointStatus }}</dd>
      <dt>检查时间</dt><dd>{{ assistantTime(data.checkedAt) }}</dd>
    </dl>
    <section class="work-section">
      <h2>最近 7 天的客服运行</h2>
      <p v-if="data.windowStart">从 {{ assistantTime(data.windowStart) }} 起统计已结束的运行。</p>
      <p v-if="!data.runCounts?.length">这段时间没有运行记录。</p>
      <ul v-else class="records plain-list">
        <li v-for="entry in data.runCounts" :key="[entry.branch, entry.answerSource, entry.failureCategory].join('/')" data-page-enter="row">
          <strong>{{ intents[entry.branch] || '未识别分支' }} · {{ entry.total }} 次</strong>
          <p>{{ answerSources[entry.answerSource] || '旧记录或无来源' }}<template v-if="entry.failureCategory"> · {{ failureNames[entry.failureCategory] || entry.failureCategory }}</template></p>
        </li>
      </ul>
    </section>
    <section class="work-section">
      <h2>最近 7 天的答复反馈</h2>
      <p v-if="!data.feedbackCounts?.length">这段时间没有用户反馈。</p>
      <ul v-else class="records plain-list">
        <li v-for="entry in data.feedbackCounts" :key="[entry.branch, entry.knowledgeId, entry.rating, entry.reason].join('/')" data-page-enter="row">
          <strong>{{ intents[entry.branch] || '未识别分支' }} · {{ ratings[entry.rating] }} {{ entry.total }} 次</strong>
          <p>
            <RouterLink v-if="entry.knowledgeId" :to="{ name: 'admin-assistant-knowledge-edit', params: { id: entry.knowledgeId } }">知识 #{{ entry.knowledgeId }}</RouterLink>
            <span v-else>未引用知识</span><template v-if="entry.reason"> · {{ feedbackReasons[entry.reason] }}</template>
          </p>
        </li>
      </ul>
    </section>
    </template>
  </ReadState>
</template>
