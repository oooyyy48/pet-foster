<script setup>
import StatusBlock from './StatusBlock.vue'
defineProps({ error: Object, notice: String })
</script>

<template>
  <StatusBlock v-if="error" kind="error" title="操作未完成" :message="error.message" :request-id="error.requestId" />
  <p v-else-if="notice" role="status" class="notice">{{ notice }}</p>
</template>
