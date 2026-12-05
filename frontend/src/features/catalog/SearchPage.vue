<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, defineAsyncComponent, h, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead } from '@/shared/composables/request'
import { ApiError } from '@/shared/api/api-error'
import { pageNumber, species } from '@/shared/lib/fields'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import { searchInstitutions } from './api'
import { emptyFilters, filtersFrom, filterError, setCoordinates } from './stay-query'

const InstitutionMap = defineAsyncComponent({
  loader: () => import('./InstitutionMap.vue'),
  errorComponent: { render: () => h('p', { role: 'status' }, '地图暂不可用。可继续使用下方列表。') },
  timeout: 8000,
})
const route = useRoute()
const router = useRouter()
const mapVisible = ref(false)
const locating = ref(false)
const feedback = ref('')
const draft = reactive({ ...emptyFilters })
const filters = computed(() => filtersFrom(route.query))
const filter = computed(() => ({ ...filters.value, page: pageNumber(route.query.page), pageSize: 20 }))
const dates = computed(() => ({ checkIn: filters.value.checkIn || undefined, checkOut: filters.value.checkOut || undefined }))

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

function search() {
  feedback.value = filterError(draft)
  if (feedback.value) return
  const query = parameters(draft)
  if (router.resolve({ name: 'institutions', query }).fullPath === route.fullPath) reload()
  else router.push({ name: 'institutions', query })
}

function locate() {
  if (!navigator.geolocation) {
    feedback.value = '浏览器无法定位。可手动填入坐标，或按城市查找。'
    return
  }
  locating.value = true
  feedback.value = ''
  navigator.geolocation.getCurrentPosition((position) => {
    setCoordinates(draft, position)
    locating.value = false
  }, () => {
    feedback.value = '定位失败。可手动填入坐标，或继续按城市查找。'
    locating.value = false
  }, { timeout: 8000 })
}

function useMapCenter(coordinates) {
  Object.assign(draft, coordinates)
  if (draft.sort !== 'DISTANCE' && !draft.radiusKm) draft.sort = 'DISTANCE'
  search()
}
</script>

<template>
  <section class="shell simple-page catalog-page">
    <h1>查找寄养机构</h1>
    <form class="catalog-filter work-form" @submit.prevent="search">
      <div class="field-grid">
        <label class="form-field">机构关键词<input v-model.trim="draft.keyword" type="search" maxlength="80" placeholder="机构名称、地址或套餐" /></label>
        <label class="form-field">城市编码<input v-model.trim="draft.cityCode" inputmode="numeric" pattern="[0-9]{6}" maxlength="6" placeholder="例如 310101" /></label>
        <label class="form-field">宠物类型<select v-model="draft.petSpecies">
          <option value="">不限</option>
          <option v-if="draft.petSpecies && !species.some((item) => item.value === draft.petSpecies)" :value="draft.petSpecies">{{ draft.petSpecies }}</option>
          <option v-for="item in species" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select></label>
        <label class="form-field">排序<select v-model="draft.sort"><option value="RATING">评分优先</option><option value="PRICE">价格优先</option><option value="DISTANCE">距离优先</option></select></label>
        <label class="form-field">入住日期<input v-model="draft.checkIn" type="date" /></label>
        <label class="form-field">离店日期<input v-model="draft.checkOut" type="date" /></label>
        <label class="form-field">最低每晚价格<input v-model="draft.minPrice" inputmode="decimal" pattern="[0-9]{1,8}(\.[0-9]{1,2})?" /></label>
        <label class="form-field">最高每晚价格<input v-model="draft.maxPrice" inputmode="decimal" pattern="[0-9]{1,8}(\.[0-9]{1,2})?" /></label>
        <label class="form-field">最低评分<input v-model="draft.minRating" type="number" min="0" max="5" step="any" placeholder="0–5，留空不限" /></label>
      </div>
      <details class="location-fields" :open="draft.sort === 'DISTANCE' || !!draft.radiusKm">
        <summary>距离筛选与定位</summary>
        <div class="field-grid">
          <label class="form-field">经度<input v-model.trim="draft.longitude" inputmode="decimal" pattern="-?[0-9]{1,3}(\.[0-9]{1,6})?" /></label>
          <label class="form-field">纬度<input v-model.trim="draft.latitude" inputmode="decimal" pattern="-?[0-9]{1,2}(\.[0-9]{1,6})?" /></label>
          <label class="form-field">搜索半径（公里）<input v-model.trim="draft.radiusKm" inputmode="decimal" pattern="[0-9]+(\.[0-9]+)?" /></label>
        </div>
        <button type="button" class="button button-quiet" :disabled="locating" @click="locate">{{ locating ? '正在定位…' : '使用当前位置' }}</button>
      </details>
      <p v-if="feedback" class="field-error" role="alert">{{ feedback }}</p>
      <div class="actions work-form">
        <button type="submit" class="button button-primary">搜索</button>
        <button type="button" class="button button-quiet" @click="Object.assign(draft, emptyFilters); search()">清除筛选</button>
      </div>
    </form>
    <section class="work-section catalog-results">
      <div class="page-heading">
        <h2>搜索结果<span v-if="data" class="result-count"> · {{ data.total }} 家</span></h2>
        <button class="button button-quiet" type="button" :aria-expanded="mapVisible" @click="mapVisible = !mapVisible">{{ mapVisible ? '收起地图' : '显示地图' }}</button>
      </div>
      <InstitutionMap v-if="mapVisible" :items="data?.items || []" :dates="dates" @center="useMapCenter" />
      <ReadState :pending="pending" :error="error" @retry="reload">
        <StatusBlock v-if="!data?.items.length" title="这一页没有寄养机构" message="试试调整日期或其他筛选条件。" />
        <ul v-else class="catalog-list" aria-label="机构列表">
          <li v-for="item in data.items" :key="item.id">
            <div>
              <h3><RouterLink :to="{ name: 'institution-detail', params: { id: item.id }, query: dates }">{{ item.name }}</RouterLink></h3>
              <p>{{ item.address }}<template v-if="item.distanceKm != null"> · {{ Number(item.distanceKm).toFixed(1) }} 公里</template></p>
              <p>{{ item.ratingCount ? item.ratingAvg + ' 分 · ' + item.ratingCount + ' 条评价' : '暂无评分' }}</p>
            </div>
            <p v-if="item.minNightlyPrice != null" class="price"><MoneyAmount :value="item.minNightlyPrice" /> 起 / 晚</p>
          </li>
        </ul>
        <PageLinks v-if="data" :result="data" :to-page="toPage" />
      </ReadState>
    </section>
  </section>
</template>
