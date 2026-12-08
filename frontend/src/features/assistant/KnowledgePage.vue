<script setup>
import { reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { ApiError } from '@/shared/api/api-error'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { adminRead, saveKnowledge, setKnowledgeEnabled } from './api'
import { assistantTime } from './labels'

const route = useRoute()
const router = useRouter()
const id = route.params.id
const item = useRead(() => id, (value, signal) => value ? adminRead('knowledge/' + value, undefined, signal) : null)
const save = useWrite()
const toggle = useWrite()
const confirming = ref(false)
const toggleReason = ref('')
const form = reactive({ category: '', question: '', answer: '', keywords: '', enabled: true, reason: '' })

watch(item.data, (value) => {
  if (value) Object.assign(form, {
    category: value.category, question: value.question, answer: value.answer, keywords: value.keywords || '',
    enabled: value.enabled, reason: '',
  })
})

function submit() {
  return save.run(async (signal) => {
    const { category, question, answer, keywords, enabled, reason } = form
    const data = { category: category.trim(), question: question.trim(), answer: answer.trim(),
      keywords: keywords.trim(), enabled, reason: reason.trim() }
    if (!data.category || !data.question || !data.answer || !data.reason) {
      throw new ApiError('INVALID_KNOWLEDGE', '请填写分类、问题、答复和变更理由。')
    }
    const updated = await saveKnowledge(id, data, signal)
    if (signal.aborted) return
    if (id) item.data.value = updated
    else await router.replace({ name: 'admin-assistant-knowledge-edit', params: { id: updated.id } })
  }, '知识已保存。')
}

function changeStatus() {
  return toggle.run(async (signal) => {
    const reason = toggleReason.value.trim()
    if (!reason) throw new ApiError('REASON_REQUIRED', '请填写启停理由。')
    const updated = await setKnowledgeEnabled(id, { enabled: !item.data.value.enabled, reason }, signal)
    if (signal.aborted) return
    item.data.value = updated
    confirming.value = false
    toggleReason.value = ''
  }, '启用状态已更新。')
}
</script>

<template>
  <RouterLink :to="{ name: 'admin-assistant-knowledge' }">返回知识库</RouterLink>
  <header class="page-heading" data-page-enter="shell"><h1>{{ route.meta.title }}</h1></header>
  <ReadState page-entrance :pending="item.pending.value" :error="item.error.value" @retry="item.reload">
    <form class="work-section work-form" data-page-enter="body" @submit.prevent="submit">
      <fieldset class="form-reset" :disabled="save.pending.value || confirming">
        <div class="field-grid">
          <label class="form-field">分类<input v-model="form.category" required maxlength="64" /></label>
          <label class="form-field">问题<input v-model="form.question" required maxlength="255" /></label>
          <label class="form-field field-wide">答复<textarea v-model="form.answer" required maxlength="2000" rows="6" /></label>
          <label class="form-field field-wide">关键词（选填，用逗号分隔）<input v-model="form.keywords" maxlength="512" /></label>
          <label class="form-field field-wide">变更理由<textarea v-model="form.reason" required maxlength="1000" rows="2" /></label>
          <label v-if="!id"><input v-model="form.enabled" type="checkbox" /> 创建后启用</label>
        </div>
        <button class="button button-primary" type="submit">保存知识</button>
      </fieldset>
      <WriteState :error="save.error.value" :notice="save.notice.value" />
    </form>
    <section v-if="item.data.value" class="work-section">
      <h2>启用状态</h2>
      <p>{{ item.data.value.enabled ? '已启用' : '已停用' }} · 更新于 {{ assistantTime(item.data.value.updatedAt) }}</p>
      <button v-if="!confirming" type="button" class="button button-quiet" :disabled="save.pending.value" @click="confirming = true">
        {{ item.data.value.enabled ? '停用知识' : '启用知识' }}
      </button>
      <form v-else class="work-form" @submit.prevent="changeStatus">
        <label class="form-field assistant-field">启停理由<textarea v-model="toggleReason" required maxlength="1000" rows="2" /></label>
        <div class="actions assistant-actions">
          <button type="submit" class="button button-primary" :disabled="toggle.pending.value">{{ item.data.value.enabled ? '确认停用' : '确认启用' }}</button>
          <button type="button" class="button button-quiet" :disabled="toggle.pending.value" @click="confirming = false; toggleReason = ''; toggle.error.value = null">取消</button>
        </div>
      </form>
      <WriteState :error="toggle.error.value" :notice="toggle.notice.value" />
    </section>
  </ReadState>
</template>
