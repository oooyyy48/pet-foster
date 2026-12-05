<script setup>
defineProps({
  items: { type: Array, required: true },
  focused: { type: String, default: '' },
})
defineEmits(['choose', 'preview'])
</script>

<template>
  <div class="chart-legend" role="group" aria-label="图例：切换系列焦点">
    <button v-for="item in items" :key="item.key" type="button"
      :aria-pressed="focused === item.key" :style="{ '--series-color': item.color }"
      @pointerenter="$event.pointerType === 'mouse' && $emit('preview', item.key)" @pointerleave="$emit('preview', '')"
      @focus="$event.target.matches(':focus-visible') && $emit('preview', item.key)" @blur="$emit('preview', '')"
      @click="$emit('choose', item.key)">
      <span class="chart-legend-swatch" :class="{ 'is-dashed': item.dashed }" aria-hidden="true"></span>{{ item.label }}
    </button>
  </div>
</template>
