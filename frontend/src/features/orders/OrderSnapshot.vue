<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { formatTime } from '@/shared/lib/fields'
import OrderStatusBadge from './OrderStatusBadge.vue'

defineProps({ order: { type: Object, required: true }, showStatus: Boolean })
</script>

<template>
  <div class="order-summary work-section">
    <div class="page-heading">
      <div><h2>{{ showStatus ? order.serviceName : '费用与时间明细' }}</h2><p class="order-reference">{{ order.orderNo }}</p></div>
      <OrderStatusBadge v-if="showStatus" :status="order.status" />
    </div>
    <dl class="data-list">
      <dt>寄养日期</dt><dd>{{ order.checkIn }} 至 {{ order.checkOut }} · {{ order.timeZone }}</dd>
      <dt>每晚价格</dt><dd><MoneyAmount :value="order.nightlyPrice" /> × {{ order.nights }} 晚</dd>
      <dt>订单金额</dt><dd class="money-value"><MoneyAmount :value="order.totalAmount" /></dd>
      <template v-if="order.paidAt"><dt>支付时间</dt><dd>{{ formatTime(order.paidAt, order.timeZone) }}</dd></template>
      <template v-if="order.checkedInAt"><dt>实际入住</dt><dd>{{ formatTime(order.checkedInAt, order.timeZone) }}</dd></template>
      <template v-if="order.checkedOutAt"><dt>实际离店</dt><dd>{{ formatTime(order.checkedOutAt, order.timeZone) }}</dd></template>
    </dl>
  </div>
</template>
