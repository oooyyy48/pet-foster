<script setup>
import { ref, watch } from 'vue'
import MapControls from '@/shared/maps/MapControls.vue'
import { locationPoint } from '@/shared/maps/amap'
import { useAmap } from '@/shared/maps/use-amap'

const props = defineProps({ locations: { type: Array, required: true } })
const host = ref(null)
const { map, sdk, pending, failed, retry } = useAmap(host)
let pins = []

function placePins(instance) {
  const points = props.locations.flatMap(({ label, location, previous }) => {
    const point = locationPoint(location)
    return point ? [{ label, point, previous }] : []
  })
  const overlap = points.length === 2 && points[0].point.join() === points[1].point.join()
  pins = points.map(({ label, point, previous }) => {
    const badge = document.createElement('span')
    badge.textContent = label
    badge.className = 'review-pin' + (previous ? ' previous' : '')
    const marker = new sdk.value.Marker({
      position: point, title: label, content: badge, anchor: 'bottom-center',
      ...(overlap && { offset: new sdk.value.Pixel(0, previous ? -28 : 0) }),
    })
    return { point, marker }
  })
  instance.add(pins.map(({ marker }) => marker))
}

function fitView(immediate = true) {
  const instance = map.value
  if (!instance || !pins.length) return
  const overlap = pins.length === 2 && pins[0].point.join() === pins[1].point.join()
  if (pins.length === 1 || overlap) instance.setZoomAndCenter(15, pins[0].point, immediate)
  else instance.setFitView(pins.map(({ marker }) => marker), immediate, [45, 55, 45, 55], 15)
}

function resetView() {
  fitView(false)
}

watch(map, (instance) => {
  if (!instance) return
  placePins(instance)
  fitView()
})
</script>

<template>
  <div class="review-map-block">
    <div class="review-map-viewport">
      <div v-show="!failed" ref="host" class="review-map" aria-label="送审与历史机构点位" :aria-busy="pending"></div>
      <MapControls v-if="map" :map="map" :reset="resetView" hint="拖动平移，滚轮或双指缩放" />
    </div>
    <p v-if="pending" role="status">正在加载地图…</p>
    <div v-else-if="failed" class="actions">
      <p role="status">地图暂不可用。仍可核对下方地址和坐标并提交审核。</p>
      <button type="button" class="button button-quiet" @click="retry">重试地图</button>
    </div>
  </div>
</template>

<style scoped>
.review-map-block { margin-block: .8rem; }
.review-map-viewport { position: relative; }
.review-map { height: clamp(16rem, 42vh, 26rem); border-radius: 10px; background: var(--paper); overflow: hidden; }
:deep(.review-pin) { display: block; border-radius: 4px; padding: .3rem .55rem; background: var(--accent); color: white; font-weight: 650; white-space: nowrap; }
:deep(.review-pin.previous) { color: var(--ink); background: var(--surface); border: 1px solid var(--ink); }
</style>
