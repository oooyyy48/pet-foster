<script setup>
import { computed, nextTick, ref } from 'vue'
import { X } from 'lucide-vue-next'
import { useWrite } from '@/shared/composables/request'
import WriteState from '@/shared/ui/WriteState.vue'
import { decideAdminReview, replyToReview, reportReview } from './api'

const emit = defineEmits(['completed'])
const actions = {
  REPLY: { title: '回复评价', label: '回复内容', submit: '发布回复', hint: '每条评价只能回复一次，发布后无法修改。', success: '回复已发布。' },
  REPORT: { title: '申请下架', label: '申请下架原因', submit: '提交下架申请', hint: '请说明需要核查的事实。审核期间评价仍会展示。', success: '下架申请已提交，平台会尽快核查。' },
  HIDE: { title: '下架评价', hint: '评价将停止公开展示，并重新计算机构评分。', success: '评价已下架。' },
  RESTORE: { title: '恢复展示', hint: '评价将重新公开，并计入机构评分。', success: '评价已恢复展示。' },
  DISMISS_REPORTS: { title: '驳回举报', hint: '本条评价将继续展示，机构评分不变。', success: '举报已驳回。' },
}
const dialog = ref(null)
const input = ref(null)
const item = ref(null)
const action = ref('')
const text = ref('')
const config = computed(() => actions[action.value])
const limit = computed(() => action.value === 'REPLY' ? 2000 : 500)
const { pending, error, run } = useWrite()

async function open(review, key) {
  if (pending.value) return
  item.value = review
  action.value = key
  text.value = ''
  error.value = null
  await nextTick()
  dialog.value.showModal()
  input.value.focus({ preventScroll: true })
}
function close() {
  if (!pending.value) dialog.value.close()
}
async function submit() {
  const value = text.value.trim()
  if (!value || pending.value) return
  const id = item.value.id
  const ok = await run(async signal => {
    if (action.value === 'REPLY') await replyToReview(id, value, signal)
    else if (action.value === 'REPORT') await reportReview(id, value, signal)
    else await decideAdminReview(id, { action: action.value, note: value }, signal)
    return true
  })
  if (ok) {
    close()
    emit('completed', config.value.success)
  }
}
defineExpose({ open, close })
</script>

<template>
  <dialog ref="dialog" class="rv-dialog" aria-labelledby="rv-dialog-title" @cancel.prevent="close">
    <form v-if="item" @submit.prevent="submit">
      <header class="rv-title">
        <h2 id="rv-dialog-title">{{ config.title }}</h2>
        <button type="button" aria-label="关闭" :disabled="pending" @click="close"><X :size="20" /></button>
      </header>
      <div class="rv-note">
        <strong>{{ item.nickname || '宠物主人' }} · {{ item.stars }} 星</strong>
        <p>{{ item.content }}</p>
        <p v-if="item.reportReason">举报原因：{{ item.reportReason }}</p>
      </div>
      <p class="rv-hint" id="rv-hint">{{ config.hint }}<template v-if="action === 'HIDE' && item.reportStatus === 'PENDING'">下架会同时通过该评价的待处理举报。</template></p>
      <div class="rv-field">
        <label for="rv-text">{{ config.label || '审核说明' }}</label>
        <small>{{ text.length }} / {{ limit }}</small>
      </div>
      <textarea ref="input" id="rv-text" v-model="text" aria-describedby="rv-hint" :maxlength="limit" required rows="4" :disabled="pending"
        :placeholder="config.label ? '请输入' + config.label : '请说明处理依据，内容将写入审计记录。'" />
      <WriteState :error="error" />
      <footer class="rv-actions">
        <button type="button" class="button button-quiet" :disabled="pending" @click="close">取消</button>
        <button type="submit" class="button button-primary" :class="{ 'rv-danger': action === 'HIDE' }" :disabled="pending || !text.trim()">
          {{ pending ? '正在提交…' : config.submit || '确认' + config.title }}
        </button>
      </footer>
    </form>
  </dialog>
</template>
