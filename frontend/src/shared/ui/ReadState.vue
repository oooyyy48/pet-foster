<script setup>
import { useRouter } from 'vue-router'
import StatusBlock from './StatusBlock.vue'

defineProps({ pending: Boolean, error: Object, privateResource: Boolean, pageEntrance: Boolean })
const emit = defineEmits(['retry'])
const router = useRouter()

function recover(error, privateResource) {
  if (privateResource && error.status === 403) return router.replace({ name: 'forbidden' })
  if (privateResource && error.status === 404) return router.replace({ name: 'resource-not-found' })
  emit('retry')
}
</script>

<template>
  <StatusBlock v-if="pending" kind="loading" title="正在读取…" />
  <StatusBlock v-else-if="error" kind="error"
    :title="error.status === 404 ? '资源不存在或无法访问' : error.status === 403 ? '没有访问权限' : '读取失败'"
    :message="error.message" :request-id="error.requestId">
    <button type="button" class="button button-quiet" @click="recover(error, privateResource)">
      {{ privateResource && [403, 404].includes(error.status) ? '查看详情' : '重试' }}
    </button>
  </StatusBlock>
  <slot v-else />
  <span v-if="pageEntrance" hidden :data-page-enter-state="pending ? 'pending' : error ? 'settled' : 'ready'" />
</template>
