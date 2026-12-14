<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowRight, CalendarDays, ChevronRight, ClipboardCheck, Heart, House, PawPrint, Plus, Search, Sun } from 'lucide-vue-next'
import AccountAvatar from '@/shared/media/AccountAvatar.vue'
import cat from './art/cat.webp'
import dog from './art/dog.webp'
import { useSessionStore } from '@/features/auth/session.store'
import { listFavorites } from '@/features/community/api'
import { listPets } from '@/features/customer-profile/api'
import { listOrders } from '@/features/orders/api'
import {
  customerOrderAction,
  customerOrderHint,
  customerOrderTone,
  formatStayRange,
  groupCustomerOrders,
} from '@/features/orders/customer-order-presentation'
import { orderStatuses } from '@/features/orders/status'
import { speciesName } from '@/shared/lib/fields'
import { useRead } from '@/shared/composables/request'
import ReadState from '@/shared/ui/ReadState.vue'

const router = useRouter()
const keyword = ref('')

const session = useSessionStore()
const orders = useRead(() => 1, page => listOrders('customer', { page, pageSize: 20 }), { keepDataOnReload: true })
const pets = useRead(() => 1, page => listPets({ page, pageSize: 6 }), { keepDataOnReload: true })
const favorites = useRead(() => 1, page => listFavorites(page, undefined, 3), { keepDataOnReload: true })
const groups = computed(() => groupCustomerOrders(orders.data.value?.items || []))
const featuredOrder = computed(() => groups.value.care[0] || groups.value.upcoming[0] || groups.value.tasks[0] || null)
const accountName = computed(() => session.account?.nickname || session.account?.phone || '朋友')
const taskCount = computed(() => groups.value.tasks.length)

function orderTarget(order) {
  const action = customerOrderAction(order)
  if (action.kind === 'search') return { name: 'institutions' }
  const target = { name: 'customer-order', params: { id: order.id } }
  if (action.kind === 'health') target.hash = '#health-records'
  return target
}

function search() {
  router.push({ name: 'institutions', query: { keyword: keyword.value.trim() || undefined } })
}
</script>

<template>
  <div class="home-dashboard">
    <header class="home-hero" data-page-enter="shell">
      <div class="welcome">
        <p class="greeting"><Sun :size="19" aria-hidden="true" />你好，<strong>{{ accountName }}</strong></p>
        <h1>我的寄养</h1>
        <p v-if="orders.data.value && !featuredOrder">暂无寄养安排，给毛孩子找个好去处吧。</p>
        <p v-else>查看预约进度，了解毛孩子的照护情况。</p>
      </div>
      <img class="hero-art" src="./art/welcome.webp" width="1080" height="720" alt="" fetchpriority="high" />
      <form role="search" aria-label="查找寄养机构" @submit.prevent="search">
        <Search :size="20" aria-hidden="true" />
        <input v-model="keyword" type="search" maxlength="80" aria-label="机构名称、地址或套餐" placeholder="搜索机构名称、地址或套餐" />
        <button type="submit" class="button button-primary">找寄养<ArrowRight :size="17" aria-hidden="true" /></button>
      </form>
    </header>

    <section v-if="featuredOrder" class="care-feature panel" data-page-enter="body" :class="'is-' + customerOrderTone(featuredOrder.status)" aria-label="当前寄养安排">
      <div class="care-info">
        <span class="status">{{ orderStatuses[featuredOrder.status] }}</span>
        <h2>{{ featuredOrder.petName || '你的宠物' }} · {{ featuredOrder.serviceName }}</h2>
        <p>{{ featuredOrder.institutionName || '寄养机构' }}</p>
      </div>
      <div class="facts">
        <span><CalendarDays :size="17" aria-hidden="true" />{{ formatStayRange(featuredOrder) }} · {{ featuredOrder.nights }} 晚</span>
        <span>预约金额 <MoneyAmount :value="featuredOrder.totalAmount" /></span>
      </div>
      <div class="care-next">
        <p>{{ customerOrderHint(featuredOrder) || '打开预约可查看完整进度与照护记录。' }}</p>
        <RouterLink class="button button-primary" :to="orderTarget(featuredOrder)">
          {{ customerOrderAction(featuredOrder).label }}<ArrowRight :size="16" aria-hidden="true" />
        </RouterLink>
      </div>
    </section>

    <div class="home-grid">
      <section class="panel" aria-labelledby="tasks-heading">
        <div class="panel-heading">
          <h2 id="tasks-heading"><ClipboardCheck aria-hidden="true" />待办事项<span v-if="taskCount" class="count">{{ taskCount }}</span></h2>
          <RouterLink :to="{ name: 'customer-orders' }">全部预约<ChevronRight aria-hidden="true" /></RouterLink>
        </div>
        <ReadState page-entrance :pending="orders.pending.value && !orders.data.value" :error="orders.error.value" @retry="orders.reload">
          <ul v-if="taskCount">
            <li v-for="order in groups.tasks.slice(0, 3)" :key="order.id" data-page-enter="row">
              <RouterLink :to="orderTarget(order)" :class="'is-' + customerOrderTone(order.status)">
                <span class="row-copy">
                  <strong>{{ order.petName || '寄养宠物' }} · {{ order.serviceName }}</strong>
                  <small>{{ customerOrderHint(order) || orderStatuses[order.status] }}</small>
                </span>
                <span class="status">{{ customerOrderAction(order).label }}</span>
              </RouterLink>
            </li>
          </ul>
          <div v-else class="empty">
            <img src="./art/tasks.webp" alt="" />
            <strong>暂无待办事项</strong>
            <p>待支付、机构确认和退款进度会显示在这里。</p>
          </div>
        </ReadState>
      </section>

      <section class="panel" aria-labelledby="pets-heading" :data-page-enter="pets.data.value?.items.length ? 'body' : null">
        <div class="panel-heading">
          <h2 id="pets-heading"><PawPrint aria-hidden="true" />我的宠物</h2>
          <RouterLink :to="{ name: 'customer-pets' }">管理<ChevronRight aria-hidden="true" /></RouterLink>
        </div>
        <ReadState :pending="pets.pending.value && !pets.data.value" :error="pets.error.value" @retry="pets.reload">
          <ul v-if="pets.data.value?.items.length">
            <li v-for="pet in pets.data.value.items.slice(0, 3)" :key="pet.id">
              <RouterLink :to="{ name: 'customer-pets' }">
                <AccountAvatar v-if="pet.photoFileId" :id="pet.photoFileId" :name="pet.name" aria-hidden="true" />
                <span v-else class="pet-mark" aria-hidden="true">
                  <img v-if="['CAT', 'DOG'].includes(pet.species)" :src="pet.species === 'CAT' ? cat : dog" alt="" />
                  <PawPrint v-else />
                </span>
                <span class="row-copy"><strong>{{ pet.name }}</strong><small>{{ speciesName(pet.species) }}{{ pet.breed ? ' · ' + pet.breed : '' }}</small></span>
                <ChevronRight aria-hidden="true" />
              </RouterLink>
            </li>
          </ul>
          <div v-else class="empty">
            <img :src="cat" alt="" />
            <p>添加宠物档案，预约时就能直接选择。</p>
            <RouterLink class="text-link" :to="{ name: 'customer-pets', query: { new: '1' } }"><Plus :size="16" aria-hidden="true" />新增宠物</RouterLink>
          </div>
        </ReadState>
      </section>

      <section class="panel" aria-labelledby="favorites-heading" :data-page-enter="favorites.data.value?.items.length ? 'body' : null">
        <div class="panel-heading">
          <h2 id="favorites-heading"><Heart aria-hidden="true" />收藏的机构</h2>
          <RouterLink :to="{ name: 'customer-favorites' }">查看全部<ChevronRight aria-hidden="true" /></RouterLink>
        </div>
        <ReadState :pending="favorites.pending.value && !favorites.data.value" :error="favorites.error.value" @retry="favorites.reload">
          <ul v-if="favorites.data.value?.items.length">
            <li v-for="item in favorites.data.value.items" :key="item.institutionId">
              <RouterLink :to="{ name: 'institution-detail', params: { id: item.institutionId } }">
                <House :size="21" aria-hidden="true" />
                <span class="row-copy"><strong>{{ item.name }}</strong><small>{{ item.address }}</small></span>
                <ChevronRight aria-hidden="true" />
              </RouterLink>
            </li>
          </ul>
          <div v-else class="empty">
            <img src="./art/saved.webp" alt="" />
            <strong>还没有收藏的机构</strong>
            <RouterLink class="text-link" :to="{ name: 'institutions' }">浏览机构<ArrowRight :size="16" aria-hidden="true" /></RouterLink>
          </div>
        </ReadState>
      </section>
    </div>
  </div>
</template>

<style scoped src="./customer-home.css"></style>
