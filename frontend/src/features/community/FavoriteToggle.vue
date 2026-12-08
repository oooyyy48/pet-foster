<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { Heart, LoaderCircle, RotateCw } from 'lucide-vue-next'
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
const busy = computed(() => favorite.pending.value || write.pending.value)
const saved = computed(() => favorite.data.value === true)
const label = computed(() => {
  if (favorite.pending.value) return '正在读取收藏…'
  if (favorite.error.value) return '重试读取收藏'
  return saved.value ? '取消收藏' : '收藏机构'
})

function toggle() {
  if (busy.value) return
  if (favorite.error.value) return favorite.reload()

  const next = !saved.value
  return write.run(async (signal) => {
    await (next ? addFavorite : removeFavorite)(props.id, signal)
    if (!signal.aborted) favorite.data.value = next
  })
}
</script>

<template>
  <div v-if="customerId || !session.account" class="favorite-toggle">
    <template v-if="customerId">
      <button type="button" class="button button-quiet favorite-action" :class="{ 'is-saved': saved }"
        :aria-label="label" :aria-disabled="busy" :aria-busy="busy" @click="toggle">
        <span class="favorite-symbol" aria-hidden="true">
          <RotateCw v-if="favorite.error.value" :size="16" />
          <Heart v-else :size="16" class="favorite-heart" :class="{ 'is-muted': busy }" />
          <LoaderCircle v-if="busy" :size="16" class="favorite-spinner" />
        </span>
        <span class="favorite-label" aria-hidden="true">
          <Transition name="favorite-label">
            <span :key="label">{{ label }}</span>
          </Transition>
        </span>
      </button>
      <WriteState :error="write.error.value" />
    </template>
    <RouterLink v-else class="button button-quiet favorite-action" :to="loginTarget(route.fullPath)">
      <Heart :size="16" aria-hidden="true" /> <span>登录后收藏</span>
    </RouterLink>
  </div>
</template>

<style scoped>
.favorite-toggle { inline-size: min(9.5rem, 100%); }
.favorite-toggle :deep(.status-block) { overflow-wrap: anywhere; }
.favorite-action {
  display: grid;
  grid-template-columns: 16px 1fr;
  gap: .375rem;
  inline-size: 100%;
  min-block-size: 44px;
  padding-inline: .65rem;
  font-size: .875rem;
  text-align: center;
  white-space: nowrap;
  transition: color .18s ease, background-color .18s ease, border-color .18s ease;
}
.favorite-action.is-saved { background: var(--accent-soft); border-color: var(--accent); }
.favorite-action.is-saved:not([aria-disabled="true"]):hover { background: var(--surface); }
.favorite-action[aria-disabled="true"] { cursor: wait; }
.favorite-symbol { display: grid; place-items: center; }
.favorite-symbol > svg { grid-area: 1 / 1; }
.favorite-heart { fill: transparent; transition: fill .18s ease, opacity .16s ease; }
.is-saved .favorite-heart { fill: currentColor; }
.favorite-heart.is-muted { opacity: 0; }
.favorite-spinner { animation: favorite-spin .8s linear infinite; }
.favorite-label { display: grid; place-items: center; }
.favorite-label > span { grid-area: 1 / 1; }
.favorite-label-enter-active, .favorite-label-leave-active { transition: opacity .16s ease, transform .16s ease; }
.favorite-label-enter-from { opacity: 0; transform: translateY(.18rem); }
.favorite-label-leave-to { opacity: 0; transform: translateY(-.18rem); }

@keyframes favorite-spin { to { transform: rotate(1turn); } }
@media (prefers-reduced-motion: reduce) {
  .favorite-action, .favorite-heart, .favorite-label-enter-active, .favorite-label-leave-active { transition: none; }
  .favorite-spinner { animation: none; }
}
</style>
