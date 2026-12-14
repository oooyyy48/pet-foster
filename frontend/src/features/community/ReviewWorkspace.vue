<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { CheckCircle2, ChevronDown, Inbox, RefreshCw, Search, X } from 'lucide-vue-next'
import { useRead } from '@/shared/composables/request'
import { pageNumber } from '@/shared/lib/fields'
import ReadState from '@/shared/ui/ReadState.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import ReviewInsights from './ReviewInsights.vue'
import { adminReviews, institutionReviews, reviewSummary } from './api'
import { reviewStatuses } from './review-status'
import ReviewEntry from './ReviewEntry.vue'
import ReviewActionDialog from './ReviewActionDialog.vue'
import './review-workspace.css'

const props = defineProps({ admin: Boolean })
const route = useRoute()
const router = useRouter()
const pageKey = props.admin ? 'page' : 'reviewPage'
const pendingLabel = props.admin ? '待处理举报' : '待回复'
const tabs = props.admin ? [['', '全部评价'], ['true', pendingLabel]] : [['', '全部评价'], ['false', pendingLabel], ['true', '已回复']]
const tabKey = props.admin ? 'reported' : 'replied'
const tab = computed(() => tabs.find(([key]) => key === route.query[tabKey])?.[0] || '')
const filter = computed(() => {
  const { status, keyword, stars } = route.query
  const page = pageNumber(route.query[pageKey])
  return props.admin ? {
    page, status: Object.hasOwn(reviewStatuses, status) ? status : undefined,
    reported: tab.value === 'true' || undefined,
    keyword: typeof keyword === 'string' ? keyword.trim() || undefined : undefined,
  } : {
    page, replied: tab.value ? tab.value === 'true' : undefined,
    stars: /^[1-5]$/.test(stars) ? Number(stars) : undefined,
  }
})
const keyword = ref(filter.value.keyword || '')
const filtered = computed(() => Boolean(tab.value || filter.value.keyword || filter.value.stars || filter.value.status))
const { data: summary, reload: reloadSummary, error: summaryError } = useRead(() => props.admin, reviewSummary, { keepDataOnReload: true })
const { data, pending, error, reload } = useRead(filter, props.admin ? adminReviews : institutionReviews,
  { keepDataOnChange: true, keepDataOnReload: true })
const dialog = ref(null)
const notice = ref('')
const counts = computed(() => {
  if (!summary.value) return []
  const { total, pending } = summary.value
  return [total, pending, total - pending]
})
const toPage = page => ({ query: { ...route.query, [pageKey]: page }, hash: '#review-feed' })

function change(patch) {
  router.push({ query: { ...route.query, ...patch, [pageKey]: undefined } })
}
function reset(value = '') {
  keyword.value = ''
  change({ [tabKey]: value || undefined, status: undefined, stars: undefined, keyword: undefined })
}
function refresh() {
  reloadSummary()
  reload()
}
function completed(message) {
  notice.value = message
  refresh()
}
watch(filter, () => {
  notice.value = ''
  keyword.value = filter.value.keyword || ''
  dialog.value?.close()
})
watch(data, result => {
  if (result && !result.items.length && result.page > 1) {
    router.replace(toPage(Math.max(1, Math.ceil(result.total / result.pageSize))))
  }
})
</script>

<template>
  <section class="rv-workspace" aria-labelledby="review-heading">
    <header class="rv-title" data-page-enter="shell">
      <h1 id="review-heading" tabindex="-1">{{ admin ? '评价治理' : '评价管理' }}</h1>
      <button class="rv-refresh" aria-label="刷新评价" type="button" :disabled="pending" @click="refresh">
        <RefreshCw :size="15" aria-hidden="true" />刷新
      </button>
    </header>
    <ReviewInsights data-page-enter="shell" :summary="summary" :admin="admin" :failed="Boolean(summaryError)" />
    <section id="review-feed" aria-label="评价列表" class="rv-feed">
      <div class="rv-tools" :class="{ 'has-search': admin }" data-page-enter="shell">
        <div class="rv-tabs" role="group" aria-label="评价分类">
          <button v-for="([key, label], index) in tabs" :key="key" type="button" :aria-pressed="tab === key"
            :aria-description="counts.length ? `${counts[index]} 条` : undefined"
            @click="change({ [tabKey]: key || undefined })">
            {{ label }} <span v-if="counts.length" aria-hidden="true">{{ counts[index] }}</span>
          </button>
        </div>
        <form class="rv-filters" @submit.prevent="change({ keyword: keyword.trim() || undefined })">
          <label class="rv-select">
            <select v-if="admin" aria-label="评价状态" :value="filter.status || ''" @change="change({ status: $event.target.value || undefined })">
              <option value="">全部状态</option>
              <option v-for="(label, value) in reviewStatuses" :key="value" :value="value">{{ label }}</option>
            </select>
            <select v-else aria-label="评价星级" :value="filter.stars || ''" @change="change({ stars: $event.target.value || undefined })">
              <option value="">全部星级</option>
              <option v-for="n in 5" :key="n" :value="6 - n">{{ 6 - n }} 星</option>
            </select>
            <ChevronDown :size="15" aria-hidden="true" />
          </label>
          <div v-if="admin" class="rv-search">
            <input v-model="keyword" type="search" aria-label="关键词" maxlength="80" placeholder="评价内容、昵称或机构名" @search="!keyword && change({ keyword: undefined })" />
            <button type="submit" aria-label="搜索评价"><Search :size="17" /></button>
          </div>
        </form>
      </div>
      <div v-if="filtered && !error && data?.items.length" class="rv-result">
        <span role="status">{{ pending ? '正在筛选…' : `找到 ${data?.total ?? 0} 条评价` }}</span>
        <button type="button" @click="reset()">清除筛选 <X :size="14" aria-hidden="true" /></button>
      </div>
      <Transition name="rv-fade">
        <div v-if="notice" class="rv-success" role="status">
          <CheckCircle2 :size="18" aria-hidden="true" />{{ notice }}
          <button type="button" aria-label="关闭提示" @click="notice = ''"><X :size="16" /></button>
        </div>
      </Transition>
      <ReadState page-entrance :pending="pending && !data" :error="error" @retry="refresh">
        <TransitionGroup v-if="data?.items.length" tag="ul" name="rv-row" class="rv-list" :aria-busy="pending" :inert="pending">
          <ReviewEntry v-for="item in data.items" :key="item.id" :item="item" :admin="admin"
            data-page-enter="row" @act="dialog.open(item, $event)" />
        </TransitionGroup>
        <div v-else class="rv-empty" role="status">
          <Inbox :size="34" :stroke-width="1.5" aria-hidden="true" />
          <strong>{{ filtered ? '没有匹配的评价' : '暂无寄养评价' }}</strong>
          <p v-if="tab === tabs[1][0] && !filter.status && !filter.keyword && !filter.stars">
            {{ admin ? '当前没有需要处理的举报。' : '目前所有评价都已回复。' }}
          </p>
          <button v-if="filtered" type="button" class="button button-quiet" @click="reset()">查看全部评价</button>
        </div>
        <PageLinks v-if="data" :result="data" :to-page="toPage" />
      </ReadState>
    </section>
    <ReviewActionDialog ref="dialog" @completed="completed" />
  </section>
</template>
