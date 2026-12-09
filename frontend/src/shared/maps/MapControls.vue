<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { Maximize, Minus, Plus } from 'lucide-vue-next'
import { ZOOM_RANGE } from './amap'
import { zoomBy } from './zoom-animation'

const props = defineProps({
  map: { type: Object, default: null },
  reset: { type: Function, default: null },
  hint: { type: String, default: '' },
})

const zoom = ref(null)
let instance = null

function currentZoom() {
  const value = Number(instance?.getZoom?.())
  return Number.isFinite(value) ? value : zoom.value
}

function readZoom() {
  const value = currentZoom()
  if (value !== null) zoom.value = value
}

function detach() {
  instance?.off?.('zoomchange', readZoom)
  instance = null
}

watch(() => props.map, (next) => {
  detach()
  instance = next || null
  if (!instance) {
    zoom.value = null
    return
  }
  instance.on?.('zoomchange', readZoom)
  readZoom()
}, { immediate: true })

onBeforeUnmount(detach)

const canZoomIn = computed(() => zoom.value === null || zoom.value < ZOOM_RANGE[1])
const canZoomOut = computed(() => zoom.value === null || zoom.value > ZOOM_RANGE[0])

function stepZoom(step) {
  if (!instance) return
  zoomBy(instance, step)
}

function resetView() {
  props.reset?.()
  readZoom()
}
</script>

<template>
  <div v-if="map" class="map-zoom" role="group" aria-label="地图缩放与视野">
    <button type="button" class="map-zoom-button" title="放大地图（滚轮向上）" aria-label="放大地图"
      :disabled="!canZoomIn" @click="stepZoom(1)">
      <Plus :size="18" aria-hidden="true" />
    </button>
    <button type="button" class="map-zoom-button" title="缩小地图（滚轮向下）" aria-label="缩小地图"
      :disabled="!canZoomOut" @click="stepZoom(-1)">
      <Minus :size="18" aria-hidden="true" />
    </button>
    <button v-if="reset" type="button" class="map-zoom-button" title="回到初始视野" aria-label="回到初始视野"
      @click="resetView">
      <Maximize :size="18" aria-hidden="true" />
    </button>
  </div>
  <p v-if="map && hint" class="map-hint" aria-hidden="true">{{ hint }}</p>
</template>

<style scoped>
.map-zoom {
  position: absolute;
  z-index: 2;
  top: .6rem;
  right: .6rem;
  display: grid;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--surface);
  box-shadow: 0 8px 20px -14px rgb(49 38 21 / .65);
}
.map-zoom-button {
  display: grid;
  place-items: center;
  width: 2.35rem;
  height: 2.35rem;
  padding: 0;
  border: 0;
  background: var(--surface);
  color: var(--ink);
  cursor: pointer;
}
.map-zoom-button + .map-zoom-button { border-top: 1px solid var(--line); }
.map-zoom-button:hover:not(:disabled) { background: var(--accent-soft); color: var(--accent); }
.map-zoom-button:active:not(:disabled) { background: var(--accent-soft); }
.map-zoom-button:focus-visible { outline: none; box-shadow: inset 0 0 0 2px var(--accent); background: var(--accent-soft); }
.map-zoom-button:disabled { color: var(--line); cursor: default; }
.map-hint {
  position: absolute;
  z-index: 2;
  right: .6rem;
  bottom: .6rem;
  margin: 0;
  padding: .18rem .55rem;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: rgb(255 253 248 / .93);
  color: var(--muted);
  font-size: .72rem;
  line-height: 1.5;
  pointer-events: none;
}
@media (max-width: 44rem) {
  .map-zoom-button { width: 2.6rem; height: 2.6rem; }
  .map-hint { font-size: .7rem; }
}
</style>
