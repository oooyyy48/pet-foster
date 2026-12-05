<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { useSessionStore } from '@/features/auth/session.store'
import { loginTarget } from '@/app/router/access'
import { useRead, useWrite } from '@/shared/composables/request'
import WriteState from '@/shared/ui/WriteState.vue'
import { listFavorites, addFavorite, removeFavorite } from './api'

const props = defineProps({ id: { type: String, required: true } })
const session = useSessionStore()
const route = useRoute()
const customerId = computed(() => session.account?.role === 'CUSTOMER' ? session.account.id : null)
const favorite = useRead(customerId, async (customer, signal) => {
  if (!customer) return false
  for (let page = 1; page <= 100000; page++) {
    const result = await listFavorites(page, signal, 100)
    if (result.items.some((item) => item.institutionId === props.id)) return true
    if (!result.items.length || page * result.pageSize >= result.total) break
  }
  return false
})
const write = useWrite()
function toggle() {
  return write.run(async (signal) => {
    try {
      await (favorite.data.value ? removeFavorite : addFavorite)(props.id, signal)
    } finally {
      if (!signal.aborted) favorite.reload()
    }
  })
}
</script>
<template>
  <div>
    <template v-if="customerId">
      <button v-if="favorite.error.value" type="button" class="button button-quiet" @click="favorite.reload">重试读取收藏</button>
      <button v-else type="button" class="button button-quiet" :disabled="write.pending.value || favorite.pending.value" @click="toggle">
        {{ favorite.pending.value ? '正在读取收藏…' : favorite.data.value ? '取消收藏' : '收藏机构' }}
      </button>
      <WriteState :error="write.error.value" />
    </template>
    <RouterLink v-else-if="!session.account" class="button button-quiet" :to="loginTarget(route.fullPath)">登录后收藏</RouterLink>
  </div>
</template>
