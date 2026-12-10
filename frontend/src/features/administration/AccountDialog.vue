<script setup>
import { nextTick, onMounted, ref, useId } from 'vue'
import { X } from 'lucide-vue-next'

const props = defineProps({
  title: { type: String, required: true },
  subtitle: { type: String, default: '' },
  tone: { type: String, default: 'default' },
  busy: Boolean,
})
const emit = defineEmits(['close'])
const dialog = ref()
const heading = ref()
const closing = ref(false)
const headingId = useId()

onMounted(() => {
  dialog.value.showModal()
  heading.value?.focus({ preventScroll: true })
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

function onBackdrop(event) {
  if (event.target === dialog.value) close()
}

defineExpose({ close })
</script>

<template>
  <dialog ref="dialog" class="account-dialog" :class="{ 'is-closing': closing }" :aria-labelledby="headingId"
    @cancel.prevent="close" @click="onBackdrop">
    <header class="account-dialog-head">
      <div class="account-dialog-heading">
        <span class="account-dialog-icon" :data-tone="tone" aria-hidden="true"><slot name="icon" /></span>
        <div class="account-dialog-copy">
          <h2 :id="headingId" ref="heading" tabindex="-1">{{ title }}</h2>
          <p v-if="subtitle">{{ subtitle }}</p>
        </div>
      </div>
      <button type="button" class="account-dialog-close" :disabled="busy || closing" aria-label="关闭" @click="close">
        <X :size="18" aria-hidden="true" />
      </button>
    </header>
    <div class="account-dialog-body" :inert="closing"><slot /></div>
    <footer class="account-dialog-actions" :inert="closing"><slot name="footer" /></footer>
  </dialog>
</template>

<style scoped>
.account-dialog {
  position: fixed;
  width: min(30rem, calc(100% - 2rem));
  max-height: min(38rem, calc(100dvh - 2rem));
  padding: 0;
  margin: auto;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 16px;
  background: var(--surface);
  color: var(--ink);
  box-shadow: 0 26px 60px -24px rgb(41 44 35 / .48);
}
.account-dialog[open] {
  display: flex;
  flex-direction: column;
  animation: account-dialog-in 220ms cubic-bezier(.16, 1, .3, 1) both;
}
.account-dialog[open]::backdrop {
  background: rgb(28 34 25 / .46);
  animation: account-backdrop-in 180ms ease-out both;
}
.account-dialog[open].is-closing { animation: account-dialog-out 140ms ease-in both; }
.account-dialog[open].is-closing::backdrop { animation: account-backdrop-in 140ms ease-in reverse both; }

.account-dialog-head {
  display: flex;
  align-items: start;
  justify-content: space-between;
  gap: .75rem;
  padding: 1rem 1.15rem;
  border-bottom: 1px solid var(--line);
}
.account-dialog-heading { display: flex; align-items: center; gap: .75rem; min-width: 0; }
.account-dialog-icon {
  display: grid;
  flex: none;
  place-items: center;
  width: 38px;
  height: 38px;
  border-radius: 11px;
  background: var(--accent-soft);
  color: var(--accent);
}
.account-dialog-icon[data-tone="danger"] { background: var(--error-soft); color: var(--error); }
.account-dialog-copy { min-width: 0; }
.account-dialog-copy h2 { margin: 0; font-size: 1.12rem; }
.account-dialog-copy h2:focus { outline: none; }
.account-dialog-copy p {
  margin-top: .15rem;
  font-size: .85rem;
  color: var(--muted);
  overflow-wrap: anywhere;
}
.account-dialog-close {
  display: grid;
  flex: none;
  place-items: center;
  width: 36px;
  height: 36px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
  transition: background-color .15s ease, color .15s ease;
}
.account-dialog-close:hover:not(:disabled) { background: var(--tint); color: var(--ink); }

.account-dialog-body { display: grid; gap: .9rem; padding: 1.05rem 1.15rem; overflow: auto; }
.account-dialog-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: .55rem;
  padding: .8rem 1.15rem;
  border-top: 1px solid var(--line);
  background: var(--paper);
}
.account-dialog-actions :deep(.button) { min-height: 42px; }

@keyframes account-dialog-in { from { opacity: 0; transform: translateY(10px) scale(.985); } }
@keyframes account-dialog-out { to { opacity: 0; transform: translateY(6px) scale(.99); } }
@keyframes account-backdrop-in { from { opacity: 0; } }
@media (prefers-reduced-motion: reduce) {
  .account-dialog[open],
  .account-dialog[open]::backdrop,
  .account-dialog[open].is-closing,
  .account-dialog[open].is-closing::backdrop { animation: none; }
}
</style>
