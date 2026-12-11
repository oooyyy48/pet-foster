<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowRight, BellRing, CalendarHeart, HeartHandshake, PawPrint, RefreshCw, Repeat2, Search, SearchX, ShieldAlert, Users, X } from 'lucide-vue-next'
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import { useRead } from '@/shared/composables/request'
import { pageNumber } from '@/shared/lib/fields'
import { useInstitutionProfile } from '@/features/institution/profile.store'
import { customerSummary, customers } from '../api'
import CountUp from './CountUp.vue'
import { absoluteTime, avatarHue, customerFlags, displayName, initialOf, relativeDay, segments } from './presentation'
import './customers.css'

const route = useRoute()
const router = useRouter()
const institution = useInstitutionProfile()
const zone = computed(() => institution.profile?.timeZone || 'Asia/Shanghai')

const queryText = key => typeof route.query[key] === 'string' ? route.query[key].trim().slice(0, 80) : ''
const filters = computed(() => ({
  keyword: queryText('keyword'),
  segment: Object.hasOwn(segments, route.query.segment) ? route.query.segment : 'ALL',
  page: pageNumber(route.query.page),
}))
const list = useRead(filters, ({ keyword, segment, page }, signal) => customers('', {
  page, keyword: keyword || undefined, segment: segment === 'ALL' ? undefined : segment,
}, signal), { keepDataOnChange: true })
const summary = useRead(() => 'summary', (_, signal) => customerSummary(signal), { keepDataOnReload: true })

const items = computed(() => list.data.value?.items || [])
const firstLoad = computed(() => list.pending.value && !list.data.value)
const refreshing = computed(() => list.pending.value && !!list.data.value)
const searching = computed(() => !!filters.value.keyword)
const listKey = computed(() => JSON.stringify(list.dataSource.value))
// Rows only stagger in after the first result; the route entrance animates that one.
const animateRows = ref(false)
watch(() => list.data.value, (value, previous) => { if (previous) animateRows.value = true })

const tiles = computed(() => {
  const value = summary.data.value
  const share = value?.customers ? Math.round(value.returning / value.customers * 100) : 0
  return [
    { key: 'ALL', icon: Users, count: value?.customers, hint: '在本店有过预约' },
    { key: 'FOLLOW_UP', icon: BellRing, count: value?.followUp, tone: 'warn',
      hint: value?.followUp ? '有预约等你接单' : '没有待接单的预约' },
    { key: 'ACTIVE', icon: CalendarHeart, count: value?.active, tone: 'care',
      hint: value ? `其中 ${value.inCare} 只宠物在店` : '待付款、待入住或在店' },
    { key: 'RETURNING', icon: Repeat2, count: value?.returning, tone: 'loyal',
      hint: value?.customers ? `占全部客户 ${share}%` : '预约过 2 次及以上' },
  ]
})

const clean = query => Object.fromEntries(Object.entries(query).filter(([, value]) => value && value !== 'ALL'))
const segmentTo = key => ({ query: clean({ keyword: filters.value.keyword, segment: key }) })
const toPage = page => ({ query: clean({ ...filters.value, page: page > 1 ? page : undefined }) })
const profileTo = item => ({ name: 'institution-customer', params: { id: item.id } })

const draft = ref(filters.value.keyword)
watch(() => filters.value.keyword, value => { if (value !== draft.value.trim()) draft.value = value })
let typing
function applySearch(replace = false) {
  clearTimeout(typing)
  const target = { query: clean({ keyword: draft.value.trim().slice(0, 80), segment: filters.value.segment }) }
  if (router.resolve(target).fullPath === route.fullPath) return
  replace ? router.replace(target) : router.push(target)
}
watch(draft, () => {
  clearTimeout(typing)
  typing = setTimeout(() => applySearch(true), 360)
})
const searchInput = ref()
function clearSearch() {
  draft.value = ''
  applySearch()
  searchInput.value?.focus()
}
onBeforeUnmount(() => clearTimeout(typing))

function reload() {
  list.reload()
  summary.reload()
}

const resultLine = computed(() => {
  const total = list.data.value?.total ?? 0
  const scope = filters.value.segment === 'ALL' ? '' : `「${segments[filters.value.segment]}」中`
  return searching.value ? `${scope}找到 ${total} 位与「${filters.value.keyword}」相关的客户` : `${scope}共 ${total} 位客户，按最近预约排序`
})
const empty = computed(() => {
  if (searching.value) return { icon: SearchX, title: `没有找到「${filters.value.keyword}」`, message: '换个昵称、手机号或宠物名试试，也可以清空搜索查看全部客户。' }
  return ({
    FOLLOW_UP: { icon: BellRing, tone: 'calm', title: '待确认的预约都处理完了', message: '新的预约提交后会出现在这里。' },
    ACTIVE: { icon: CalendarHeart, title: '暂时没有进行中的预约', message: '待付款、待入住和在店的客户会出现在这里。' },
    RETURNING: { icon: HeartHandshake, title: '还没有回头客', message: '客户在本店预约第二次后，会出现在这里。' },
  })[filters.value.segment] || { icon: Users, title: '还没有机构客户', message: '客户在本店下单后，会自动出现在这里。' }
})
</script>

<template>
  <div class="cx-surface">
    <header class="cx-head" data-page-enter="shell">
      <div>
        <h1>机构客户</h1>
        <p>先接住待确认的预约，再照看在店的毛孩子；老客人的偏好都在档案里。</p>
      </div>
      <button type="button" class="button button-quiet cx-refresh" :disabled="list.pending.value" @click="reload">
        <RefreshCw :size="16" :class="{ 'cx-spin': refreshing }" aria-hidden="true" />
        {{ refreshing ? '刷新中…' : '刷新' }}
      </button>
    </header>

    <p v-if="summary.error.value" class="cx-summary-error" role="alert">
      <ShieldAlert :size="15" aria-hidden="true" />
      <span>客户概览暂时无法读取，分组数字可能不是最新。</span>
      <button type="button" @click="summary.reload()">重试</button>
    </p>

    <nav class="cx-tiles" aria-label="客户分组" data-page-enter="shell">
      <RouterLink v-for="tile in tiles" :key="tile.key" :to="segmentTo(tile.key)" class="cx-tile"
        :data-tone="tile.tone" :class="{ 'is-active': filters.segment === tile.key, 'has-work': tile.key === 'FOLLOW_UP' && tile.count > 0 }"
        :aria-current="filters.segment === tile.key ? 'page' : undefined">
        <span class="cx-tile-top">
          <span class="cx-tile-icon" aria-hidden="true"><component :is="tile.icon" :size="17" /></span>
          <span class="cx-tile-label">{{ segments[tile.key] }}</span>
        </span>
        <strong class="cx-tile-count"><CountUp :value="tile.count ?? null" /></strong>
        <span class="cx-tile-hint">{{ tile.hint }}</span>
      </RouterLink>
    </nav>

    <section class="cx-board" aria-labelledby="cx-board-title" data-page-enter="shell">
      <form class="cx-toolbar" role="search" @submit.prevent="applySearch()">
        <h2 id="cx-board-title" class="visually-hidden">客户列表</h2>
        <label class="cx-search">
          <Search class="cx-search-icon" :size="18" aria-hidden="true" />
          <span class="visually-hidden">搜索客户</span>
          <input ref="searchInput" v-model="draft" type="search" maxlength="80" autocomplete="off"
            placeholder="搜索昵称、手机号或宠物名" enterkeyhint="search" />
          <Transition name="cx-pop">
            <button v-if="draft" type="button" class="cx-search-clear" aria-label="清空搜索" @click="clearSearch">
              <X :size="15" aria-hidden="true" />
            </button>
          </Transition>
        </label>
        <p class="cx-result-line" aria-live="polite">
          <template v-if="list.data.value">{{ resultLine }}</template>
        </p>
      </form>

      <div class="cx-progress" :class="{ 'is-on': refreshing }" aria-hidden="true" />
      <span hidden :data-page-enter-state="firstLoad ? 'pending' : list.error.value && !list.data.value ? 'settled' : 'ready'" />

      <div v-if="firstLoad" class="cx-skeletons" role="status" aria-busy="true">
        <span class="visually-hidden">正在读取客户…</span>
        <div v-for="n in 5" :key="n" class="cx-skeleton" aria-hidden="true">
          <span class="cx-sk-avatar" /><span class="cx-sk-lines"><i /><i /></span><span class="cx-sk-pill" />
        </div>
      </div>

      <div v-else-if="list.error.value" class="cx-state" data-tone="error" role="alert">
        <span class="cx-state-icon" aria-hidden="true"><ShieldAlert :size="20" /></span>
        <div>
          <h3>{{ list.error.value.status === 403 ? '没有访问权限' : '客户列表读取失败' }}</h3>
          <p>{{ list.error.value.message }}</p>
          <p v-if="list.error.value.requestId" class="cx-ref">请求编号 {{ list.error.value.requestId }}</p>
        </div>
        <button type="button" class="button button-quiet" @click="reload">重新加载</button>
      </div>

      <div v-else-if="!items.length" class="cx-state" :data-tone="empty.tone" role="status">
        <span class="cx-state-icon" aria-hidden="true"><component :is="empty.icon" :size="20" /></span>
        <div>
          <h3>{{ empty.title }}</h3>
          <p>{{ empty.message }}</p>
        </div>
        <button v-if="searching" type="button" class="button button-quiet" @click="clearSearch">清空搜索</button>
        <RouterLink v-else-if="filters.segment !== 'ALL'" class="button button-quiet" :to="segmentTo('ALL')">查看全部客户</RouterLink>
      </div>

      <template v-else>
        <Transition name="cx-swap" mode="out-in">
          <ul :key="listKey" class="cx-list plain-list" :class="{ 'is-stale': refreshing, 'is-animated': animateRows }" aria-label="机构客户">
            <li v-for="(item, index) in items" :key="item.id" class="cx-row" data-page-enter="row" :style="{ '--i': Math.min(index, 8) }"
              :data-attention="item.pendingOrders > 0 ? 'warn' : item.inCareOrders > 0 ? 'care' : undefined">
              <span class="cx-avatar" :data-hue="avatarHue(item.id)" aria-hidden="true">{{ initialOf(item.nickname) }}</span>
              <div class="cx-identity">
                <RouterLink class="cx-name" :to="profileTo(item)">
                  <strong>{{ displayName(item) }}</strong>
                  <span class="cx-phone">{{ item.phone }}</span>
                </RouterLink>
                <ul v-if="item.pets?.length" class="cx-pets plain-list" aria-label="寄养过的宠物">
                  <li v-for="pet in item.pets.slice(0, 3)" :key="pet"><PawPrint :size="12" aria-hidden="true" />{{ pet }}</li>
                  <li v-if="item.pets.length > 3" class="cx-pets-more">+{{ item.pets.length - 3 }}</li>
                </ul>
              </div>
              <dl class="cx-metrics">
                <div><dt>累计预约</dt><dd><b>{{ item.orders }}</b> 笔</dd></div>
                <div><dt>已完成消费</dt><dd><MoneyAmount :value="item.completedAmount ?? null" /></dd></div>
                <div><dt>最近预约</dt><dd><time :datetime="item.lastOrderAt" :title="absoluteTime(item.lastOrderAt, zone)">{{ relativeDay(item.lastOrderAt, zone) }}</time></dd></div>
              </dl>
              <div class="cx-flags">
                <span v-for="flag in customerFlags(item)" :key="flag.key" class="cx-flag" :data-tone="flag.tone">{{ flag.label }}</span>
              </div>
              <span class="cx-go" aria-hidden="true"><ArrowRight :size="17" /></span>
            </li>
          </ul>
        </Transition>
        <PageLinks v-if="list.data.value" :result="list.data.value" :to-page="toPage" />
      </template>
    </section>
  </div>
</template>
