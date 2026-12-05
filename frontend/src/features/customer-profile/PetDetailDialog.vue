<script setup>
import { nextTick, onMounted, ref, useId, watch } from 'vue'
import { speciesName } from '@/shared/lib/fields'
import PetPhoto from './PetPhoto.vue'

const props = defineProps({
  pet: Object,
  editing: Boolean,
  busy: Boolean,
  title: String,
})
const emit = defineEmits(['close'])
const dialog = ref()
const heading = ref()
const scroll = ref()
const closing = ref(false)
const headingId = useId()

onMounted(() => {
  dialog.value.showModal()
  heading.value.focus({ preventScroll: true })
})

watch(() => props.editing, async () => {
  await nextTick()
  if (scroll.value) scroll.value.scrollTop = 0
  heading.value?.focus({ preventScroll: true })
})

async function close() {
  if (props.busy || closing.value) return
  const modal = dialog.value
  closing.value = true
  await nextTick()
  await Promise.allSettled(modal.getAnimations().map(animation => animation.finished))
  if (modal.open) modal.close()
  emit('close')
}

defineExpose({ close })
</script>

<template>
  <dialog ref="dialog" class="pet-dialog" :class="{ 'is-closing': closing }" :aria-labelledby="headingId"
    @cancel.prevent="close">
    <header class="pet-dialog-header">
      <h2 :id="headingId" ref="heading" tabindex="-1">{{ title || pet?.name }}</h2>
      <button type="button" class="pet-dialog-close" :disabled="busy || closing" aria-label="关闭" @click="close">
        <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" aria-hidden="true">
          <path d="m5 5 10 10M15 5 5 15" />
        </svg>
      </button>
    </header>
    <div ref="scroll" class="pet-dialog-content" :inert="closing">
      <slot name="status" />
      <div :key="String(editing)" class="pet-dialog-mode">
        <slot v-if="editing" />
        <template v-else-if="pet">
          <div class="pet-detail-grid">
            <PetPhoto :pet="pet" class="pet-detail-image" />
            <dl class="pet-detail-facts">
              <div><dt>宠物类型</dt><dd>{{ speciesName(pet.species) }}</dd></div>
              <div><dt>品种</dt><dd>{{ pet.breed || '未填写' }}</dd></div>
              <div><dt>体重</dt><dd>{{ pet.weightKg ? pet.weightKg + ' 千克' : '未填写' }}</dd></div>
              <div><dt>出生日期</dt><dd>{{ pet.birthDate || '未填写' }}</dd></div>
              <div v-if="pet.archivedAt"><dt>档案状态</dt><dd>已归档</dd></div>
            </dl>
          </div>
          <section class="pet-detail-notes">
            <h3>特殊照护</h3>
            <p>{{ pet.specialCareNotes || '暂无备注' }}</p>
          </section>
          <section class="pet-detail-notes">
            <h3>疫苗记录</h3>
            <p>{{ pet.vaccinationNotes || '暂无记录' }}</p>
          </section>
        </template>
      </div>
    </div>
    <footer v-if="$slots.actions" class="pet-dialog-actions" :inert="closing">
      <slot name="actions" :close="close" />
    </footer>
  </dialog>
</template>

<style scoped>
.pet-dialog {
  position: fixed;
  width: min(43rem, calc(100% - 2rem));
  max-height: min(50rem, calc(100dvh - 2rem));
  padding: 0;
  margin: auto;
  border: 1px solid var(--line);
  border-radius: 15px;
  background: var(--surface);
  color: var(--ink);
  overflow: hidden;
}
.pet-dialog[open] { display: flex; flex-direction: column; animation: pet-dialog-in 240ms cubic-bezier(.16, 1, .3, 1) both; }
.pet-dialog[open]::backdrop { background: rgb(28 34 25 / .48); animation: pet-backdrop-in 200ms ease-out both; }
.pet-dialog[open].is-closing { animation: pet-dialog-out 140ms ease-in both; }
.pet-dialog[open].is-closing::backdrop { animation: pet-backdrop-in 140ms ease-in reverse both; }
.pet-dialog-header, .pet-dialog-actions {
  display: flex;
  flex: none;
  align-items: center;
  justify-content: space-between;
  gap: .75rem;
  padding: .75rem clamp(.9rem, 3vw, 1.5rem);
  border-bottom: 1px solid var(--line);
}
.pet-dialog-header h2 { min-width: 0; overflow-wrap: anywhere; font-size: clamp(1.2rem, 3vw, 1.55rem); }
.pet-dialog-header h2:focus { outline: none; }
.pet-dialog-close {
  display: grid;
  flex: none;
  place-items: center;
  width: 44px;
  height: 44px;
  padding: 0;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: var(--accent);
  cursor: pointer;
}
.pet-dialog-close:hover { background: var(--accent-soft); }
.pet-dialog-close svg { width: 1.25rem; }
.pet-dialog-content { overflow: auto; overscroll-behavior: contain; scrollbar-color: var(--line) transparent; }
.pet-dialog-mode { padding: 1.1rem clamp(.9rem, 3vw, 1.5rem) 1.4rem; animation: pet-mode-in 160ms ease-out both; }
.pet-detail-grid { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, .85fr); gap: 1.15rem; align-items: start; }
.pet-detail-image { aspect-ratio: 8 / 5; border-radius: 9px; }
.pet-detail-facts { display: grid; gap: .45rem; margin: 0; }
.pet-detail-facts > div { display: grid; grid-template-columns: 5rem minmax(0, 1fr); gap: .4rem; }
.pet-detail-facts dt { color: var(--muted); font-size: .9rem; }
.pet-detail-facts dd { margin: 0; overflow-wrap: anywhere; font-weight: 650; }
.pet-detail-notes { margin-top: 1.1rem; padding-top: .75rem; border-top: 1px solid var(--line); }
.pet-detail-notes h3 { margin: 0 0 .35rem; font-size: .96rem; }
.pet-detail-notes p { max-width: 68ch; white-space: pre-wrap; overflow-wrap: anywhere; }
.pet-dialog-actions { justify-content: flex-end; flex-wrap: wrap; border-top: 1px solid var(--line); border-bottom: 0; }
@keyframes pet-dialog-in { from { opacity: 0; transform: translateY(12px) scale(.98); } }
@keyframes pet-dialog-out { to { opacity: 0; transform: translateY(6px) scale(.99); } }
@keyframes pet-backdrop-in { from { opacity: 0; } }
@keyframes pet-mode-in { from { opacity: .58; } }
@media (max-width: 530px) {
  .pet-dialog { width: calc(100% - 1rem); max-height: calc(100dvh - 1rem); }
  .pet-detail-grid { grid-template-columns: minmax(0, 1fr); gap: .85rem; }
  .pet-detail-image { max-height: 13rem; }
}
@media (prefers-reduced-motion: reduce) {
  .pet-dialog[open], .pet-dialog[open]::backdrop, .pet-dialog[open].is-closing,
  .pet-dialog[open].is-closing::backdrop, .pet-dialog-mode { animation: none; }
}
</style>
