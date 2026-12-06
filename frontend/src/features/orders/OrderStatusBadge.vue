<script setup>
import { orderStatuses } from './status'

defineProps({ status: { type: String, required: true } })
</script>

<template>
  <span class="order-status" :data-status="status">{{ orderStatuses[status] || status }}</span>
</template>
