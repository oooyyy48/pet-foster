<script setup>
import { ChevronDown } from 'lucide-vue-next'

defineOptions({ inheritAttrs: false })
const model = defineModel({ type: [String, Boolean], required: true })
</script>

<template>
  <span class="pkg-select">
    <slot name="icon" />
    <select v-model="model" v-bind="$attrs"><slot /></select>
    <ChevronDown class="pkg-chevron" aria-hidden="true" :size="16" />
  </span>
</template>

<style scoped>
.pkg-select { position: relative; display: grid; min-width: 0; color: var(--muted); }
.pkg-select :deep(svg) { position: absolute; pointer-events: none; top: 50%; left: .8rem; transform: translateY(-50%); }
.pkg-select .pkg-chevron { left: auto; right: .8rem; }
.pkg-select select { appearance: none; width: 100%; padding-right: 2.35rem; cursor: pointer; }
.pkg-select :deep(svg + select) { padding-left: var(--select-indent, 2.4rem); }
select:required:invalid { color: var(--pkg-placeholder); }
@supports (appearance: base-select) {
  .pkg-select select, select::picker(select) { appearance: base-select; }
  select::picker-icon { display: none; }
  select::picker(select) {
    margin-block: .3rem; padding: .3rem; border: 1px solid var(--line); border-radius: 12px;
    background: white; box-shadow: 0 8px 28px #1b36241a; color: var(--ink); font: inherit;
  }
  select :deep(option) { padding: .56rem .7rem; border-radius: 8px; cursor: pointer; }
  select :deep(option:checked) { color: var(--accent); background: var(--accent-soft); font-weight: 650; }
  select :deep(option:disabled) { display: none; }
  select :deep(option:hover) { background: var(--tint); }
  select :deep(option::checkmark) { order: 1; margin-left: auto; }
  select:open + .pkg-chevron { transform: translateY(-50%) rotate(180deg); }
  @media (prefers-reduced-motion: no-preference) {
    .pkg-chevron { transition: transform .18s; }
    select:open::picker(select) { animation: picker-in .15s ease-out; }
    @keyframes picker-in { from { opacity: 0; transform: translateY(-4px); } }
  }
}
</style>
