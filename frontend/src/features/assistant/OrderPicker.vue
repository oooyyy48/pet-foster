<script setup>
import { computed, onMounted, ref } from 'vue'
import { listOrders } from '@/features/orders/api'
import { orderStatuses } from '@/features/orders/status'
import { useRead, useWrite } from '@/shared/composables/request'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'

const emit = defineEmits(['select', 'dismiss'])
const heading = ref(null)
const pageSize = 5
const initial = useRead(() => 1, (page, signal) => listOrders('customer', { page, pageSize }, signal))
const pagination = useWrite()
const moreOrders = ref([])
const nextPage = ref(2)
const orders = computed(() => [...new Map([...(initial.data.value?.items || []), ...moreOrders.value]
  .map((order) => [order.id, order])).values()])

onMounted(() => heading.value?.focus())

function loadMore() {
  return pagination.run(async (signal) => {
    const next = await listOrders('customer', { page: nextPage.value, pageSize }, signal)
    if (!signal.aborted) {
      moreOrders.value = [...new Map([...moreOrders.value, ...next.items].map((order) => [order.id, order])).values()]
      nextPage.value++
    }
  })
}
</script>

<template>
  <section class="work-section" aria-labelledby="assistant-order-picker-title">
    <div class="page-heading">
      <h2 id="assistant-order-picker-title" ref="heading" tabindex="-1">选择要咨询的订单</h2>
      <button type="button" class="button button-quiet" @click="emit('dismiss')">收起</button>
    </div>
    <ReadState :pending="initial.pending.value" :error="initial.error.value" @retry="initial.reload">
      <p v-if="!initial.data.value?.items.length">暂无可供选择的订单。</p>
      <template v-else>
        <ul class="plain-list assistant-order-options">
          <li v-for="order in orders" :key="order.id">
            <button type="button" class="button button-quiet assistant-order-option" @click="emit('select', order)">
              <strong>{{ order.orderNo }}</strong>
              <span>{{ order.checkIn }} 至 {{ order.checkOut }} · {{ orderStatuses[order.status] || order.status }}</span>
            </button>
          </li>
        </ul>
        <button v-if="(nextPage - 1) * pageSize < initial.data.value.total" type="button" class="button button-quiet"
          :disabled="pagination.pending.value" @click="loadMore">加载更多订单</button>
        <WriteState :error="pagination.error.value" />
      </template>
    </ReadState>
  </section>
</template>
