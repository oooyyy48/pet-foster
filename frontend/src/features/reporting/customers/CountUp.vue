<script setup>
import { onBeforeUnmount, ref, watch } from 'vue'

const props = defineProps({
  value: { type: Number, default: null },
  duration: { type: Number, default: 620 },
})
const shown = ref(props.value ?? 0)
let frame = 0

function settle(to) {
  cancelAnimationFrame(frame)
  shown.value = to
}

watch(() => props.value, (to, from) => {
  if (to == null) return
  const start = Number.isFinite(from) ? from : 0
  if (start === to || document.hidden || typeof requestAnimationFrame !== 'function'
    || window.matchMedia('(prefers-reduced-motion: reduce)').matches) return settle(to)
  cancelAnimationFrame(frame)
  const began = performance.now()
  const step = (now) => {
    const progress = Math.min(1, (now - began) / props.duration)
    shown.value = Math.round(start + (to - start) * (1 - (1 - progress) ** 3))
    if (progress < 1) frame = requestAnimationFrame(step)
  }
  frame = requestAnimationFrame(step)
}, { immediate: true })

onBeforeUnmount(() => cancelAnimationFrame(frame))
</script>

<template>
  <span class="count-up">{{ value == null ? '—' : shown }}</span>
</template>

<style scoped>
.count-up { font-variant-numeric: tabular-nums; }
</style>
