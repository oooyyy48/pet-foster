<script setup>
import { nextTick, onMounted, ref, useId } from 'vue'
import { AlertTriangle, BadgeCheck, CircleAlert, X } from 'lucide-vue-next'

const props = defineProps({
  institutionName: { type: String, default: '' },
  submissionNo: { type: Number, default: 1 },
  reviewTypeLabel: { type: String, default: '' },
  locationChange: Boolean,
  decision: { type: String, required: true },
  note: { type: String, required: true },
  busy: Boolean,
})

const emit = defineEmits(['confirm', 'close'])
const dialog = ref()
const heading = ref()
const closing = ref(false)
const headingId = useId()

onMounted(() => {
  dialog.value.showModal()
  heading.value.focus({ preventScroll: true })
})

async function close() {
  if (props.busy || closing.value) return
  const modal = dialog.value
  closing.value = true
  await nextTick()
  await Promise.allSettled(modal.getAnimations().map((animation) => animation.finished))
  if (modal.open) modal.close()
  emit('close')
}

defineExpose({ close })
</script>

<template>
  <dialog ref="dialog" class="review-dialog" :class="{ 'is-closing': closing }" :aria-labelledby="headingId"
    @cancel.prevent="close">
    <header class="review-dialog-head">
      <div class="review-dialog-title">
        <span class="review-dialog-tone" :data-decision="decision" aria-hidden="true">
          <BadgeCheck v-if="decision === 'APPROVED'" :size="18" />
          <CircleAlert v-else :size="18" />
        </span>
        <div>
          <h2 :id="headingId" ref="heading" tabindex="-1">确认提交审核结果</h2>
          <p>{{ institutionName || '机构审核' }} · 第 {{ submissionNo }} 次送审（{{ reviewTypeLabel }}）</p>
        </div>
      </div>
      <button type="button" class="review-dialog-close" :disabled="busy || closing" aria-label="关闭" @click="close">
        <X :size="18" aria-hidden="true" />
      </button>
    </header>

    <div class="review-dialog-body" :inert="closing">
      <div class="review-dialog-summary">
        <div class="summary-row">
          <span>审核结论</span>
          <strong class="decision-pill" :data-decision="decision">
            {{ decision === 'APPROVED' ? '审核通过' : '审核驳回' }}
          </strong>
        </div>
        <div class="summary-note">
          <span>审核说明</span>
          <p class="preserve-lines">{{ note }}</p>
        </div>
      </div>

      <p v-if="decision === 'APPROVED' && locationChange" class="review-dialog-hint" data-tone="warn">
        <AlertTriangle :size="16" aria-hidden="true" />
        <span>通过改址后将立即更新机构公开地址；若机构当前仍有未结束预约，平台会自动拦截通过。</span>
      </p>
      <p v-else-if="decision === 'APPROVED'" class="review-dialog-hint" data-tone="ok">
        <BadgeCheck :size="16" aria-hidden="true" />
        <span>提交通过后机构将正式生效，并同步向机构发送审核通过通知。</span>
      </p>
      <p v-else class="review-dialog-hint" data-tone="warn">
        <CircleAlert :size="16" aria-hidden="true" />
        <span>驳回后机构需按上方审核说明修改资料并重新送审，本次审核记录会保留在历史中。</span>
      </p>
    </div>

    <footer class="review-dialog-actions" :inert="closing">
      <button type="button" class="button button-quiet" :disabled="busy || closing" @click="close">返回修改</button>
      <button type="button" class="button"
        :class="decision === 'REJECTED' ? 'button-danger' : 'button-primary'"
        :disabled="busy || closing" @click="emit('confirm')">
        {{ busy ? '正在保存…' : '确认提交' }}
      </button>
    </footer>
  </dialog>
</template>

<style scoped>
.review-dialog {
  position: fixed;
  width: min(32rem, calc(100% - 2rem));
  max-height: min(42rem, calc(100dvh - 2rem));
  padding: 0;
  margin: auto;
  border: 1px solid var(--line);
  border-radius: 16px;
  background: var(--surface);
  color: var(--ink);
  box-shadow: 0 24px 56px -22px rgb(41 44 35 / .45);
  overflow: hidden;
}
.review-dialog[open] {
  display: flex;
  flex-direction: column;
  animation: review-dialog-in 220ms cubic-bezier(.16, 1, .3, 1) both;
}
.review-dialog[open]::backdrop {
  background: rgb(28 34 25 / .46);
  animation: review-backdrop-in 180ms ease-out both;
}
.review-dialog[open].is-closing {
  animation: review-dialog-out 140ms ease-in both;
}
.review-dialog[open].is-closing::backdrop {
  animation: review-backdrop-in 140ms ease-in reverse both;
}

.review-dialog-head {
  display: flex;
  align-items: start;
  justify-content: space-between;
  gap: .75rem;
  padding: 1rem 1.2rem;
  border-bottom: 1px solid var(--line);
}
.review-dialog-title {
  display: flex;
  align-items: center;
  gap: .75rem;
  min-width: 0;
}
.review-dialog-title h2 {
  font-size: 1.12rem;
  margin: 0;
}
.review-dialog-title h2:focus { outline: none; }
.review-dialog-title p {
  margin-top: .15rem;
  font-size: .85rem;
  color: var(--muted);
  overflow-wrap: anywhere;
}
.review-dialog-tone {
  display: grid;
  place-items: center;
  flex: none;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: var(--accent-soft);
  color: var(--accent);
}
.review-dialog-tone[data-decision="REJECTED"] {
  background: var(--error-soft);
  color: var(--error);
}
.review-dialog-close {
  display: grid;
  place-items: center;
  flex: none;
  width: 36px;
  height: 36px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
  transition: background-color .15s ease, color .15s ease;
}
.review-dialog-close:hover:not(:disabled) {
  background: var(--tint);
  color: var(--ink);
}

.review-dialog-body {
  display: grid;
  gap: .9rem;
  padding: 1.1rem 1.2rem;
  overflow: auto;
}
.review-dialog-summary {
  display: grid;
  gap: .75rem;
  padding: .9rem 1rem;
  border-radius: 12px;
  background: var(--paper);
  border: 1px solid rgb(217 207 193 / .8);
}
.summary-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: .75rem;
  font-size: .9rem;
  color: var(--muted);
}
.decision-pill {
  padding: .2rem .6rem;
  border-radius: 999px;
  font-size: .84rem;
  font-weight: 700;
  background: var(--accent-soft);
  color: var(--accent);
}
.decision-pill[data-decision="REJECTED"] {
  background: var(--error-soft);
  color: var(--error);
}
.summary-note span {
  display: block;
  font-size: .82rem;
  font-weight: 650;
  color: var(--muted);
}
.summary-note p {
  margin-top: .25rem;
  color: var(--ink);
  font-size: .93rem;
  line-height: 1.55;
}
.review-dialog-hint {
  display: flex;
  align-items: start;
  gap: .5rem;
  padding: .7rem .85rem;
  border-radius: 10px;
  font-size: .86rem;
  line-height: 1.5;
  background: var(--accent-soft);
  color: var(--accent);
}
.review-dialog-hint[data-tone="warn"] {
  background: #fbeed6;
  color: #71420d;
}
.review-dialog-hint svg { flex: none; margin-top: .18rem; }

.review-dialog-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: .6rem;
  padding: .85rem 1.2rem;
  border-top: 1px solid var(--line);
  background: var(--paper);
}
.button-danger {
  background: var(--error);
  color: #fff;
}
.button-danger:hover:not(:disabled) {
  background: #76251d;
}

@keyframes review-dialog-in { from { opacity: 0; transform: translateY(10px) scale(.98); } }
@keyframes review-dialog-out { to { opacity: 0; transform: translateY(6px) scale(.99); } }
@keyframes review-backdrop-in { from { opacity: 0; } }
@media (prefers-reduced-motion: reduce) {
  .review-dialog[open], .review-dialog[open]::backdrop, .review-dialog[open].is-closing,
  .review-dialog[open].is-closing::backdrop { animation: none; }
}
</style>
