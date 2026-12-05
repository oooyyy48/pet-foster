<script setup>
import { onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import L from 'leaflet'
import 'leaflet/dist/leaflet.css'

const props = defineProps({ items: { type: Array, required: true }, dates: { type: Object, required: true } })
const emit = defineEmits(['center'])
const router = useRouter()
const host = ref()
const failed = ref(false)
const tileUrl = import.meta.env.VITE_MAP_TILE_URL
const tilesAttribution = import.meta.env.VITE_MAP_ATTRIBUTION || ''
let map
let markers
let tileFailed = false

function showMarkers() {
  if (!markers) return
  markers.clearLayers()
  const points = props.items.filter((item) => item.latitude != null && item.longitude != null)
  for (const item of points) {
    const link = document.createElement('a')
    link.textContent = item.name
    link.href = router.resolve({ name: 'institution-detail', params: { id: item.id }, query: props.dates }).href
    const marker = L.marker([item.latitude, item.longitude], {
      title: item.name,
      icon: L.divIcon({ className: 'institution-map-marker', iconSize: [20, 20] }),
    })
    marker.bindPopup(link).addTo(markers)
  }
  if (points.length) map.fitBounds(points.map(({ latitude, longitude }) => [latitude, longitude]), { padding: [28, 28], maxZoom: 14 })
}

function setup() {
  if (!tileUrl) return
  failed.value = false
  tileFailed = false
  map?.remove()
  map = L.map(host.value, { scrollWheelZoom: false }).setView([35, 104], 4)
  const tiles = L.tileLayer(tileUrl, { maxZoom: 19, attribution: tilesAttribution })
  tiles.on('tileerror', () => { tileFailed = true })
  tiles.on('loading', () => { tileFailed = false })
  tiles.on('load', () => { failed.value = tileFailed })
  tiles.addTo(map)
  markers = L.layerGroup().addTo(map)
  showMarkers()
}

function useCenter() {
  const { lat, lng } = map.getCenter().wrap()
  emit('center', { latitude: lat.toFixed(6), longitude: lng.toFixed(6) })
}

onMounted(setup)
watch(() => props.items, showMarkers)
onUnmounted(() => map?.remove())
</script>

<template>
  <section class="catalog-map" aria-label="搜索结果地图">
    <p v-if="!tileUrl" role="status">地图暂不可用。可继续使用下方列表。</p>
    <template v-else>
      <div v-show="!failed" ref="host" class="map-canvas" aria-label="本页机构点位"></div>
      <div v-if="failed" class="actions" role="status">
        <p>底图暂时无法加载。可继续使用下方列表。</p>
        <button type="button" class="button button-quiet" @click="setup">重试地图</button>
      </div>
      <button v-else type="button" class="button button-quiet" @click="useCenter">用地图中心搜索</button>
    </template>
  </section>
</template>
