<script setup>
import { computed, defineAsyncComponent, h, nextTick, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { LocateFixed, Map as MapIcon, Search, SlidersHorizontal, X } from 'lucide-vue-next'
import { useRead } from '@/shared/composables/request'
import { ApiError } from '@/shared/api/api-error'
import { pageNumber, species } from '@/shared/lib/fields'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import { convertGps, GCJ02 } from '@/shared/maps/amap'
import { searchInstitutions } from './api'
import { activeFilters, areaKeys, clearGeo, emptyFilters, filtersFrom, filterError, hasLegacyCoordinates, mapBounds, nearbyKeys, ratingOptions, sortOptions } from './stay-query'
import InstitutionCard from './InstitutionCard.vue'
import InstitutionQuickView from './InstitutionQuickView.vue'

const InstitutionMap = defineAsyncComponent({
  loader: () => import('./InstitutionMap.vue'),
  errorComponent: { render: () => h('p', { role: 'status' }, '地图暂不可用。可继续使用下方列表。') },
  timeout: 8000,
})
const route = useRoute()
const router = useRouter()
const mapVisible = ref(Boolean(mapBounds(filtersFrom(route.query))))
const mapReady = ref(false)
const locationView = ref(null)
const highlighted = ref(null)
const nearbyRadius = ref('5')
const locationFeedback = ref('')
const filtersOpen = ref(false)
const locating = ref(false)
const feedback = ref('')
const selected = ref(null)
const mapToggle = ref(null)
let previewTrigger
let disposed = false
const draft = reactive({ ...emptyFilters })
const filters = computed(() => filtersFrom(route.query))
const bounds = computed(() => mapBounds(filters.value))
const filter = computed(() => ({ ...filters.value, page: pageNumber(route.query.page), pageSize: 20 }))
const dates = computed(() => ({ checkIn: filters.value.checkIn || undefined, checkOut: filters.value.checkOut || undefined }))
const chips = computed(() => activeFilters(filters.value))
const panelCount = computed(() => chips.value.filter((chip) => chip.key !== 'keyword').length)
const speciesChoices = computed(() => [
  { value: '', label: '不限' },
  ...species,
  ...(draft.petSpecies && !species.some((item) => item.value === draft.petSpecies) ? [{ value: draft.petSpecies, label: draft.petSpecies }] : []),
])
const ratingChoices = computed(() => ratingOptions.some((item) => item.value === draft.minRating)
  ? ratingOptions
  : [...ratingOptions, { value: draft.minRating, label: draft.minRating + ' 分以上' }])

watch(filters, (value) => {
  Object.assign(draft, value)
  feedback.value = ''
}, { immediate: true })

function parameters(value) {
  return Object.fromEntries(Object.entries(value).filter(([, entry]) => entry !== ''))
}

const { data, pending, error, reload } = useRead(filter, (value, signal) => {
  const message = filterError(value)
  if (message) throw new ApiError('INVALID_FILTER', message)
  return searchInstitutions(parameters(value), signal)
})
const toPage = (page) => ({ name: 'institutions', query: { ...parameters(filters.value), page } })
const detailLink = (item) => ({ name: 'institution-detail', params: { id: item.id }, query: dates.value })

function applyFilters(value) {
  feedback.value = filterError(value)
  if (feedback.value) {
    filtersOpen.value = true
    return
  }
  filtersOpen.value = false
  const query = parameters(value)
  if (router.resolve({ name: 'institutions', query }).fullPath === route.fullPath) reload()
  else router.push({ name: 'institutions', query })
}

function search() {
  const next = { ...draft }
  if (nearbyKeys.some((key) => next[key])) {
    clearGeo(next, areaKeys)
    next.coordinateSystem = GCJ02
  }
  applyFilters(next)
}

function clearFilters() {
  locationView.value = null
  Object.assign(draft, emptyFilters)
  search()
}

function removeChip(chip) {
  const next = { ...filters.value }
  clearGeo(next, chip.keys)
  if (chip.keys.includes('longitude')) locationView.value = null
  router.push({ name: 'institutions', query: parameters(next) })
}

async function locate() {
  if (!navigator.geolocation) {
    locationFeedback.value = '浏览器无法定位。可手填高德坐标，或按城市查找。'
    return
  }
  locating.value = true
  locationFeedback.value = ''
  try {
    const { coords } = await new Promise((resolve, reject) => navigator.geolocation.getCurrentPosition(resolve, reject, { timeout: 8000 }))
    if (disposed) return
    const point = await convertGps([coords.longitude, coords.latitude])
    if (disposed) return
    const next = { ...filters.value }
    clearGeo(next, areaKeys)
    Object.assign(next, { longitude: point[0].toFixed(6), latitude: point[1].toFixed(6),
      radiusKm: nearbyRadius.value, coordinateSystem: GCJ02, sort: 'DISTANCE' })
    locationView.value = point
    mapVisible.value = true
    applyFilters(next)
  } catch {
    locationFeedback.value = '无法获取或转换当前位置。可手填高德坐标，或继续按城市查找。'
  } finally {
    locating.value = false
  }
}

onBeforeUnmount(() => { disposed = true })

function searchArea(area) {
  const next = { ...filters.value }
  clearGeo(next, nearbyKeys)
  locationView.value = null
  applyFilters({ ...next, ...area, coordinateSystem: GCJ02 })
}

function toggleMap() {
  mapVisible.value = !mapVisible.value
  if (!mapVisible.value) {
    mapReady.value = false
    highlighted.value = null
  }
}

function openPreview(item, trigger) {
  previewTrigger = trigger
  selected.value = item
}

async function closePreview() {
  selected.value = null
  await nextTick()
  const trigger = previewTrigger?.isConnected ? previewTrigger : mapToggle.value
  trigger?.focus({ preventScroll: true })
  previewTrigger = null
}

function clearCardHighlight(event, id) {
  if ((!event.relatedTarget || !(event.relatedTarget instanceof Node) || !event.currentTarget.contains(event.relatedTarget))
    && highlighted.value === id) highlighted.value = null
}
</script>

<template>
  <section class="catalog-page">
    <header class="catalog-hero">
      <div class="shell">
        <p class="catalog-eyebrow">寄养机构</p>
        <h1>查找寄养机构</h1>
        <p class="catalog-lede">按城市、日期和预算筛选，为毛孩子找一个安心的临时的家。</p>
        <form class="catalog-search" role="search" @submit.prevent="search">
          <Search class="catalog-search-icon" :size="20" aria-hidden="true" />
          <label class="visually-hidden" for="catalog-keyword">机构关键词</label>
          <input id="catalog-keyword" v-model.trim="draft.keyword" type="search" maxlength="80" placeholder="搜索机构名称、地址或套餐" />
          <button type="submit" class="button button-primary">搜索</button>
        </form>
        <button class="button button-quiet filter-toggle" type="button" aria-controls="catalog-filters" :aria-expanded="filtersOpen" @click="filtersOpen = !filtersOpen">
          <SlidersHorizontal :size="17" aria-hidden="true" />{{ filtersOpen ? '收起筛选' : '筛选条件' }}<span v-if="panelCount" class="filter-count">{{ panelCount }}</span>
        </button>
      </div>
    </header>

    <div class="shell catalog-layout">
      <aside id="catalog-filters" class="filter-panel" :class="{ open: filtersOpen }" aria-label="筛选条件">
        <form class="filter-form" @submit.prevent="search">
          <div class="filter-head">
            <h2>筛选条件</h2>
            <button type="button" class="filter-reset" @click="clearFilters">清除筛选</button>
          </div>

          <label class="filter-field">城市
            <input v-model.trim="draft.cityCode" inputmode="numeric" pattern="[0-9]{6}" maxlength="6" placeholder="城市编码，如 310101" aria-describedby="city-hint" />
            <small id="city-hint">填写 6 位行政区划编码</small>
          </label>

          <fieldset class="filter-field">
            <legend>宠物类型</legend>
            <div class="choice-row">
              <label v-for="item in speciesChoices" :key="item.value" class="choice">
                <input v-model="draft.petSpecies" type="radio" name="petSpecies" :value="item.value" />{{ item.label }}
              </label>
            </div>
          </fieldset>

          <fieldset class="filter-field">
            <legend>优先条件</legend>
            <div class="choice-row">
              <label v-for="item in sortOptions" :key="item.value" class="choice">
                <input v-model="draft.sort" type="radio" name="sort" :value="item.value" />{{ item.label }}
              </label>
            </div>
          </fieldset>

          <fieldset class="filter-field">
            <legend>寄养日期</legend>
            <div class="pair-row">
              <label class="sub-field">入住日期<input v-model="draft.checkIn" type="date" /></label>
              <label class="sub-field">离店日期<input v-model="draft.checkOut" type="date" :min="draft.checkIn || undefined" /></label>
            </div>
          </fieldset>

          <fieldset class="filter-field">
            <legend>理想价格区间<span>（元 / 晚）</span></legend>
            <div class="price-row">
              <span class="price-input"><span aria-hidden="true">¥</span><input v-model="draft.minPrice" aria-label="最低每晚价格" placeholder="最低" inputmode="decimal" pattern="[0-9]{1,8}(\.[0-9]{1,2})?" /></span>
              <span class="price-sep" aria-hidden="true">—</span>
              <span class="price-input"><span aria-hidden="true">¥</span><input v-model="draft.maxPrice" aria-label="最高每晚价格" placeholder="最高" inputmode="decimal" pattern="[0-9]{1,8}(\.[0-9]{1,2})?" /></span>
            </div>
          </fieldset>

          <fieldset class="filter-field">
            <legend>最低评分</legend>
            <div class="choice-row">
              <label v-for="item in ratingChoices" :key="item.value" class="choice">
                <input v-model="draft.minRating" type="radio" name="minRating" :value="item.value" />{{ item.label }}
              </label>
            </div>
          </fieldset>

          <details class="location-fields" :open="draft.sort === 'DISTANCE' || !!draft.radiusKm">
            <summary>距离筛选与定位</summary>
            <div class="location-grid">
              <label class="sub-field">高德经度<input v-model.trim="draft.longitude" inputmode="decimal" pattern="-?[0-9]{1,3}(\.[0-9]{1,6})?" /></label>
              <label class="sub-field">高德纬度<input v-model.trim="draft.latitude" inputmode="decimal" pattern="-?[0-9]{1,2}(\.[0-9]{1,6})?" /></label>
              <label class="sub-field location-radius">搜索半径（公里）<input v-model.trim="draft.radiusKm" inputmode="decimal" pattern="[0-9]+(\.[0-9]+)?" /></label>
            </div>
          </details>

          <p v-if="feedback" class="field-error" role="alert">{{ feedback }}</p>
          <button type="submit" class="button button-primary filter-submit">应用筛选</button>
        </form>
      </aside>

      <section class="catalog-results" aria-labelledby="catalog-results-title">
        <div class="results-toolbar">
          <h2 id="catalog-results-title">搜索结果<span v-if="data" class="result-count"> · {{ data.total }} 家</span></h2>
          <div class="results-actions">
            <div class="nearby-controls">
              <select v-model="nearbyRadius" aria-label="附近搜索半径" :disabled="locating">
                <option value="3">3 公里</option><option value="5">5 公里</option><option value="10">10 公里</option>
              </select>
              <button type="button" class="button button-quiet" :disabled="locating" @click="locate">
                <LocateFixed :size="17" aria-hidden="true" /> {{ locating ? '正在定位…' : '查找附近' }}
              </button>
            </div>
            <button ref="mapToggle" class="button button-quiet" type="button" :aria-expanded="mapVisible" @click="toggleMap">
              <MapIcon :size="17" aria-hidden="true" />
              <span v-if="mapVisible && mapReady" class="map-toggle-mobile">返回列表</span>
              <span :class="{ 'map-toggle-desktop': mapVisible && mapReady }">{{ mapVisible ? '收起地图' : '显示地图' }}</span>
            </button>
          </div>
        </div>

        <p v-if="locationFeedback" class="location-feedback" role="status">{{ locationFeedback }}</p>
        <p v-if="hasLegacyCoordinates(route.query)" class="location-feedback" role="status">已忽略旧链接的坐标。可重新定位或选择地图区域，其他筛选已保留。</p>
        <ul v-if="chips.length" class="active-chips" aria-label="已应用的筛选">
          <li v-for="chip in chips" :key="chip.key">
            <button type="button" :aria-label="'移除筛选 ' + chip.label" @click="removeChip(chip)">{{ chip.label }}<X :size="14" aria-hidden="true" /></button>
          </li>
        </ul>

        <div class="results-layout" :class="{ 'with-map': mapVisible && mapReady }">
          <InstitutionMap v-if="mapVisible" :items="data?.items ?? null" :bounds="bounds" :location-view="locationView"
            :highlighted="highlighted" @area="searchArea" @open="openPreview" @highlight="highlighted = $event"
            @ready="mapReady = $event" />

          <div class="results-list">
            <div v-if="pending" class="card-grid" aria-busy="true">
              <p class="visually-hidden" role="status">正在读取…</p>
              <div v-for="index in 6" :key="index" class="card-skeleton" aria-hidden="true"><span /><i /><i /><i /></div>
            </div>
            <StatusBlock v-else-if="error" kind="error" :title="error.status === 404 ? '资源不存在或无法访问' : '读取失败'" :message="error.message" :request-id="error.requestId">
              <button type="button" class="button button-quiet" @click="reload">重试</button>
            </StatusBlock>
            <template v-else-if="data">
              <StatusBlock v-if="!data.items.length" title="这一页没有寄养机构" message="试试调整日期或其他筛选条件。">
                <button v-if="chips.length" type="button" class="button button-quiet" @click="clearFilters">清除全部筛选</button>
              </StatusBlock>
              <ul v-else class="card-grid" aria-label="机构列表">
                <li v-for="item in data.items" :key="item.id" :class="{ 'map-highlighted': highlighted === item.id }"
                  @pointerenter="highlighted = item.id" @pointerleave="clearCardHighlight($event, item.id)"
                  @focusin="highlighted = item.id" @focusout="clearCardHighlight($event, item.id)">
                  <InstitutionCard :item="item" :to="detailLink(item)" @open="openPreview" />
                </li>
              </ul>
            </template>
          </div>
          <p v-if="mapVisible && mapReady && pending" class="map-mobile-status" role="status">正在读取寄养机构…</p>
          <p v-else-if="mapVisible && mapReady && data && !data.items.length" class="map-mobile-status" role="status">当前没有匹配的机构。可调整筛选或重新选择区域。</p>
          <div v-else-if="mapVisible && mapReady && error" class="map-mobile-status">
            <p role="status">{{ error.message }}</p><button type="button" class="button button-quiet" @click="reload">重试</button>
          </div>
        </div>
        <PageLinks v-if="data" :result="data" :to-page="toPage" />
      </section>
    </div>

    <InstitutionQuickView v-if="selected" :key="selected.id" :item="selected" :dates="dates" @close="closePreview" />
  </section>
</template>

<style scoped>
.catalog-page { padding-bottom: 4rem; }
.visually-hidden { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); white-space: nowrap; }
.catalog-hero {
  position: relative;
  padding: clamp(2.2rem, 5vw, 3.4rem) 0 clamp(2rem, 4vw, 2.6rem);
  background:
    radial-gradient(ellipse 60% 90% at 88% 0%, rgb(201 220 190 / .55), transparent 70%),
    radial-gradient(ellipse 50% 80% at 0% 100%, rgb(243 222 192 / .55), transparent 70%);
  border-bottom: 1px solid rgb(89 74 53 / .12);
}
.catalog-eyebrow { color: var(--accent); font-size: .85rem; font-weight: 700; letter-spacing: .14em; }
.catalog-hero h1 { margin-top: .3rem; font-size: clamp(1.9rem, 4.2vw, 2.7rem); font-family: "Noto Serif SC", "Songti SC", serif; letter-spacing: .02em; }
.catalog-lede { margin-top: .5rem; max-width: 34rem; }
.catalog-search {
  position: relative;
  display: flex;
  align-items: center;
  gap: .5rem;
  max-width: 44rem;
  margin-top: 1.5rem;
  padding: .4rem .4rem .4rem 1rem;
  background: var(--surface);
  border: 1px solid rgb(89 74 53 / .22);
  border-radius: 999px;
  box-shadow: 0 10px 30px -18px rgb(49 38 21 / .45);
  transition: border-color .2s ease, box-shadow .2s ease;
}
.catalog-search:focus-within { border-color: var(--accent); box-shadow: 0 0 0 4px rgb(56 81 57 / .14), 0 10px 30px -18px rgb(49 38 21 / .45); }
.catalog-search-icon { flex: none; color: var(--muted); }
.catalog-search input { flex: 1; min-height: 44px; padding: .3rem .25rem; border: 0; background: transparent; font-size: 1.02rem; }
.catalog-search input:focus-visible { outline: none; }
.catalog-search .button { flex: none; min-width: 5.5rem; border-radius: 999px; }

.catalog-layout { display: grid; grid-template-columns: 17.5rem minmax(0, 1fr); align-items: start; gap: 2rem; margin-top: 2rem; }
.filter-panel { position: sticky; top: calc(var(--header-height) + 1rem); max-height: calc(100vh - var(--header-height) - 2rem); overflow: auto; scrollbar-width: thin; scrollbar-color: var(--line) transparent; }
.filter-form { display: grid; gap: 1.15rem; padding: 1.2rem; background: var(--surface); border: 1px solid rgb(89 74 53 / .14); border-radius: 16px; }
.filter-head { display: flex; align-items: center; justify-content: space-between; gap: .5rem; }
.filter-head h2 { font-size: 1.08rem; }
.filter-reset { padding: .25rem 0; border: 0; background: none; color: var(--accent); font-size: .88rem; font-weight: 650; cursor: pointer; }
.filter-reset:hover { text-decoration: underline; }
.filter-field { display: grid; gap: .4rem; min-width: 0; margin: 0; padding: 0; border: 0; font-weight: 650; font-size: .92rem; }
.filter-field legend { padding: 0; margin-bottom: .4rem; }
.filter-field legend span { color: var(--muted); font-weight: 400; font-size: .82rem; }
.filter-field small { color: var(--muted); font-weight: 400; font-size: .78rem; }
.filter-field input:not([type="radio"]) { font-weight: 400; }
.sub-field { display: grid; gap: .25rem; min-width: 0; font-size: .82rem; font-weight: 500; color: var(--muted); }
.pair-row { display: grid; gap: .55rem; }
.choice-row { display: flex; flex-wrap: wrap; gap: .4rem; }
.choice {
  position: relative;
  display: inline-flex;
  align-items: center;
  min-height: 36px;
  padding: .25rem .8rem;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: var(--paper);
  color: var(--ink);
  font-size: .88rem;
  font-weight: 500;
  cursor: pointer;
  transition: background .15s ease, border-color .15s ease, color .15s ease;
}
.choice input { position: absolute; opacity: 0; pointer-events: none; }
.choice:hover { border-color: var(--accent); }
.choice:has(input:checked) { background: var(--accent); border-color: var(--accent); color: white; font-weight: 650; }
.choice:has(input:focus-visible) { outline: 3px solid #526c40; outline-offset: 2px; }
.price-row { display: grid; grid-template-columns: minmax(0, 1fr) auto minmax(0, 1fr); align-items: center; gap: .4rem; }
.price-input { position: relative; display: block; min-width: 0; }
.price-input > span { position: absolute; left: .7rem; top: 50%; transform: translateY(-50%); color: var(--muted); font-weight: 500; pointer-events: none; }
.price-input input { padding-left: 1.6rem; }
.price-sep { color: var(--muted); font-weight: 400; }
.location-fields { margin: 0; padding-top: .9rem; border-top: 1px dashed rgb(89 74 53 / .22); }
.location-fields summary { font-size: .92rem; }
.location-grid { display: grid; grid-template-columns: 1fr 1fr; gap: .55rem; margin-top: .65rem; }
.location-radius { grid-column: 1 / -1; }
.filter-submit { width: 100%; }

.results-toolbar { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: .75rem 1rem; }
.results-toolbar h2 { font-size: 1.3rem; }
.results-actions { display: flex; flex-wrap: wrap; gap: .5rem; }
.results-actions .button, .filter-toggle { gap: .4rem; border-radius: 999px; background: var(--surface); }
.filter-toggle { display: none; margin-top: .9rem; }
.filter-count { display: inline-grid; place-items: center; min-width: 1.3rem; height: 1.3rem; padding: 0 .3rem; border-radius: 999px; background: var(--accent); color: white; font-size: .75rem; }
.active-chips { display: flex; flex-wrap: wrap; gap: .45rem; margin: .9rem 0 0; padding: 0; list-style: none; }
.active-chips button {
  display: inline-flex;
  align-items: center;
  gap: .3rem;
  min-height: 32px;
  padding: .2rem .55rem .2rem .75rem;
  border: 1px solid rgb(56 81 57 / .25);
  border-radius: 999px;
  background: var(--accent-soft);
  color: var(--accent);
  font-size: .84rem;
  font-weight: 600;
  cursor: pointer;
}
.active-chips button:hover { border-color: var(--accent); }
.nearby-controls { display: flex; align-items: center; gap: .35rem; }
.nearby-controls select { width: auto; }
.location-feedback { margin-top: .55rem; font-size: .88rem; color: var(--muted); }
.results-layout { display: grid; min-width: 0; gap: 1rem; margin-top: 1rem; }
.results-list { min-width: 0; }
.results-list .card-grid { margin-top: 0; }
.map-mobile-status, .map-toggle-mobile { display: none; }
.map-highlighted :deep(.institution-card) { outline: 2px solid var(--accent); outline-offset: 2px; }
@media (min-width: 70rem) {
  .results-layout.with-map { grid-template-columns: minmax(0, .88fr) minmax(0, 1.12fr); }
  .with-map :deep(.catalog-map) { grid-area: 1 / 2; position: sticky; top: calc(var(--header-height) + .75rem); }
  .with-map .results-list { grid-area: 1 / 1; }
  .with-map .card-grid { grid-template-columns: 1fr; }
}
@media (max-width: 44rem) {
  .results-actions { gap: .35rem; }
  .nearby-controls select { width: 5.25rem; padding-inline: .5rem; }
  .map-toggle-mobile { display: inline; }
  .map-toggle-desktop { display: none; }
  .with-map .results-list { display: none; }
  .map-mobile-status { display: block; font-size: .9rem; }
}
.catalog-results > .status-block { margin-top: 1.2rem; }
.card-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(17rem, 100%), 1fr)); gap: 1.25rem; margin: 1.2rem 0 0; padding: 0; list-style: none; }
.card-grid > li { display: flex; min-width: 0; }
.card-grid > li > * { flex: 1; }
.card-skeleton { display: grid; gap: .6rem; padding-bottom: 1.2rem; overflow: hidden; border-radius: 16px; background: var(--surface); border: 1px solid rgb(89 74 53 / .1); }
.card-skeleton span { aspect-ratio: 4 / 3; background: var(--tint); }
.card-skeleton i { height: .8rem; margin-inline: 1.1rem; border-radius: 6px; background: var(--tint); }
.card-skeleton i:nth-of-type(1) { width: 60%; height: 1.1rem; }
.card-skeleton i:nth-of-type(3) { width: 40%; }
@media (prefers-reduced-motion: no-preference) {
  .card-skeleton :is(span, i) { animation: skeleton-pulse 1.4s ease-in-out infinite; }
  .card-grid > li { animation: card-in .45s cubic-bezier(.22, 1, .36, 1) both; }
  .card-grid > li:nth-child(2) { animation-delay: .04s; }
  .card-grid > li:nth-child(3) { animation-delay: .08s; }
  .card-grid > li:nth-child(4) { animation-delay: .12s; }
  .card-grid > li:nth-child(5) { animation-delay: .16s; }
  .card-grid > li:nth-child(n + 6) { animation-delay: .2s; }
}
@keyframes skeleton-pulse { 50% { opacity: .55; } }
@keyframes card-in { from { opacity: 0; transform: translateY(10px); } }
.catalog-results :deep(.pagination) { justify-content: center; margin-top: 2rem; }

@media (max-width: 900px) {
  .catalog-layout { grid-template-columns: minmax(0, 1fr); gap: 1rem; margin-top: 1.4rem; }
  .filter-panel { position: static; max-height: none; overflow: visible; }
  .filter-panel:not(.open) { display: none; }
  .filter-toggle { display: inline-flex; }
  .pair-row { grid-template-columns: 1fr 1fr; }
}
@media (max-width: 480px) {
  .catalog-search { padding-left: .8rem; }
  .catalog-search .button { min-width: 4.5rem; padding-inline: .8rem; }
  .pair-row { grid-template-columns: minmax(0, 1fr); }
}
</style>
