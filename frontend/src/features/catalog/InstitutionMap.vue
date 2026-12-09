<script setup>
import { ref, watch } from 'vue'
import { Crosshair, MapPin } from 'lucide-vue-next'
import MapControls from '@/shared/maps/MapControls.vue'
import { locationPoint, pointOf } from '@/shared/maps/amap'
import { useAmap } from '@/shared/maps/use-amap'

const props = defineProps({
  items: { type: Array, default: null }, bounds: { type: Object, default: null },
  locationView: { type: Array, default: null }, highlighted: { type: String, default: null },
})
const emit = defineEmits(['area', 'open', 'highlight', 'ready'])
const host = ref(null)
const viewportNotice = ref('')
const { map, sdk, pending, failed, retry } = useAmap(host)
let markers = []
let initialized = false

watch(map, (instance) => {
  initialized = false
  markers = []
  emit('ready', !!instance)
}, { flush: 'sync' })

watch([map, () => props.items], ([instance, items]) => {
  if (!instance) return
  instance.remove(markers.map(({ marker }) => marker))
  markers = (items || []).flatMap((item) => {
    const point = locationPoint(item)
    if (!point) return []
    const button = document.createElement('button')
    button.type = 'button'
    button.className = 'institution-map-marker'
    button.title = item.name
    button.textContent = `¥${Number(item.minNightlyPrice).toLocaleString('zh-CN', { maximumFractionDigits: 2 })}`
    button.setAttribute('aria-label', `${item.name}，${button.textContent} 起每晚，查看速览`)
    button.addEventListener('click', (event) => { event.stopPropagation(); emit('open', item, button) })
    button.addEventListener('pointerenter', () => emit('highlight', item.id))
    button.addEventListener('pointerleave', () => { if (document.activeElement !== button) emit('highlight', null) })
    button.addEventListener('focus', () => emit('highlight', item.id))
    button.addEventListener('blur', () => emit('highlight', null))
    return [{ item, point, button, marker: new sdk.value.Marker({ content: button, position: point, anchor: 'bottom-center' }) }]
  })
  if (markers.length) instance.add(markers.map(({ marker }) => marker))
  highlight()
  if (initialized) return
  if (!props.locationView && !props.bounds && !items) return
  fitView()
  initialized = true
})

watch(() => props.highlighted, highlight)
watch(() => props.locationView, (point) => {
  if (!map.value || !point) return
  initialized = true
  map.value.setZoomAndCenter(12, point, true)
})

function fitView(immediate = true) {
  const instance = map.value
  if (!instance) return
  if (props.locationView) instance.setZoomAndCenter(12, props.locationView, immediate)
  else if (props.bounds) {
    const { west, south, east, north } = props.bounds
    instance.setBounds(new sdk.value.Bounds(new sdk.value.LngLat(Number(west), Number(south)),
      new sdk.value.LngLat(Number(east), Number(north))), immediate)
  } else if (markers.length === 1) instance.setZoomAndCenter(14, markers[0].point, immediate)
  else if (markers.length) instance.setFitView(markers.map(({ marker }) => marker), immediate, [40, 40, 40, 40], 14)
}

function resetView() {
  fitView(false)
}

function highlight() {
  for (const { button, marker, item } of markers) {
    const active = props.highlighted === item.id
    button.classList.toggle('is-highlighted', active)
    marker.setTop(active)
  }
}

function searchHere() {
  viewportNotice.value = ''
  const bounds = map.value?.getBounds()
  const sw = pointOf(bounds?.getSouthWest())
  const ne = pointOf(bounds?.getNorthEast())
  if (!sw || !ne || Number(sw[0].toFixed(6)) >= Number(ne[0].toFixed(6)) || Number(sw[1].toFixed(6)) >= Number(ne[1].toFixed(6))) {
    viewportNotice.value = '这个地图范围不能搜索。请缩小范围后重试。'
    return
  }
  emit('area', { west: sw[0].toFixed(6), south: sw[1].toFixed(6), east: ne[0].toFixed(6), north: ne[1].toFixed(6) })
}
</script>

<template>
  <section class="catalog-map" aria-label="搜索结果地图">
    <div class="map-header">
      <div><h3><MapPin :size="17" aria-hidden="true" /> 寄养地图</h3><p>仅显示本页已核实坐标的机构</p></div>
      <button v-if="map" class="button button-primary map-search" type="button" @click="searchHere">
        <Crosshair :size="16" aria-hidden="true" /> 搜索此区域
      </button>
    </div>
    <div class="map-frame">
      <div v-show="!failed" ref="host" class="map-canvas" aria-label="本页机构点位" :aria-busy="pending"></div>
      <p v-if="pending" class="map-loading" role="status">正在加载地图…</p>
      <div v-else-if="failed" class="map-failure">
        <p role="status">地图暂不可用。可继续使用机构列表。</p>
        <button type="button" class="button button-quiet" @click="retry">重试地图</button>
      </div>
      <MapControls v-if="map" :map="map" :reset="resetView" hint="拖动平移，滚轮或双指缩放" />
    </div>
    <p v-if="viewportNotice" class="map-note" role="status">{{ viewportNotice }}</p>
    <p v-else-if="map && items?.length && !items.some(locationPoint)" class="map-note" role="status">本页暂无可在地图显示的机构点位。</p>
  </section>
</template>

<style scoped>
.catalog-map { min-width: 0; overflow: hidden; background: var(--surface); border: 1px solid var(--line); border-radius: 16px; align-self: start; }
.map-header { display: flex; align-items: center; justify-content: space-between; gap: .6rem; flex-wrap: wrap; padding: .85rem 1rem; }
.map-header h3, .map-search { display: flex; align-items: center; gap: .35rem; }
.map-header h3 { font-size: 1rem; }
.map-header p, .map-note { font-size: .82rem; color: var(--muted); }
.map-note { padding: .65rem 1rem; }
.map-frame { position: relative; }
.map-frame .map-canvas { height: clamp(22rem, 55vh, 36rem); min-height: 0; }
.map-loading { position: absolute; inset: 0; display: grid; place-items: center; background: var(--paper); }
.map-failure { display: grid; justify-items: start; gap: .6rem; padding: 1rem; border-top: 1px solid var(--line); }
:deep(.institution-map-marker) { background: var(--surface); color: var(--ink); border: 1px solid var(--accent); border-radius: 999px; padding: .3rem .65rem; min-height: 32px; white-space: nowrap; font: inherit; font-size: .85rem; font-weight: 700; box-shadow: 0 2px 6px #0002; cursor: pointer; }
:deep(.institution-map-marker.is-highlighted), :deep(.institution-map-marker:focus-visible) { color: white; background: var(--accent); outline: 2px solid var(--surface); }
@media (max-width: 44rem) { .map-frame .map-canvas { height: clamp(18rem, 54vh, 29rem); } }
</style>
