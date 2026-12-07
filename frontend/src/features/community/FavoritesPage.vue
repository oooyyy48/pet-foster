<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Heart, RotateCw, Search, Sparkles, Star, Undo2, X } from 'lucide-vue-next'
import { pageNumber } from '@/shared/lib/fields'
import { useRead, useWrite } from '@/shared/composables/request'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import FavoriteCard from './FavoriteCard.vue'
import FavoriteInsights from './FavoriteInsights.vue'
import { addFavorite, listAllFavorites, removeFavorite } from './api'
import {
  averageRating,
  favoriteFilters,
  favoriteSorts,
  filterFavorites,
  isBookable,
  pageSlice,
  sortFavorites,
} from './favorites-presentation'
import './favorites.css'

const PAGE_SIZE = 9
const route = useRoute()
const router = useRouter()
const favorites = useRead(() => null, (_, signal) => listAllFavorites(signal), { keepDataOnReload: true })
const write = useWrite()
const filter = ref('all')
const sort = ref('recent')
const openingId = ref(null)
const removingId = ref(null)
const undo = ref(null)
let undoTimer = 0
let openingTimer = 0

const allItems = computed(() => favorites.data.value?.items || [])
const total = computed(() => favorites.data.value?.total ?? allItems.value.length)
const bookableCount = computed(() => allItems.value.filter(isBookable).length)
const ratingAverage = computed(() => averageRating(allItems.value))
const visible = computed(() => pageSlice(
  sortFavorites(filterFavorites(allItems.value, filter.value), sort.value),
  pageNumber(route.query.page),
  PAGE_SIZE,
))
const currentFilter = computed(() => favoriteFilters.find((item) => item.value === filter.value) || favoriteFilters[0])

watch([filter, sort], () => {
  if (Number(route.query.page) > 1) router.replace({ query: {} })
})

watch([visible, () => favorites.pending.value], () => {
  if (!favorites.pending.value && favorites.data.value && Number(route.query.page) !== visible.value.page) {
    router.replace({ query: visible.value.page > 1 ? { page: String(visible.value.page) } : {} })
  }
})

function preload() {
  import('@/features/catalog/InstitutionDetailPage.vue')
}

function openCard(item) {
  if (openingId.value) return
  openingId.value = item.institutionId
  clearTimeout(openingTimer)
  openingTimer = setTimeout(() => {
    router.push({ name: 'institution-detail', params: { id: item.institutionId } })
  }, 120)
}

function showUndo(item) {
  undo.value = { item }
  clearTimeout(undoTimer)
  undoTimer = setTimeout(() => { undo.value = null }, 8000)
}

function remove(item) {
  if (removingId.value) return
  removingId.value = item.institutionId
  write.run(async (signal) => {
    await removeFavorite(item.institutionId, signal)
    const data = favorites.data.value
    favorites.data.value = {
      ...data,
      items: data.items.filter((entry) => entry.institutionId !== item.institutionId),
      total: Math.max(0, data.total - 1),
    }
    showUndo(item)
  }).finally(() => { removingId.value = null })
}

function undoRemove() {
  const item = undo.value?.item
  if (!item) return
  undo.value = null
  clearTimeout(undoTimer)
  write.run(async (signal) => {
    await addFavorite(item.institutionId, signal)
    favorites.reload()
  })
}

function resetView() {
  filter.value = 'all'
  sort.value = 'recent'
}

onBeforeUnmount(() => {
  clearTimeout(undoTimer)
  clearTimeout(openingTimer)
})
</script>

<template>
  <div class="favorites-page">
    <header class="fav-heading page-heading">
      <div>
        <p class="fav-eyebrow"><Sparkles :size="14" aria-hidden="true" /> 心选名单</p>
        <h1>我的收藏</h1>
        <p>把喜欢的寄养机构留在这里，随时比较评分、价格与可订状态，一键回到机构主页。</p>
      </div>
      <RouterLink class="button button-primary fav-find" :to="{ name: 'institutions' }">
        <Search :size="16" aria-hidden="true" /> 查找寄养机构
      </RouterLink>
    </header>

    <WriteState :error="write.error.value" />

    <section v-if="!favorites.data.value" class="fav-state">
      <div v-if="favorites.pending.value" class="fav-skeleton" aria-busy="true" aria-label="正在加载收藏">
        <div class="fav-skeleton-stats">
          <span v-for="i in 3" :key="i" class="fav-shimmer" :style="{ '--i': i }"></span>
        </div>
        <div class="fav-skeleton-grid">
          <span v-for="i in 6" :key="i" class="fav-skeleton-card fav-shimmer" :style="{ '--i': i }"></span>
        </div>
      </div>
      <div v-else-if="favorites.error.value" class="fav-error">
        <StatusBlock kind="error" title="收藏读取失败" :message="favorites.error.value.message"
          :request-id="favorites.error.value.requestId">
          <button type="button" class="button button-quiet" @click="favorites.reload">重试</button>
        </StatusBlock>
      </div>
    </section>

    <template v-else-if="total === 0">
      <section class="fav-empty">
        <div class="fav-empty-art" aria-hidden="true">
          <Heart :size="30" />
          <span class="fav-empty-ring"></span>
        </div>
        <p class="fav-eyebrow"><Heart :size="14" aria-hidden="true" /> 从这里开始</p>
        <h2>还没有收藏的机构</h2>
        <p>浏览机构时点击右上角的收藏按钮，心仪的寄养之家就会出现在这里，方便随时回来比较和预约。</p>
        <div class="actions fav-empty-actions">
          <RouterLink class="button button-primary" :to="{ name: 'institutions' }">
            <Search :size="16" aria-hidden="true" /> 去发现机构
          </RouterLink>
          <button type="button" class="button button-quiet" @click="favorites.reload">
            <RotateCw :size="15" aria-hidden="true" /> 刷新列表
          </button>
        </div>
      </section>
    </template>

    <template v-else>
      <section class="fav-overview" aria-label="收藏概览">
        <div class="fav-stats">
          <article class="fav-stat">
            <span class="fav-stat-icon"><Heart :size="18" aria-hidden="true" /></span>
            <p>收藏机构</p>
            <strong>{{ total }}</strong>
          </article>
          <article class="fav-stat is-bookable">
            <span class="fav-stat-icon"><Sparkles :size="18" aria-hidden="true" /></span>
            <p>可预约</p>
            <strong>{{ bookableCount }}</strong>
          </article>
          <article class="fav-stat is-rating">
            <span class="fav-stat-icon"><Star :size="18" aria-hidden="true" /></span>
            <p>平均评分</p>
            <strong>{{ ratingAverage === null ? '—' : ratingAverage.toFixed(1) }}</strong>
          </article>
        </div>
        <FavoriteInsights :items="allItems" />
      </section>

      <p v-if="favorites.data.value?.truncated" class="fav-truncated" role="status">
        收藏数量较多，这里只展示最近的一部分。
      </p>

      <div class="fav-toolbar">
        <div class="fav-chips" role="group" aria-label="筛选收藏">
          <button v-for="option in favoriteFilters" :key="option.value" type="button" class="fav-chip"
            :class="{ 'is-active': filter === option.value }" :aria-pressed="filter === option.value"
            @click="filter = option.value">
            {{ option.label }}
          </button>
        </div>
        <label class="fav-sort">
          <span>排序</span>
          <select v-model="sort">
            <option v-for="option in favoriteSorts" :key="option.value" :value="option.value">{{ option.label }}</option>
          </select>
        </label>
      </div>

      <p class="fav-count" role="status">
        <strong>{{ visible.total }}</strong> 家机构 · 第 {{ visible.page }} / {{ visible.lastPage }} 页
      </p>

      <TransitionGroup v-if="visible.items.length" tag="ul" name="fav-grid" class="fav-grid">
        <li v-for="(item, index) in visible.items" :key="item.institutionId" class="fav-cell" :style="{ '--i': index }">
          <FavoriteCard :item="item" :index="index" :opening="openingId === item.institutionId"
            :busy="removingId === item.institutionId" @open="openCard" @remove="remove"
            @mouseenter="preload" @focusin="preload" />
        </li>
      </TransitionGroup>

      <section v-else class="fav-noresult">
        <p class="fav-noresult-title">当前「{{ currentFilter.label }}」下没有机构</p>
        <p>换个筛选条件，或回到全部收藏继续浏览。</p>
        <button type="button" class="button button-quiet" @click="resetView">查看全部收藏</button>
      </section>

      <PageLinks :result="visible" :to-page="(page) => ({ query: page > 1 ? { page: String(page) } : {} })" />
    </template>

    <Transition name="fav-toast">
      <div v-if="undo" class="fav-toast" role="status">
        <span class="fav-toast-icon"><Heart :size="15" aria-hidden="true" /></span>
        <p>已取消收藏「{{ undo.item.name }}」</p>
        <button type="button" class="fav-toast-undo" @click="undoRemove"><Undo2 :size="14" aria-hidden="true" /> 撤销</button>
        <button type="button" class="fav-toast-close" aria-label="关闭提示" @click="undo = null"><X :size="14" aria-hidden="true" /></button>
      </div>
    </Transition>
  </div>
</template>
