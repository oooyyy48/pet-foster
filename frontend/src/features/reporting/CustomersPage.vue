<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { customers } from './api'
import { useRead } from '@/shared/composables/request'
import { formatTime, pageNumber } from '@/shared/lib/fields'
import { orderStatuses } from '@/features/orders/status'
import { useInstitutionProfile } from '@/features/institution/profile.store'
import PageLinks from '@/shared/ui/PageLinks.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'

const route = useRoute()
const institution = useInstitutionProfile()
const id = computed(() => route.params.id)
const filters = computed(() => ({ id: id.value, page: pageNumber(route.query.page) }))
const profile = useRead(id, (id, signal) => id ? customers('/' + id, undefined, signal) : null)
const records = useRead(filters, ({ id, page }, signal) => customers(id ? '/' + id + '/orders' : '', { page }, signal))
const zone = computed(() => institution.profile?.timeZone || 'Asia/Shanghai')
const toPage = (page) => ({ query: { page } })
</script>
<template>
  <RouterLink v-if="id" :to="{ name: 'institution-customers' }">返回客户列表</RouterLink>
  <h1 data-page-enter="shell">{{ id ? '客户历史订单' : '机构客户' }}</h1>
  <span hidden :data-page-enter-state="(id && profile.error.value) || records.error.value ? 'settled'
    : (id && !profile.data.value) || records.pending.value ? 'pending' : 'ready'" />
  <ReadState v-if="id" :pending="profile.pending.value" :error="profile.error.value" private-resource @retry="profile.reload">
    <p v-if="profile.data.value" data-page-enter="body">{{ profile.data.value.nickname || '宠物主人' }} · {{ profile.data.value.phone }} · {{ profile.data.value.orders }} 笔预约</p>
  </ReadState>
  <section v-if="!id || profile.data.value" class="work-section">
    <ReadState :pending="records.pending.value" :error="records.error.value" :private-resource="!!id" @retry="records.reload">
      <StatusBlock v-if="!records.data.value?.items.length" :title="id ? '暂无历史订单' : '暂无机构客户'" />
      <ul v-else class="plain-list records">
        <li v-for="item in records.data.value.items" :key="item.id" class="page-heading" data-page-enter="row">
          <template v-if="id">
            <div><RouterLink :to="{ name: 'institution-order', params: { id: item.id } }">{{ item.serviceName }} · {{ item.orderNo }}</RouterLink><p>{{ item.checkIn }} 至 {{ item.checkOut }} · <MoneyAmount :value="item.totalAmount" /></p></div>
            <span class="order-status">{{ orderStatuses[item.status] }}</span>
          </template>
          <template v-else>
            <div><RouterLink :to="{ name: 'institution-customer', params: { id: item.id } }">{{ item.nickname || item.phone }}</RouterLink><p>{{ item.phone }} · 最近预约 {{ formatTime(item.lastOrderAt, zone) }}</p></div>
            <span>{{ item.orders }} 笔预约</span>
          </template>
        </li>
      </ul>
      <PageLinks v-if="records.data.value" :result="records.data.value" :to-page="toPage" />
    </ReadState>
  </section>
</template>
