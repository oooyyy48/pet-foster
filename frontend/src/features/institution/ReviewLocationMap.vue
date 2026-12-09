<script setup>
import { ref, watch } from 'vue'
import MapControls from '@/shared/maps/MapControls.vue'
import { locationPoint } from '@/shared/maps/amap'
import { useAmap } from '@/shared/maps/use-amap'

const props = defineProps({ locations: { type: Array, required: true } })
const host = ref(null)
const { map, sdk, pending, failed, retry } = useAmap(host)
let pins = []

const SVG_NS = 'http://www.w3.org/2000/svg'

function createPinElement(label, previous) {
  const pin = document.createElement('div')
  pin.className = 'review-pin' + (previous ? ' previous' : '')
  pin.title = label

  const tag = document.createElement('span')
  tag.className = 'review-pin-tag'
  const dot = document.createElement('span')
  dot.className = 'review-pin-dot'
  dot.setAttribute('aria-hidden', 'true')
  const text = document.createElement('span')
  text.textContent = label
  tag.append(dot, text)

  const svg = document.createElementNS(SVG_NS, 'svg')
  svg.setAttribute('class', 'review-pin-glyph')
  svg.setAttribute('viewBox', '0 0 24 28')
  svg.setAttribute('width', '20')
  svg.setAttribute('height', '24')
  svg.setAttribute('aria-hidden', 'true')

  const path = document.createElementNS(SVG_NS, 'path')
  path.setAttribute(
    'd',
    'M12 1.5C6.48 1.5 2 5.92 2 11.38c0 6.84 8.32 14.08 9.27 14.88a1.15 1.15 0 0 0 1.46 0C13.68 25.46 22 18.22 22 11.38 22 5.92 17.52 1.5 12 1.5Z',
  )
  const circle = document.createElementNS(SVG_NS, 'circle')
  circle.setAttribute('cx', '12')
  circle.setAttribute('cy', '11.2')
  circle.setAttribute('r', '3.4')
  svg.append(path, circle)

  pin.append(tag, svg)
  return pin
}

function placePins(instance) {
  const points = props.locations.flatMap(({ label, location, previous }) => {
    const point = locationPoint(location)
    return point ? [{ label, point, previous }] : []
  })
  const overlap = points.length === 2 && points[0].point.join() === points[1].point.join()
  pins = points.map(({ label, point, previous }) => {
    const content = createPinElement(label, previous)
    const marker = new sdk.value.Marker({
      position: point,
      content,
      anchor: 'bottom-center',
      zIndex: previous ? 10 : 20,
      ...(overlap && { offset: new sdk.value.Pixel(0, previous ? -48 : 0) }),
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
  else instance.setFitView(pins.map(({ marker }) => marker), immediate, [64, 55, 40, 55], 15)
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
:deep(.review-pin) {
  display: inline-flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  user-select: none;
  pointer-events: auto;
}
:deep(.review-pin-tag) {
  display: inline-flex;
  align-items: center;
  gap: .35rem;
  padding: .2rem .55rem;
  border-radius: 999px;
  background: rgb(255 253 248 / .96);
  color: var(--ink);
  border: 1px solid rgb(56 81 57 / .28);
  box-shadow: 0 2px 8px rgb(41 44 35 / .16);
  font-size: .75rem;
  font-weight: 600;
  line-height: 1.25;
  white-space: nowrap;
  backdrop-filter: blur(4px);
}
:deep(.review-pin-dot) {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--accent);
  flex: none;
}
:deep(.review-pin-glyph) {
  display: block;
  overflow: visible;
  filter: drop-shadow(0 2px 3px rgb(41 44 35 / .28));
}
:deep(.review-pin-glyph path) {
  fill: var(--accent);
  stroke: var(--surface);
  stroke-width: 1.75;
  stroke-linejoin: round;
}
:deep(.review-pin-glyph circle) {
  fill: var(--surface);
}
:deep(.review-pin.previous .review-pin-tag) {
  background: rgb(255 253 248 / .92);
  color: var(--muted);
  border-color: rgb(41 44 35 / .24);
  box-shadow: 0 2px 6px rgb(41 44 35 / .12);
}
:deep(.review-pin.previous .review-pin-dot) {
  background: transparent;
  border: 1.5px solid var(--muted);
}
:deep(.review-pin.previous .review-pin-glyph path) {
  fill: var(--surface);
  stroke: var(--muted);
  stroke-width: 1.75;
}
:deep(.review-pin.previous .review-pin-glyph circle) {
  fill: var(--muted);
}
</style>
