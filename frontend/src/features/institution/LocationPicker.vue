<script setup>
import { onBeforeUnmount, ref, useId, watch } from 'vue'
import { MapPin, Search } from 'lucide-vue-next'
import MapControls from '@/shared/maps/MapControls.vue'
import { addressAt, pointOf, resolvePlace, suggestPlaces } from '@/shared/maps/amap'
import { useAmap } from '@/shared/maps/use-amap'

const props = defineProps({ address: String, point: Array })
const emit = defineEmits(['confirm', 'close'])
const inputId = useId()
const host = ref(null)
const keyword = ref(props.address || '')
const suggestions = ref([])
const searching = ref(false)
const searchingStatus = ref('')
const selected = ref(null)
const resolving = ref(false)
const status = ref('')
const { map, sdk, pending, failed, retry } = useAmap(host, { doubleClickZoom: false })
let turn = 0
let marker

watch(map, (instance) => {
  marker = null
  if (!instance) return
  instance.on('click', (event) => { const point = pointOf(event.lnglat); if (point) findAddress(point) })
  if (props.point) showPoint(props.point, true)
}, { flush: 'sync' })

watch([keyword, map], ([value, instance], _, cleanup) => {
  suggestions.value = []
  searchingStatus.value = ''
  searching.value = false
  if (!instance || value.trim().length < 2) return
  let active = true
  const timer = setTimeout(async () => {
    searching.value = true
    try {
      const results = await suggestPlaces(value.trim())
      if (!active) return
      suggestions.value = results
      searchingStatus.value = results.length ? '' : '没有找到地点。试试加入城市或区名。'
    } catch {
      if (active) searchingStatus.value = '地址联想暂不可用。可在地图上选点或返回手填。'
    } finally {
      if (active) searching.value = false
    }
  }, 320)
  cleanup(() => { active = false; clearTimeout(timer) })
})

function showPoint(point, zoom) {
  if (!map.value) return
  if (!marker) {
    marker = new sdk.value.Marker({ position: point, draggable: true, title: '待确认的寄养地点' })
    marker.on('dragend', () => {
      const moved = pointOf(marker.getPosition())
      if (moved) findAddress(moved)
    })
    map.value.add(marker)
  } else marker.setPosition(point)
  if (zoom) map.value.setZoomAndCenter(16, point, true)
}

function resetView() {
  const point = pointOf(marker?.getPosition()) || props.point
  if (map.value && point) map.value.setZoomAndCenter(16, point, false)
}

async function choose(place) {
  const id = ++turn
  suggestions.value = []
  resolving.value = true
  selected.value = null
  status.value = ''
  try {
    const point = await resolvePlace(place)
    if (id !== turn) return
    if (!point) throw new Error('找不到点位')
    showPoint(point, true)
    await findAddress(point)
  } catch {
    if (id === turn) status.value = '无法确定此地点。请选择其他建议，或直接在地图上选点。'
  } finally {
    if (id === turn) resolving.value = false
  }
}

async function findAddress(point) {
  const id = ++turn
  resolving.value = true
  selected.value = null
  status.value = ''
  showPoint(point, false)
  try {
    const location = await addressAt(point)
    if (id !== turn) return
    if (!location) throw new Error('找不到具体地址')
    selected.value = { ...location, longitude: point[0].toFixed(6), latitude: point[1].toFixed(6) }
  } catch {
    if (id === turn) status.value = '无法获取这个点位的地址。请重新选点，或返回手填。'
  } finally {
    if (id === turn) resolving.value = false
  }
}

onBeforeUnmount(() => { turn++ })
</script>

<template>
  <section class="location-picker" aria-label="地图选点">
    <div class="picker-heading"><h4><MapPin :size="17" aria-hidden="true" /> 地图选点</h4>
      <button class="button button-quiet" type="button" @click="emit('close')">返回手填</button>
    </div>
    <template v-if="map">
      <label :for="inputId" class="form-field">搜索机构地址
        <span class="picker-input"><Search :size="16" aria-hidden="true" />
          <input :id="inputId" v-model.trim="keyword" type="search" autocomplete="off" maxlength="100" placeholder="例如：上海市黄浦区人民广场"
            @keydown.enter.prevent="suggestions[0] && choose(suggestions[0])" />
        </span>
      </label>
      <p v-if="searching || searchingStatus" class="picker-note" role="status">{{ searching ? '正在查找地址…' : searchingStatus }}</p>
      <ul v-if="suggestions.length" class="picker-suggestions plain-list" aria-label="地址建议">
        <li v-for="(place, index) in suggestions" :key="index">
          <button type="button" @click="choose(place)"><strong>{{ place.name }}</strong><span>{{ place.address }}</span></button>
        </li>
      </ul>
      <p class="picker-note">选择地址后，可点击地图或拖动图钉，把点位放在实际入口。</p>
    </template>
    <div class="picker-viewport">
      <div v-show="!failed" ref="host" class="picker-map" aria-label="机构选址地图" :aria-busy="pending"></div>
      <MapControls v-if="map" :map="map" :reset="resetView" hint="拖动平移，滚轮或双指缩放" />
    </div>
    <p v-if="pending" class="picker-note" role="status">正在加载地图…</p>
    <div v-if="failed" class="picker-actions">
      <p class="picker-note" role="status">地图暂不可用，请退出后手填地址和高德坐标。</p>
      <button type="button" class="button button-quiet" @click="retry">重试地图</button>
    </div>
    <p v-if="resolving || status" class="picker-note" role="status">{{ resolving ? '正在核对点位附近的地址…' : status }}</p>
    <div v-if="selected && map" class="picker-confirm" aria-live="polite">
      <div><strong>{{ selected.address }}</strong><p class="picker-note">行政区编码 {{ selected.cityCode }}</p></div>
      <button type="button" class="button button-primary" @click="emit('confirm', selected)">使用这个位置</button>
    </div>
  </section>
</template>

<style scoped>
.location-picker { display: grid; gap: .7rem; padding: .85rem; border: 1px solid var(--line); border-radius: 12px; background: var(--surface); }
.picker-heading, .picker-confirm, .picker-actions { display: flex; align-items: center; justify-content: space-between; gap: .75rem; flex-wrap: wrap; }
.picker-heading h4 { display: flex; align-items: center; gap: .45rem; font-size: 1rem; }
.picker-input { position: relative; display: block; }
.picker-input svg { position: absolute; top: 50%; left: .65rem; transform: translateY(-50%); color: var(--muted); }
.picker-input input { padding-inline-start: 2rem; }
.picker-note, .picker-suggestions span { font-size: .86rem; color: var(--muted); }
.picker-suggestions { max-height: 12rem; overflow: auto; border: 1px solid var(--line); border-radius: 8px; }
.picker-suggestions li + li { border-top: 1px solid var(--line); }
.picker-suggestions button { display: grid; gap: .15rem; padding: .55rem .75rem; width: 100%; text-align: start; background: none; border: 0; color: var(--ink); cursor: pointer; }
.picker-suggestions button:hover, .picker-suggestions button:focus-visible { background: var(--accent-soft); }
.picker-viewport { position: relative; }
.picker-map { height: clamp(16rem, 40vh, 25rem); border-radius: 8px; background: var(--paper); overflow: hidden; }
.picker-confirm { padding: .7rem; border-radius: 8px; background: var(--accent-soft); }
</style>
