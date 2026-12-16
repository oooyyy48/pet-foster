<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead } from '@/shared/composables/request'
import { formatTime, pageNumber } from '@/shared/lib/fields'
import PageLinks from '@/shared/ui/PageLinks.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { listRefunds } from './api'
import { refundStatuses } from './status'

const route = useRoute()
const router = useRouter()
const filter = computed(() => ({
  status: Object.hasOwn(refundStatuses, route.query.status) ? route.query.status : 'PENDING',
  page: pageNumber(route.query.page),
}))
const { data, pending, error, reload } = useRead(filter, listRefunds)
const toPage = (page) => ({ query: { status: filter.value.status, page } })
</script>

<template>
  <h1 data-page-enter="shell">退款审核</h1>
  <label class="form-field compact-field" data-page-enter="shell">退款状态
    <select :value="filter.status" @change="router.push({ query: { status: $event.target.value } })">
      <option v-for="(label, status) in refundStatuses" :key="status" :value="status">{{ label }}</option>
    </select>
  </label>
  <ReadState page-entrance :pending="pending" :error="error" @retry="reload">
    <StatusBlock v-if="!data?.items.length" title="此状态暂无退款申请" />
    <ul v-else class="records plain-list">
      <li v-for="refund in data.items" :key="refund.id" class="page-heading" data-page-enter="row">
        <div>
          <RouterLink class="record-number" :to="{ name: 'admin-refund', params: { id: refund.id }, query: route.query }">{{ refund.refundNo }}</RouterLink>
          <p class="refund-meta">{{ formatTime(refund.createdAt, 'Asia/Shanghai') }} · {{ refundStatuses[refund.status] }}</p>
        </div>
        <MoneyAmount class="refund-amount" :value="refund.requestedAmount" />
      </li>
    </ul>
    <PageLinks v-if="data" :result="data" :to-page="toPage" />
  </ReadState>
</template>

<style scoped>
.refund-amount { font-weight: 600; }
</style>
