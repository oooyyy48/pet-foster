<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead } from '@/shared/composables/request'
import { pageNumber, formatTime } from '@/shared/lib/fields'
import ReadState from '@/shared/ui/ReadState.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { reviewQueue } from './api'
import { reviewLabels, reviewTypeLabel } from './fields'

const route = useRoute()
const router = useRouter()
const filter = computed(() => ({
  status: Object.hasOwn(reviewLabels, route.query.status) ? route.query.status : 'PENDING',
  page: pageNumber(route.query.page),
}))
const { data, error, pending, reload } = useRead(filter, reviewQueue)
const toPage = (page) => ({ name: 'admin-institution-reviews', query: { status: filter.value.status, page } })
</script>

<template>
  <h1 data-page-enter="shell">机构审核</h1>
  <label class="form-field compact-field" data-page-enter="shell">审核状态
    <select :value="filter.status" @change="router.push({ query: { status: $event.target.value } })">
      <option v-for="(label, value) in reviewLabels" :key="value" :value="value">{{ label }}</option>
    </select>
  </label>
  <ReadState page-entrance :pending="pending" :error="error" @retry="reload">
    <StatusBlock v-if="!data?.items.length" title="当前状态没有审核记录" />
    <ul v-else class="records plain-list">
      <li v-for="item in data.items" :key="item.id" data-page-enter="row">
        <RouterLink :to="{ name: 'admin-institution-review', params: { id: item.id }, query: route.query }">
          {{ item.profileSnapshot.name }} · 第 {{ item.submissionNo }} 次送审
        </RouterLink>
        <p>{{ reviewTypeLabel(item.reviewType) }} · {{ formatTime(item.submittedAt, item.profileSnapshot.timeZone) }}</p>
      </li>
    </ul>
    <PageLinks v-if="data" :result="data" :to-page="toPage" />
  </ReadState>
</template>
