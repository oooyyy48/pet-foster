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
    <ReadState :pending="pending" :error="error" @retry="reload">
      <template v-if="data">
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
      </template>
    </ReadState>
  </section>
</template>
