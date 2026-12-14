<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { CalendarDays, Cat, CheckCircle2, ChevronRight, ClipboardList, Dog, PawPrint, PencilLine, Star, X } from 'lucide-vue-next'
import { useRead } from '@/shared/composables/request'
import { pageNumber } from '@/shared/lib/fields'
import PageLinks from '@/shared/ui/PageLinks.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import cat from '@/shared/assets/intro-cat.png'
import dog from '@/shared/assets/intro-dog.png'
import { customerReviews } from './api'
import CustomerFeedback from './CustomerFeedback.vue'
import ReviewComposer from './ReviewComposer.vue'

const route = useRoute()
const router = useRouter()
const tabs = [
  { key: 'all', label: '全部', empty: '还没有已完成的寄养订单' },
  { key: 'pending', label: '待评价', empty: '目前没有待评价的订单' },
  { key: 'reviewed', label: '已评价', empty: '还没有发布过评价' },
  { key: 'replied', label: '有回复', empty: '暂时没有机构回复' },
]
const tab = computed(() => tabs.find(item => item.key === route.query.filter) || tabs[0])
const params = computed(() => ({ filter: tab.value.key.toUpperCase(), page: pageNumber(route.query.page) }))
const { data, pending, error, reload } = useRead(params, customerReviews, { keepDataOnChange: true, keepDataOnReload: true })
const dialog = ref(null)
const composer = ref(null)
const selected = ref(null)
const notice = ref('')

function destination(key, page = 1) {
  return { name: 'customer-reviews', query: { filter: key === 'all' ? undefined : key, page: page > 1 ? page : undefined } }
}

watch(data, result => {
  if (result && !result.items.length && result.page > 1) {
    router.replace(destination(tab.value.key, Math.max(1, Math.ceil(result.total / result.pageSize))))
  }
})
watch(tab, () => { notice.value = '' })

async function openEditor(stay) {
  notice.value = ''
  selected.value = stay
  await nextTick()
  dialog.value.showModal()
}

function finish(review) {
  dialog.value.close()
  if (review) notice.value = '对「' + selected.value.institutionName + '」的评价已发布。'
  reload()
}

function stayDates(stay) {
  const start = stay.checkInDate
  const end = stay.checkOutDate
  return start.replaceAll('-', '.') + ' – ' + (end.slice(0, 4) === start.slice(0, 4) ? end.slice(5) : end).replaceAll('-', '.')
}
</script>

<template>
  <div class="my-reviews">
    <header class="reviews-heading" data-page-enter="shell">
      <div>
        <h1>寄养评价</h1>
        <p v-if="data?.counts.pending">还有 <b>{{ data.counts.pending }}</b> 次寄养待评价，分享一下照护体验吧。</p>
        <p v-else>记录每次寄养体验，查看机构的回复。</p>
      </div>
      <div class="companions" aria-hidden="true">
        <img :src="dog" alt="" /><img :src="cat" alt="" />
        <Star v-for="n in 3" :key="n" :size="n === 2 ? 25 : 17" />
      </div>
    </header>
    <nav aria-label="评价分组" class="review-tabs" data-page-enter="shell">
      <RouterLink v-for="item in tabs" :key="item.key" :to="destination(item.key)"
        :aria-current="tab.key === item.key ? 'page' : undefined">
        {{ item.label }}<span v-if="data">{{ data.counts[item.key] }}</span>
      </RouterLink>
    </nav>
    <p v-if="notice" class="publish-notice" role="status"><CheckCircle2 :size="18" aria-hidden="true" />{{ notice }}</p>
    <ReadState :pending="pending" :error="error" page-entrance @retry="reload">
      <div v-if="!data?.items.length" class="empty-reviews">
        <Star :size="32" aria-hidden="true" />
        <h2>{{ tab.empty }}</h2>
        <template v-if="!data?.counts.all">
          <p>宠物离店、订单完成后，就可以在这里评价寄养体验。</p>
          <RouterLink class="button button-quiet" :to="{ name: 'customer-orders' }">我的预约</RouterLink>
        </template>
        <RouterLink v-else class="button button-quiet" :to="destination('all')">查看全部记录</RouterLink>
      </div>
      <div v-else class="stays">
        <article v-for="stay in data.items" :key="stay.orderId" class="stay" data-page-enter="row">
          <div class="stay-head">
            <div class="pet-symbol" :class="{ puppy: stay.species === 'DOG' }" aria-hidden="true">
              <component :is="stay.species === 'CAT' ? Cat : stay.species === 'DOG' ? Dog : PawPrint" :size="30" :stroke-width="1.6" />
            </div>
            <div class="stay-summary">
              <div class="stay-title">
                <h2>{{ stay.institutionName }}</h2>
                <span v-if="!stay.review" class="awaiting">待评价</span>
              </div>
              <div class="stay-info">
                <span>{{ stay.petName }} · {{ stay.serviceName }}</span>
                <span><CalendarDays :size="15" aria-hidden="true" />{{ stayDates(stay) }} · {{ stay.nights }} 晚</span>
              </div>
            </div>
            <div class="stay-actions">
              <RouterLink class="order-link" :to="{ name: 'customer-order', params: { id: stay.orderId } }">
                <ClipboardList :size="17" aria-hidden="true" /><span>查看关联订单 #{{ stay.orderId }}</span><ChevronRight :size="16" aria-hidden="true" />
              </RouterLink>
              <button v-if="!stay.review" type="button" class="button button-primary" @click="openEditor(stay)">
                <PencilLine :size="17" aria-hidden="true" />写评价
              </button>
            </div>
          </div>
          <CustomerFeedback v-if="stay.review" class="stay-feedback" :review="stay.review" />
        </article>
      </div>
      <PageLinks v-if="data" :result="data" :to-page="page => destination(tab.key, page)" />
    </ReadState>
    <dialog ref="dialog" aria-labelledby="compose-title" @cancel="composer?.pending && $event.preventDefault()" @close="selected = null">
      <template v-if="selected">
        <header>
          <h2 id="compose-title">写寄养评价</h2>
          <button type="button" class="close-editor" :disabled="composer?.pending" aria-label="关闭" @click="dialog.close()"><X :size="21" /></button>
        </header>
        <div class="editor-context">
          <strong>{{ selected.institutionName }}</strong>
          <p>{{ selected.petName }} · {{ selected.serviceName }} · {{ stayDates(selected) }}</p>
        </div>
        <ReviewComposer ref="composer" :order-id="selected.orderId" @published="finish" @refresh="finish()" />
      </template>
    </dialog>
  </div>
</template>

<style scoped src="./customer-reviews.css"></style>
