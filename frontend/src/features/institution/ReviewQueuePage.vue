<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ArrowRight, BadgeCheck, Building2, CircleAlert, Clock, FileText, MapPin, Phone,
  RefreshCw, Search, ShieldAlert, Sparkles, User, X,
} from 'lucide-vue-next'
import { useRead } from '@/shared/composables/request'
import { pageNumber, formatTime } from '@/shared/lib/fields'
import PageLinks from '@/shared/ui/PageLinks.vue'
import { reviewQueue } from './api'
import { reviewLabels, reviewTypeLabel } from './fields'

const route = useRoute()
const router = useRouter()

const statusMeta = [
  { value: 'PENDING', label: reviewLabels.PENDING, icon: Clock, emptyTitle: '当前没有待审核申请', emptyDesc: '所有机构入驻和改址申请都已处理完毕，可稍后刷新查看。' },
  { value: 'APPROVED', label: reviewLabels.APPROVED, icon: BadgeCheck, emptyTitle: '暂无审核通过记录', emptyDesc: '通过后的入驻及改址申请会归档在这里。' },
  { value: 'REJECTED', label: reviewLabels.REJECTED, icon: CircleAlert, emptyTitle: '暂无审核驳回记录', emptyDesc: '被驳回的申请及审核说明会记录在这里。' },
]

const typeFilters = [
  { value: 'ALL', label: '全部类型' },
  { value: 'ONBOARDING', label: '入驻' },
  { value: 'LOCATION_CHANGE', label: '改址' },
]

const filter = computed(() => ({
  status: Object.hasOwn(reviewLabels, route.query.status) ? route.query.status : 'PENDING',
  page: pageNumber(route.query.page),
}))

const { data, error, pending, reload } = useRead(filter, reviewQueue)

const typeFilter = ref('ALL')
const keyword = ref('')

watch(() => filter.value.status, () => {
  typeFilter.value = 'ALL'
  keyword.value = ''
})

const currentStatusMeta = computed(() => statusMeta.find((item) => item.value === filter.value.status) || statusMeta[0])
const allItems = computed(() => data.value?.items || [])

const filteredItems = computed(() => {
  const q = keyword.value.trim().toLowerCase()
  return allItems.value.filter((item) => {
    if (typeFilter.value !== 'ALL' && item.reviewType !== typeFilter.value) return false
    if (!q) return true
    const snap = item.profileSnapshot || {}
    return [snap.name, snap.address, snap.contactName, snap.contactPhone, item.reviewNote]
      .filter(Boolean)
      .some((text) => String(text).toLowerCase().includes(q))
  })
})

const hasLocalFilter = computed(() => typeFilter.value !== 'ALL' || Boolean(keyword.value.trim()))

function switchStatus(status) {
  if (status === filter.value.status) return
  router.push({ query: { status } })
}

function resetLocalFilter() {
  typeFilter.value = 'ALL'
  keyword.value = ''
}

const toPage = (page) => ({ name: 'admin-institution-reviews', query: { status: filter.value.status, page } })
</script>

<template>
  <header class="page-heading queue-heading" data-page-enter="shell">
    <div>
      <h1>机构审核</h1>
      <p>核验机构入驻资料、资质文件与坐标位置，或复核已批准机构的改址申请。</p>
    </div>
    <div class="queue-head-actions">
      <span v-if="data && !pending" class="queue-total-chip">
        当前列表共 <strong>{{ data.total }}</strong> 条
      </span>
      <button type="button" class="button button-quiet queue-refresh" :disabled="pending" @click="reload">
        <RefreshCw :size="15" :class="{ 'is-spinning': pending }" aria-hidden="true" />
        <span>{{ pending ? '刷新中…' : '刷新列表' }}</span>
      </button>
    </div>
  </header>

  <section class="queue-toolbar" data-page-enter="shell" aria-label="审核队列筛选">
    <div class="status-tabs" role="group" aria-label="审核状态">
      <button v-for="tab in statusMeta" :key="tab.value" type="button" class="status-tab"
        :class="{ 'is-active': filter.status === tab.value }" :data-tone="tab.value"
        :aria-pressed="filter.status === tab.value" @click="switchStatus(tab.value)">
        <component :is="tab.icon" :size="15" aria-hidden="true" />
        <span>{{ tab.label }}</span>
      </button>
    </div>

    <div class="queue-subfilters">
      <div class="type-pills" role="group" aria-label="申请类型">
        <button v-for="option in typeFilters" :key="option.value" type="button" class="type-pill"
          :class="{ 'is-active': typeFilter === option.value }"
          :aria-pressed="typeFilter === option.value" @click="typeFilter = option.value">
          {{ option.label }}
        </button>
      </div>

      <label class="queue-search">
        <Search :size="15" class="search-icon" aria-hidden="true" />
        <input v-model="keyword" type="search" maxlength="60" placeholder="按机构名、地址或联系人筛选本页…" aria-label="筛选本页审核记录" />
        <button v-if="keyword" type="button" class="search-clear" aria-label="清空筛选词" @click="keyword = ''">
          <X :size="14" aria-hidden="true" />
        </button>
      </label>
    </div>
  </section>

  <span hidden :data-page-enter-state="pending ? 'pending' : error ? 'settled' : 'ready'" />

  <section v-if="pending" class="queue-skeletons" role="status" aria-busy="true" aria-label="正在读取审核队列">
    <p class="visually-hidden">正在读取…</p>
    <div v-for="n in 3" :key="n" class="skeleton-card" aria-hidden="true">
      <div class="skeleton-row">
        <span class="skeleton-pill"></span>
        <span class="skeleton-pill short"></span>
      </div>
      <div class="skeleton-title"></div>
      <div class="skeleton-meta"></div>
    </div>
  </section>

  <section v-else-if="error" class="queue-state-card" data-tone="error" role="alert">
    <span class="state-icon" aria-hidden="true"><ShieldAlert :size="22" /></span>
    <div class="state-copy">
      <h2>{{ error.status === 403 ? '没有访问权限' : '审核列表读取失败' }}</h2>
      <p>{{ error.message }}</p>
      <p v-if="error.requestId" class="state-ref">请求编号 {{ error.requestId }}</p>
    </div>
    <button type="button" class="button button-quiet" @click="reload">重新加载</button>
  </section>

  <section v-else-if="!allItems.length" class="queue-state-card" data-tone="empty" role="status">
    <span class="state-icon" aria-hidden="true"><Sparkles :size="22" /></span>
    <div class="state-copy">
      <h2>{{ currentStatusMeta.emptyTitle }}</h2>
      <p>{{ currentStatusMeta.emptyDesc }}</p>
    </div>
    <button type="button" class="button button-quiet" @click="reload">刷新列表</button>
  </section>

  <section v-else-if="!filteredItems.length" class="queue-state-card" data-tone="empty" role="status">
    <span class="state-icon" aria-hidden="true"><Search :size="22" /></span>
    <div class="state-copy">
      <h2>本页没有符合筛选条件的记录</h2>
      <p>当前筛选条件未命中本页 {{ allItems.length }} 条记录，可重置条件或切换分页查看。</p>
    </div>
    <button type="button" class="button button-quiet" @click="resetLocalFilter">重置筛选条件</button>
  </section>

  <template v-else>
    <p v-if="hasLocalFilter" class="filter-summary" role="status">
      已筛选显示本页 {{ filteredItems.length }} / {{ allItems.length }} 条记录
      <button type="button" class="inline-reset" @click="resetLocalFilter">重置</button>
    </p>

    <TransitionGroup name="queue-card" tag="ul" class="queue-list plain-list">
      <li v-for="item in filteredItems" :key="item.id" class="queue-card" :data-status="item.status" data-page-enter="row">
        <div class="queue-card-main">
          <div class="queue-card-badges">
            <span class="status-badge" :data-status="item.status">{{ reviewLabels[item.status] }}</span>
            <span class="type-badge" :data-type="item.reviewType">
              <MapPin v-if="item.reviewType === 'LOCATION_CHANGE'" :size="12" aria-hidden="true" />
              <Building2 v-else :size="12" aria-hidden="true" />
              {{ reviewTypeLabel(item.reviewType) }}申请
            </span>
            <time class="queue-time" :datetime="item.submittedAt">
              送审于 {{ formatTime(item.submittedAt, item.profileSnapshot?.timeZone) }}
            </time>
          </div>

          <h2 class="queue-card-title">
            <RouterLink class="queue-title-link" :to="{ name: 'admin-institution-review', params: { id: item.id }, query: route.query }">
              {{ item.profileSnapshot?.name }} · 第 {{ item.submissionNo }} 次送审
            </RouterLink>
          </h2>

          <ul class="queue-meta-list plain-list">
            <li v-if="item.profileSnapshot?.address">
              <MapPin :size="14" aria-hidden="true" />
              <span>{{ item.profileSnapshot.address }}</span>
            </li>
            <li v-if="item.profileSnapshot?.contactName">
              <User :size="14" aria-hidden="true" />
              <span>{{ item.profileSnapshot.contactName }}</span>
            </li>
            <li v-if="item.profileSnapshot?.contactPhone">
              <Phone :size="14" aria-hidden="true" />
              <span class="tabular">{{ item.profileSnapshot.contactPhone }}</span>
            </li>
            <li v-if="item.reviewType !== 'LOCATION_CHANGE'">
              <FileText :size="14" aria-hidden="true" />
              <span>{{ item.documents?.length || 0 }} 份资质材料</span>
            </li>
          </ul>

          <p v-if="item.status !== 'PENDING' && item.reviewNote" class="queue-note-preview">
            <strong>审核意见：</strong>{{ item.reviewNote }}
          </p>
        </div>

        <div class="queue-card-cta" aria-hidden="true">
          <span class="cta-pill" :class="{ 'is-primary': item.status === 'PENDING' }">
            <span>{{ item.status === 'PENDING' ? '立即审核' : '查看详情' }}</span>
            <ArrowRight :size="15" />
          </span>
        </div>
      </li>
    </TransitionGroup>

    <PageLinks v-if="data" :result="data" :to-page="toPage" />
  </template>
</template>

<style scoped>
.visually-hidden {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
  white-space: nowrap;
}

.queue-heading {
  align-items: center;
  max-width: 72rem;
}
.queue-heading > div > p {
  max-width: 40rem;
  font-size: .94rem;
}
.queue-head-actions {
  display: flex;
  align-items: center;
  gap: .65rem;
  flex-wrap: wrap;
}
.queue-total-chip {
  padding: .35rem .75rem;
  border-radius: 999px;
  background: var(--tint);
  color: var(--muted);
  font-size: .86rem;
}
.queue-total-chip strong {
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}
.queue-refresh {
  gap: .4rem;
  min-height: 40px;
}
.is-spinning { animation: queue-spin .9s linear infinite; }

/* —— 筛选工具栏 —— */
.queue-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: .85rem 1.25rem;
  max-width: 72rem;
  margin-top: 1.35rem;
  padding: .85rem 1rem;
  border-radius: 16px;
  background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .82);
}

.status-tabs {
  display: inline-flex;
  flex-wrap: wrap;
  gap: .3rem;
  padding: .25rem;
  border-radius: 12px;
  background: var(--paper);
  border: 1px solid rgb(217 207 193 / .75);
}
.status-tab {
  display: inline-flex;
  align-items: center;
  gap: .4rem;
  min-height: 36px;
  padding: .35rem .85rem;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--muted);
  font: inherit;
  font-size: .9rem;
  font-weight: 600;
  cursor: pointer;
  transition: background-color .18s ease, color .18s ease, box-shadow .18s ease;
}
.status-tab:hover:not(.is-active) {
  color: var(--ink);
  background: rgb(245 237 225 / .7);
}
.status-tab.is-active {
  background: var(--accent);
  color: #fff;
  box-shadow: 0 3px 10px -4px rgb(56 81 57 / .55);
}
.status-tab.is-active[data-tone="PENDING"] {
  background: #8a5a14;
  box-shadow: 0 3px 10px -4px rgb(138 90 20 / .5);
}
.status-tab.is-active[data-tone="REJECTED"] {
  background: var(--error);
  box-shadow: 0 3px 10px -4px rgb(145 47 38 / .5);
}

.queue-subfilters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: .65rem;
  flex: 1 1 20rem;
  justify-content: flex-end;
}
.type-pills {
  display: inline-flex;
  gap: .3rem;
}
.type-pill {
  min-height: 34px;
  padding: .25rem .7rem;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: transparent;
  color: var(--muted);
  font: inherit;
  font-size: .84rem;
  font-weight: 600;
  cursor: pointer;
  transition: border-color .15s ease, background-color .15s ease, color .15s ease;
}
.type-pill:hover:not(.is-active) {
  border-color: var(--accent);
  color: var(--ink);
}
.type-pill.is-active {
  background: var(--accent-soft);
  border-color: rgb(56 81 57 / .45);
  color: var(--accent);
}

.queue-search {
  position: relative;
  display: flex;
  align-items: center;
  flex: 1 1 14rem;
  max-width: 19rem;
}
.search-icon {
  position: absolute;
  inset-inline-start: .7rem;
  color: var(--muted);
  pointer-events: none;
}
.queue-search input {
  width: 100%;
  min-height: 38px;
  padding: .35rem 2rem .35rem 2.15rem;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--paper);
  font-size: .88rem;
  color: var(--ink);
  transition: border-color .18s ease, box-shadow .18s ease, background-color .18s ease;
}
.queue-search input:focus {
  outline: none;
  background: var(--surface);
  border-color: var(--accent);
  box-shadow: 0 0 0 3px rgb(56 81 57 / .12);
}
.search-clear {
  position: absolute;
  inset-inline-end: .35rem;
  display: grid;
  place-items: center;
  width: 26px;
  height: 26px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
}
.search-clear:hover {
  background: var(--tint);
  color: var(--ink);
}

.filter-summary {
  display: flex;
  align-items: center;
  gap: .6rem;
  max-width: 72rem;
  margin-top: .85rem;
  font-size: .88rem;
  color: var(--muted);
}
.inline-reset {
  padding: .15rem .5rem;
  border: 1px solid var(--line);
  border-radius: 6px;
  background: var(--surface);
  color: var(--accent);
  font: inherit;
  font-size: .82rem;
  font-weight: 650;
  cursor: pointer;
}
.inline-reset:hover {
  background: var(--accent-soft);
}

/* —— 加载骨架 / 空状态 / 错误状态 —— */
.queue-skeletons {
  display: grid;
  gap: .85rem;
  max-width: 72rem;
  margin-top: 1.15rem;
}
.skeleton-card {
  display: grid;
  gap: .75rem;
  padding: 1.15rem 1.25rem;
  border-radius: 16px;
  background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .65);
}
.skeleton-row { display: flex; gap: .5rem; }
.skeleton-pill, .skeleton-title, .skeleton-meta {
  border-radius: 8px;
  background: linear-gradient(90deg, var(--tint) 25%, #efe5d6 50%, var(--tint) 75%);
  background-size: 200% 100%;
  animation: skeleton-shimmer 1.4s ease-in-out infinite;
}
.skeleton-pill { width: 4.5rem; height: 1.35rem; border-radius: 999px; }
.skeleton-pill.short { width: 3.5rem; }
.skeleton-title { width: min(22rem, 70%); height: 1.35rem; }
.skeleton-meta { width: min(32rem, 90%); height: 1rem; }

.queue-state-card {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: .9rem 1.1rem;
  max-width: 72rem;
  margin-top: 1.15rem;
  padding: 1.35rem 1.4rem;
  border-radius: 16px;
  background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .82);
}
.queue-state-card[data-tone="error"] {
  background: var(--error-soft);
  box-shadow: inset 0 0 0 1px rgb(145 47 38 / .28);
}
.state-icon {
  display: grid;
  place-items: center;
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: var(--tint);
  color: var(--accent);
}
[data-tone="error"] .state-icon {
  background: rgb(255 253 248 / .85);
  color: var(--error);
}
.state-copy h2 { font-size: 1.05rem; margin: 0; }
.state-copy p { margin-top: .2rem; font-size: .9rem; }
.state-ref { font-size: .8rem; font-variant-numeric: tabular-nums; }

/* —— 审核列表卡片 —— */
.queue-list {
  position: relative;
  display: grid;
  gap: .85rem;
  max-width: 72rem;
  margin-top: 1.05rem;
}
.queue-card {
  position: relative;
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: center;
  gap: .9rem 1.25rem;
  padding: 1.05rem 1.2rem 1.05rem 1.35rem;
  border-radius: 16px;
  background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .82);
  overflow: hidden;
  transition: box-shadow .22s ease, transform .22s cubic-bezier(.22, 1, .36, 1);
}
.queue-card::before {
  content: '';
  position: absolute;
  inset-block: 0;
  inset-inline-start: 0;
  width: 4px;
  background: var(--accent);
}
.queue-card[data-status="PENDING"]::before { background: #b07a1e; }
.queue-card[data-status="REJECTED"]::before { background: var(--error); }

.queue-card:hover {
  transform: translateY(-2px);
  box-shadow: inset 0 0 0 1px rgb(56 81 57 / .45), 0 12px 26px -18px rgb(41 44 35 / .36);
}
.queue-card:focus-within {
  box-shadow: inset 0 0 0 1.5px var(--accent), 0 8px 20px -16px rgb(41 44 35 / .3);
}

.queue-card-main {
  min-width: 0;
  display: grid;
  gap: .45rem;
}
.queue-card-badges {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: .45rem;
}
.status-badge {
  display: inline-flex;
  align-items: center;
  padding: .16rem .55rem;
  border-radius: 999px;
  font-size: .78rem;
  font-weight: 700;
  background: var(--accent-soft);
  color: var(--accent);
}
.status-badge[data-status="PENDING"] {
  background: #fbeed6;
  color: #71420d;
}
.status-badge[data-status="REJECTED"] {
  background: var(--error-soft);
  color: var(--error);
}
.type-badge {
  display: inline-flex;
  align-items: center;
  gap: .28rem;
  padding: .16rem .55rem;
  border-radius: 999px;
  background: var(--tint);
  color: var(--ink);
  font-size: .78rem;
  font-weight: 600;
}
.type-badge[data-type="LOCATION_CHANGE"] {
  background: #eaeef4;
  color: #2c435e;
}
.queue-time {
  margin-inline-start: auto;
  color: var(--muted);
  font-size: .82rem;
  font-variant-numeric: tabular-nums;
}

.queue-card-title {
  margin: 0;
  font-size: 1.08rem;
  line-height: 1.35;
}
.queue-title-link {
  color: var(--ink);
  text-decoration: none;
}
.queue-title-link::after {
  content: '';
  position: absolute;
  inset: 0;
}
.queue-title-link:focus-visible {
  outline: none;
  text-decoration: underline;
  text-decoration-color: var(--accent);
  text-underline-offset: .22em;
}

.queue-meta-list {
  display: flex;
  flex-wrap: wrap;
  gap: .35rem 1rem;
  margin: 0;
  font-size: .88rem;
  color: var(--muted);
}
.queue-meta-list li {
  display: inline-flex;
  align-items: center;
  gap: .32rem;
  min-width: 0;
}
.queue-meta-list svg {
  flex: none;
  color: var(--accent);
  opacity: .85;
}
.tabular { font-variant-numeric: tabular-nums; }

.queue-note-preview {
  margin-top: .1rem;
  padding: .45rem .7rem;
  border-radius: 9px;
  background: var(--paper);
  font-size: .86rem;
  color: var(--ink);
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}
.queue-note-preview strong {
  color: var(--muted);
  font-weight: 650;
}

.queue-card-cta {
  display: flex;
  align-items: center;
}
.cta-pill {
  display: inline-flex;
  align-items: center;
  gap: .35rem;
  padding: .45rem .85rem;
  border-radius: 10px;
  border: 1px solid var(--line);
  background: var(--paper);
  color: var(--ink);
  font-size: .88rem;
  font-weight: 650;
  white-space: nowrap;
  transition: background-color .18s ease, border-color .18s ease, color .18s ease;
}
.cta-pill.is-primary {
  border-color: rgb(56 81 57 / .3);
  background: var(--accent-soft);
  color: var(--accent);
}
.cta-pill svg {
  transition: transform .22s cubic-bezier(.22, 1, .36, 1);
}
.queue-card:hover .cta-pill.is-primary {
  background: var(--accent);
  border-color: var(--accent);
  color: #fff;
}
.queue-card:hover .cta-pill:not(.is-primary) {
  border-color: var(--accent);
  color: var(--accent);
}
.queue-card:hover .cta-pill svg {
  transform: translateX(3px);
}

.queue-card-enter-active {
  transition: opacity .22s ease, transform .26s cubic-bezier(.16, 1, .3, 1);
}
.queue-card-leave-active {
  transition: opacity .15s ease;
}
.queue-card-enter-from,
.queue-card-leave-to {
  opacity: 0;
  transform: translateY(6px);
}
.queue-card-move {
  transition: transform .26s cubic-bezier(.22, 1, .36, 1);
}

@keyframes queue-spin { to { rotate: 360deg; } }
@keyframes skeleton-shimmer {
  0% { background-position: 100% 0; }
  100% { background-position: -100% 0; }
}

@media (max-width: 780px) {
  .queue-subfilters { justify-content: flex-start; }
  .queue-search { max-width: none; }
  .queue-card { grid-template-columns: minmax(0, 1fr); gap: .75rem; }
  .queue-time { margin-inline-start: 0; }
  .queue-card-cta { justify-content: flex-end; }
  .queue-state-card { grid-template-columns: minmax(0, 1fr); }
}
@media (prefers-reduced-motion: reduce) {
  .is-spinning, .skeleton-pill, .skeleton-title, .skeleton-meta { animation: none; }
  .queue-card, .cta-pill svg, .queue-card-enter-active, .queue-card-leave-active, .queue-card-move { transition: none; }
  .queue-card:hover { transform: none; }
}
</style>
