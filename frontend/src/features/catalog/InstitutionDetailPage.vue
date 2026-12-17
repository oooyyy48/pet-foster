<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { dateRangeError, speciesName } from '@/shared/lib/fields'
import { cents } from '@/shared/lib/money'
import { useRead } from '@/shared/composables/request'
import ReadState from '@/shared/ui/ReadState.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { ArrowLeft, ArrowRight, CalendarDays, MapPin, MessageSquareText, PawPrint, Search, Star } from 'lucide-vue-next'
import WeeklyHours from '@/features/institution/WeeklyHours.vue'
import SectionLinks from '@/features/institution/SectionLinks.vue'
import EnvironmentGallery from './EnvironmentGallery.vue'
import ServiceMediaGallery from './ServiceMediaGallery.vue'
import AvailabilityPanel from './AvailabilityPanel.vue'
import FavoriteToggle from '@/features/community/FavoriteToggle.vue'
import ReviewList from '@/features/community/ReviewList.vue'
import { institutionDetail } from './api'

import { useMessages } from '@/features/messages/message.store'
import { useSessionStore } from '@/features/auth/session.store'
import { loginTarget } from '@/app/router/access'

const messages = useMessages()
const session = useSessionStore()
const route = useRoute()
const router = useRouter()
const id = computed(() => route.params.id)
const draft = reactive({ checkIn: '', checkOut: '' })
const feedback = ref('')
const dates = computed(() => Object.fromEntries(['checkIn', 'checkOut'].map((key) => [key, typeof route.query[key] === 'string' ? route.query[key] : ''])))
watch(dates, (value) => Object.assign(draft, value), { immediate: true })
const { data, pending, error, reload } = useRead(id, institutionDetail)

const keyword = ref('')
const sections = [['stay-services', '寄养服务', PawPrint], ['institution-reviews', '寄养评价', MessageSquareText]]
const services = computed(() => data.value?.services || [])
const visibleServices = computed(() => {
  const text = keyword.value.trim().toLowerCase()
  return services.value.filter(item => [item.name, speciesName(item.petSpecies)].join(' ').toLowerCase().includes(text))
})
const cheapest = computed(() => services.value.reduce((best, item) =>
  !best || cents(item.nightlyPrice) < cents(best.nightlyPrice) ? item : best, null))
watch(id, () => {
  keyword.value = ''
  feedback.value = ''
})

function search() {
  feedback.value = dateRangeError(draft.checkIn, draft.checkOut)
  if (!feedback.value) router.replace({ query: { ...route.query, checkIn: draft.checkIn || undefined, checkOut: draft.checkOut || undefined } })
}
</script>

<template>
  <section class="shell detail-page">
    <div class="detail-nav">
      <RouterLink :to="{ name: 'institutions', query: dates.checkIn && dates.checkOut ? dates : {} }">
        <ArrowLeft :size="17" aria-hidden="true" />返回机构搜索
      </RouterLink>
      <SectionLinks v-if="data" :items="sections" />
    </div>
    <div v-if="pending" class="detail-skeleton" role="status" aria-label="正在加载机构详情">
      <div class="page-heading" aria-hidden="true">
        <span class="detail-placeholder detail-title"></span>
        <span class="detail-placeholder detail-action"></span>
      </div>
      <span class="detail-placeholder detail-meta"></span>
      <div class="overview" aria-hidden="true">
        <span class="detail-placeholder"></span>
        <span class="detail-placeholder"></span>
      </div>
    </div>
    <ReadState v-else :error="error" @retry="reload">
      <Transition name="detail-reveal" appear>
        <div v-if="data" class="detail-content">
          <header class="identity">
            <div>
              <h1>{{ data.name }}</h1>
              <p class="address"><MapPin :size="17" aria-hidden="true" />{{ data.address }}</p>
            </div>
            <div v-if="!session.account || session.account.role === 'CUSTOMER'" class="contact-actions">
              <button class="button button-primary" type="button"
                @click="session.account ? messages.show({ institutionId: data.id }) : router.push(loginTarget(route.fullPath))">
                <MessageSquareText :size="16" />联系机构
              </button>
              <FavoriteToggle :key="data.id" :id="data.id" />
            </div>
          </header>
          <div class="overview">
            <EnvironmentGallery :key="data.id" :images="data.environmentImages" :name="data.name" />
            <div class="panel">
              <WeeklyHours :hours="data.openingHours" :time-zone="data.timeZone" />
            </div>
          </div>
          <div class="summary">
            <div class="facts">
              <span><Star :size="17" aria-hidden="true" /><b>{{ data.ratingCount ? data.ratingAvg + ' 分' : '暂无评分' }}</b> · {{ data.ratingCount || 0 }} 条评价</span>
              <span><PawPrint :size="17" aria-hidden="true" /><b>{{ services.length }}</b> 项服务</span>
              <span v-if="cheapest"><b><MoneyAmount :value="cheapest.nightlyPrice" /></b> / 晚起</span>
            </div>
            <p v-if="data.description" class="preserve-lines">{{ data.description }}</p>
          </div>

          <section id="stay-services" class="panel" tabindex="-1">
            <header class="service-heading">
              <h2>寄养服务</h2>
              <label v-if="services.length" class="service-search">
                <Search :size="17" aria-hidden="true" />
                <input v-model="keyword" type="search" placeholder="搜索服务名称或宠物类型" aria-label="搜索寄养服务" />
              </label>
            </header>
            <StatusBlock v-if="!services.length" title="暂无公开寄养服务" />
            <template v-else>
              <form class="stay-dates" @submit.prevent="search" @input="feedback = ''">
                <label class="form-field">入住日期<input v-model="draft.checkIn" type="date" /></label>
                <label class="form-field">离店日期<input v-model="draft.checkOut" type="date" /></label>
                <button class="button button-primary" type="submit"><CalendarDays :size="17" aria-hidden="true" />查看可用量</button>
                <p v-if="feedback" class="field-error" role="alert">{{ feedback }}</p>
              </form>
              <div v-if="!visibleServices.length" class="no-match" role="status">
                没有匹配的寄养服务
                <button class="button button-quiet" type="button" @click="keyword = ''">清除搜索</button>
              </div>
              <ul v-else class="services plain-list">
                <li v-for="item in visibleServices" :key="item.id">
                  <div class="service-main">
                    <div class="service-title"><h3>{{ item.name }}</h3><span>{{ speciesName(item.petSpecies) }}</span></div>
                    <p v-if="item.description" class="preserve-lines">{{ item.description }}</p>
                    <ServiceMediaGallery :environment-images="item.environmentImages" :food-images="item.foodImages" :name="item.name" />
                  </div>
                  <div class="service-action">
                    <span><MoneyAmount :value="item.nightlyPrice" /> / 晚</span>
                    <RouterLink class="button button-quiet" :to="{ name: 'customer-booking', params: { serviceId: item.id }, query: dates.checkIn && dates.checkOut ? dates : {} }">
                      预约准备<ArrowRight :size="16" aria-hidden="true" />
                    </RouterLink>
                  </div>
                  <AvailabilityPanel v-if="dates.checkIn && dates.checkOut" :id="item.id" :dates="dates" detailed />
                </li>
              </ul>
            </template>
          </section>
          <ReviewList :key="data.id" :institution-id="data.id" />
        </div>
      </Transition>
    </ReadState>
  </section>
</template>

<style scoped src="@/features/catalog/institution-detail.css"></style>
<style scoped>
.detail-skeleton { min-block-size: max(20rem, calc(100svh - 12rem)); }
.detail-skeleton .overview span { height: 24rem; border-radius: 20px; }
.detail-placeholder {
  display: block;
  block-size: .95rem;
  border-radius: 6px;
  background: linear-gradient(105deg, var(--tint) 36%, var(--surface) 50%, var(--tint) 64%) 100% 0 / 250% 100%;
  animation: detail-skeleton-sweep 1.45s ease-in-out .14s 3;
}
.detail-title { inline-size: min(16rem, 48%); block-size: 2.5rem; }
.contact-actions { display: grid; grid-template-columns: minmax(0, 1fr) 9.5rem; width: min(18.75rem, 100%); align-items: start; gap: .65rem; }
.contact-actions > :last-child { grid-column: 2; }
.contact-actions > .button { gap: .45rem; }
@media (max-width: 410px) {
  .contact-actions { gap: .45rem; }
  .contact-actions > .button { padding-inline: .5rem; font-size: .875rem; }
}
@media (max-width: 360px) { .contact-actions > .button svg { display: none; } }
.detail-action { inline-size: min(18.75rem, 100%); block-size: 44px; }
.detail-meta { inline-size: min(14rem, 68%); }
.detail-reveal-enter-active { transition: opacity .24s ease-out, transform .28s cubic-bezier(.22, 1, .36, 1); }
.detail-reveal-enter-from { opacity: 0; transform: translateY(.35rem); }

@keyframes detail-skeleton-sweep { to { background-position: 0 0; } }
@media (prefers-reduced-motion: reduce) {
  .detail-placeholder { animation: none; }
  .detail-reveal-enter-active { transition: none; }
}
</style>
