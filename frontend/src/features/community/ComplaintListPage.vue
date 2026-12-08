<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead } from '@/shared/composables/request'
import { formatTime, pageNumber } from '@/shared/lib/fields'
import ReadState from '@/shared/ui/ReadState.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { listComplaints } from './api'
import { complaintCategories, complaintStatuses } from './complaint-status'

const route = useRoute()
const router = useRouter()
const role = computed(() => route.meta.complaintRole)
const filter = computed(() => ({
  page: pageNumber(route.query.page),
  status: role.value === 'admin' && route.query.unresolved === 'true'
    ? 'UNRESOLVED'
    : Object.hasOwn(complaintStatuses, route.query.status) ? route.query.status : '',
}))
const queryStatus = status => status === 'UNRESOLVED' ? { unresolved: 'true' } : { status: status || undefined }
const query = computed(() => ({ ...filter.value, role: role.value }))
const { data, pending, error, reload } = useRead(query, ({ role, page, status }, signal) => listComplaints(role, { page, ...queryStatus(status) }, signal))
const toPage = (page) => ({ query: { page, ...queryStatus(filter.value.status) } })
</script>
<template>
  <h1 data-page-enter="shell">投诉管理</h1>
  <label class="form-field compact-field" data-page-enter="shell">投诉状态<select :value="filter.status" @change="router.push({ query: queryStatus($event.target.value) })">
    <option value="">全部状态</option>
    <option v-if="role === 'admin'" value="UNRESOLVED">未结（待处理及处理中）</option>
    <option v-for="(label, status) in complaintStatuses" :key="status" :value="status">{{ label }}</option>
  </select></label>
  <ReadState page-entrance :pending="pending" :error="error" @retry="reload">
    <StatusBlock v-if="!data?.items.length" title="此状态暂无投诉" />
    <ul v-else class="records plain-list">
      <li v-for="item in data.items" :key="item.id" class="page-heading" data-page-enter="row">
        <div>
          <RouterLink :to="{ name: role + '-complaint', params: { id: item.id }, query: route.query }">{{ complaintCategories[item.category] || item.category }} · 工单 {{ item.id }}</RouterLink>
          <p>{{ formatTime(item.createdAt, 'Asia/Shanghai') }}</p>
        </div>
        <span class="order-status">{{ complaintStatuses[item.status] }}</span>
      </li>
    </ul>
    <PageLinks v-if="data" :result="data" :to-page="toPage" />
  </ReadState>
</template>
