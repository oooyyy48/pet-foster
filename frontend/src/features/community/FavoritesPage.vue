<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { pageNumber } from '@/shared/lib/fields'
import { useRead, useWrite } from '@/shared/composables/request'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { listFavorites, removeFavorite } from './api'

const route = useRoute()
const router = useRouter()
const page = computed(() => pageNumber(route.query.page))
const favorites = useRead(page, listFavorites)
const write = useWrite()
function remove(id) {
  return write.run(async (signal) => {
    await removeFavorite(id, signal)
    if (favorites.data.value?.items.length === 1 && page.value > 1) await router.replace({ query: { page: page.value - 1 } })
    else favorites.reload()
  }, '已取消收藏。')
}
</script>
<template>
  <header class="page-heading"><h1>我的收藏</h1><RouterLink class="button button-quiet" :to="{ name: 'institutions' }">查找寄养机构</RouterLink></header>
  <WriteState :error="write.error.value" :notice="write.notice.value" />
  <ReadState :pending="favorites.pending.value" :error="favorites.error.value" @retry="favorites.reload">
    <StatusBlock v-if="!favorites.data.value?.items.length" title="暂无收藏" />
    <ul v-else class="records plain-list">
      <li v-for="item in favorites.data.value.items" :key="item.institutionId" class="page-heading">
        <div><RouterLink :to="{ name: 'institution-detail', params: { id: item.institutionId } }">{{ item.name }}</RouterLink><p>{{ item.address }}</p></div>
        <button type="button" class="button button-quiet" :disabled="write.pending.value" @click="remove(item.institutionId)">取消收藏</button>
      </li>
    </ul>
    <PageLinks v-if="favorites.data.value" :result="favorites.data.value" :to-page="(page) => ({ query: { page } })" />
  </ReadState>
</template>
