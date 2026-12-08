<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { dateRangeError, speciesName } from '@/shared/lib/fields'
import { useRead } from '@/shared/composables/request'
import ReadState from '@/shared/ui/ReadState.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { days } from '@/features/institution/fields'
import AvailabilityPanel from './AvailabilityPanel.vue'
import FavoriteToggle from '@/features/community/FavoriteToggle.vue'
import ReviewList from '@/features/community/ReviewList.vue'
import { institutionDetail, publicImage } from './api'

const route = useRoute()
const router = useRouter()
const id = computed(() => route.params.id)
const draft = reactive({ checkIn: '', checkOut: '' })
const feedback = ref('')
const dates = computed(() => Object.fromEntries(['checkIn', 'checkOut'].map((key) => [key, typeof route.query[key] === 'string' ? route.query[key] : ''])))
watch(dates, (value) => Object.assign(draft, value), { immediate: true })
const { data, pending, error, reload } = useRead(id, institutionDetail)

function search() {
  feedback.value = dateRangeError(draft.checkIn, draft.checkOut)
  if (!feedback.value) router.replace({ query: { ...route.query, checkIn: draft.checkIn || undefined, checkOut: draft.checkOut || undefined } })
}
</script>

<template>
  <section class="shell simple-page">
    <RouterLink :to="{ name: 'institutions', query: dates.checkIn && dates.checkOut ? dates : {} }">返回机构搜索</RouterLink>
    <div v-if="pending" class="detail-skeleton" role="status" aria-label="正在加载机构详情">
      <div class="page-heading" aria-hidden="true">
        <span class="detail-placeholder detail-title"></span>
        <span class="detail-placeholder detail-action"></span>
      </div>
      <div class="detail-lines" aria-hidden="true">
        <span class="detail-placeholder detail-meta"></span>
        <span class="detail-placeholder detail-copy"></span>
        <span class="detail-placeholder detail-copy detail-copy-short"></span>
      </div>
      <div class="work-section detail-lines" aria-hidden="true">
        <span class="detail-placeholder detail-section-title"></span>
        <span class="detail-placeholder detail-meta"></span>
        <span class="detail-placeholder detail-meta"></span>
      </div>
    </div>
    <ReadState v-else :error="error" @retry="reload">
      <Transition name="detail-reveal" appear>
        <div v-if="data" class="detail-content">
          <div class="page-heading"><h1>{{ data.name }}</h1><FavoriteToggle :key="data.id" :id="data.id" /></div>
          <p>{{ data.address }} · {{ data.ratingCount ? data.ratingAvg + ' 分' : '暂无评分' }}</p>
          <p class="preserve-lines">{{ data.description }}</p>
          <section v-if="data.environmentImages?.length" class="work-section">
            <h2>寄养环境</h2>
            <div class="photo-list">
              <img v-for="(url, index) in data.environmentImages" :key="url" :src="publicImage(url)" :alt="data.name + ' 环境照片 ' + (index + 1)" loading="lazy" />
            </div>
          </section>
          <section class="work-section">
            <h2>营业时间</h2>
            <dl class="data-list"><template v-for="([key, label]) in days" :key="key"><dt>{{ label }}</dt><dd>{{ !data.openingHours?.[key] || data.openingHours[key] === 'CLOSED' ? '休息' : data.openingHours[key] }}</dd></template></dl>
            <p>机构时区 {{ data.timeZone }}</p>
          </section>
          <section class="work-section">
            <h2>寄养服务</h2>
            <form class="actions work-form" @submit.prevent="search">
              <label class="form-field">入住日期<input v-model="draft.checkIn" type="date" /></label>
              <label class="form-field">离店日期<input v-model="draft.checkOut" type="date" /></label>
              <button class="button button-primary" type="submit">查看可用量</button>
            </form>
            <p v-if="feedback" class="field-error" role="alert">{{ feedback }}</p>
            <StatusBlock v-if="!data.services.length" title="暂无公开寄养服务" />
            <ul v-else class="records plain-list">
              <li v-for="item in data.services" :key="item.id">
                <h3>{{ item.name }}</h3>
                <p>{{ speciesName(item.petSpecies) }} · <MoneyAmount :value="item.nightlyPrice" /> / 晚</p>
                <p class="preserve-lines">{{ item.description }}</p>
                <AvailabilityPanel v-if="dates.checkIn && dates.checkOut" :id="item.id" :dates="dates" />
                <RouterLink class="button button-quiet" :to="{ name: 'customer-booking', params: { serviceId: item.id }, query: dates.checkIn && dates.checkOut ? dates : {} }">预约准备</RouterLink>
              </li>
            </ul>
          </section>
          <ReviewList :key="data.id" :institution-id="data.id" />
        </div>
      </Transition>
    </ReadState>
  </section>
</template>

<style scoped>
.detail-content, .detail-skeleton { margin-block-start: 1rem; }
.detail-skeleton { min-block-size: max(20rem, calc(100svh - 12rem)); }
.detail-content > p { margin-block: .65rem 1.25rem; }
.detail-lines { display: grid; gap: .65rem; margin-block-start: .85rem; }
.detail-lines.work-section { margin-block-start: 1.8rem; }
.detail-placeholder {
  display: block;
  block-size: .95rem;
  border-radius: 6px;
  background: linear-gradient(105deg, var(--tint) 36%, var(--surface) 50%, var(--tint) 64%) 100% 0 / 250% 100%;
  animation: detail-skeleton-sweep 1.45s ease-in-out .14s 3;
}
.detail-title { inline-size: min(16rem, 48%); block-size: 2.5rem; }
.detail-action { inline-size: 9.5rem; block-size: 44px; }
.detail-meta { inline-size: min(14rem, 68%); }
.detail-copy { inline-size: min(42rem, 95%); }
.detail-copy-short { inline-size: min(27rem, 74%); }
.detail-section-title { inline-size: 6rem; block-size: 1.32rem; }
.detail-reveal-enter-active { transition: opacity .24s ease-out, transform .28s cubic-bezier(.22, 1, .36, 1); }
.detail-reveal-enter-from { opacity: 0; transform: translateY(.35rem); }

@keyframes detail-skeleton-sweep { to { background-position: 0 0; } }
@media (prefers-reduced-motion: reduce) {
  .detail-placeholder { animation: none; }
  .detail-reveal-enter-active { transition: none; }
}
</style>
