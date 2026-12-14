<script setup>
import { nextTick } from 'vue'

defineProps({ items: { type: Array, required: true } })
const emit = defineEmits(['select'])

async function jump(id) {
  emit('select', id)
  await nextTick()
  const target = document.getElementById(id)
  target?.focus({ preventScroll: true })
  target?.scrollIntoView({ block: 'start', behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth' })
}
</script>

<template>
  <nav class="section-links" aria-label="页内导航">
    <button v-for="[id, label, icon] in items" :key="id" type="button" :aria-controls="id" @click="jump(id)">
      <component :is="icon" v-if="icon" :size="16" aria-hidden="true" />{{ label }}
    </button>
  </nav>
</template>

<style scoped>
.section-links { display: flex; flex-wrap: wrap; gap: .3rem; }
button {
  display: inline-flex; align-items: center; gap: .42rem; padding: .4rem .7rem; min-height: 40px;
  border: none; border-radius: 8px; color: var(--accent); background: transparent;
  font-size: .9rem; font-weight: 600; cursor: pointer; transition: background-color .18s ease;
}
button:hover, button:focus-visible { background: var(--accent-soft); }
@media (max-width: 520px) {
  .section-links { gap: .2rem; justify-content: space-between; }
  button { padding-inline: .35rem; font-size: .83rem; }
  svg { display: none; }
}
</style>
