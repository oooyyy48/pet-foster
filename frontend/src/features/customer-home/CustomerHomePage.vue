<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed } from 'vue'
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
  petInitial,
} from '@/features/orders/customer-order-presentation'
import { orderStatuses } from '@/features/orders/status'
import { speciesName } from '@/shared/lib/fields'
import { useRead } from '@/shared/composables/request'
import ReadState from '@/shared/ui/ReadState.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'

const session = useSessionStore()
const orders = useRead(() => 1, page => listOrders('customer', { page, pageSize: 20 }), { keepDataOnReload: true })
const pets = useRead(() => 1, page => listPets({ page, pageSize: 6 }), { keepDataOnReload: true })
const favorites = useRead(() => 1, page => listFavorites(page, undefined, 3), { keepDataOnReload: true })
const groups = computed(() => groupCustomerOrders(orders.data.value?.items || []))
const featuredOrder = computed(() => groups.value.care[0] || groups.value.upcoming[0] || groups.value.tasks[0] || null)
const accountName = computed(() => session.account?.nickname || session.account?.phone || '你好')
const taskCount = computed(() => groups.value.tasks.length)

function orderTarget(order) {
  const action = customerOrderAction(order)
  if (action.kind === 'search') return { name: 'institutions' }
  const target = { name: 'customer-order', params: { id: order.id } }
  if (action.kind === 'health') target.hash = '#health-records'
  return target
}

function heroLabel(order) {
  if (order.status === 'CHECKED_IN') return '正在照护'
  if (order.status === 'CONFIRMED') return '下一段寄养'
  if (order.status === 'PENDING_CONFIRMATION') return '等待机构确认'
  if (order.status === 'AWAITING_PAYMENT') return '待完成支付'
  return '最近一段寄养'
}
</script>

<template>
  <header class="home-heading" data-page-enter="shell">
    <div>
      <h1>我的寄养</h1>
      <p>{{ accountName }}，从预约到照护，每一步都在这里。</p>
    </div>
    <RouterLink class="button button-primary" :to="{ name: 'institutions' }">查找寄养机构</RouterLink>
  </header>

  <ReadState page-entrance :pending="orders.pending.value && !orders.data.value" :error="orders.error.value" @retry="orders.reload">
    <template v-if="orders.data.value">
      <article v-if="featuredOrder" class="care-feature" data-page-enter="body" :class="'is-' + customerOrderTone(featuredOrder.status)">
        <div class="care-identity">
          <span class="care-pet-mark" aria-hidden="true">{{ petInitial(featuredOrder.petName) }}</span>
          <div>
            <div class="care-status-line">
              <span class="care-status">{{ heroLabel(featuredOrder) }}</span>
              <span class="customer-order-status">{{ orderStatuses[featuredOrder.status] }}</span>
            </div>
            <h2>{{ featuredOrder.petName || '你的宠物' }} · {{ featuredOrder.serviceName }}</h2>
            <p>{{ featuredOrder.institutionName || '寄养机构' }}</p>
          </div>
        </div>

        <dl class="care-facts">
          <div><dt>寄养日期</dt><dd>{{ formatStayRange(featuredOrder) }} · {{ featuredOrder.nights }} 晚</dd></div>
          <div><dt>预约金额</dt><dd class="money-value"><MoneyAmount :value="featuredOrder.totalAmount" /></dd></div>
        </dl>

        <div class="care-next">
          <p>{{ customerOrderHint(featuredOrder) || '打开预约可查看完整进度与照护记录。' }}</p>
          <RouterLink class="button button-primary" :to="orderTarget(featuredOrder)">
            {{ customerOrderAction(featuredOrder).label }}
          </RouterLink>
        </div>
      </article>

      <article v-else class="care-feature is-empty">
        <div>
          <h2>还没有寄养安排</h2>
          <p>先看看附近的寄养机构，给宠物安排一段安心照护。</p>
        </div>
        <RouterLink class="button button-primary" :to="{ name: 'institutions' }">开始查找</RouterLink>
      </article>
    </template>
    <StatusBlock v-else-if="!orders.error.value" title="正在准备你的寄养首页…" />
  </ReadState>

  <div class="home-grid">
    <section class="task-panel" aria-labelledby="tasks-heading">
      <div class="section-heading">
        <div>
          <h2 id="tasks-heading">需要你处理</h2>
          <p v-if="orders.data.value">{{ taskCount ? '优先处理这些事项，避免错过预约进度。' : '现在没有需要你处理的事项。' }}</p>
          <p v-else-if="orders.error.value">预约进度暂时无法读取。</p>
          <p v-else>正在读取预约进度…</p>
        </div>
        <RouterLink v-if="taskCount" :to="{ name: 'customer-orders' }">全部预约</RouterLink>
      </div>

      <ul v-if="taskCount" class="task-list">
        <li v-for="order in groups.tasks.slice(0, 3)" :key="order.id" data-page-enter="row">
          <RouterLink :to="orderTarget(order)" class="task-row">
            <span class="task-mark" :class="'is-' + customerOrderTone(order.status)" aria-hidden="true"></span>
            <span class="task-copy">
              <strong>{{ order.petName || '寄养宠物' }} · {{ order.serviceName }}</strong>
              <span>{{ customerOrderHint(order) }}</span>
            </span>
            <span class="task-action">{{ customerOrderAction(order).label }}</span>
          </RouterLink>
        </li>
      </ul>
      <div v-else-if="orders.data.value" class="task-empty">
        <p>后续如果有待支付、机构确认或退款进度，会优先显示在这里。</p>
      </div>
      <div v-else-if="orders.error.value" class="task-empty">
        <p>{{ orders.error.value.message }}</p>
        <button type="button" class="button button-quiet" @click="orders.reload">重试</button>
      </div>
    </section>

    <aside class="home-aside">
      <section class="aside-section" aria-labelledby="pets-heading" :data-page-enter="pets.data.value?.items.length ? 'body' : null">
        <div class="section-heading compact">
          <h2 id="pets-heading">我的宠物</h2>
          <RouterLink :to="{ name: 'customer-pets' }">管理</RouterLink>
        </div>
        <ReadState :pending="pets.pending.value && !pets.data.value" :error="pets.error.value" @retry="pets.reload">
          <ul v-if="pets.data.value?.items.length" class="pet-list">
            <li v-for="pet in pets.data.value.items.slice(0, 3)" :key="pet.id">
              <RouterLink :to="{ name: 'customer-pets' }">
                <span class="pet-mark" aria-hidden="true">{{ petInitial(pet.name) }}</span>
                <span><strong>{{ pet.name }}</strong><small>{{ speciesName(pet.species) }}{{ pet.breed ? ' · ' + pet.breed : '' }}</small></span>
              </RouterLink>
            </li>
          </ul>
          <div v-else class="aside-empty">
            <p>建立宠物档案后，预约时可以直接选择。</p>
            <RouterLink class="button button-quiet" :to="{ name: 'customer-pets', query: { new: '1' } }">新增宠物</RouterLink>
          </div>
        </ReadState>
      </section>

      <section class="aside-section" aria-labelledby="favorites-heading" :data-page-enter="favorites.data.value?.items.length ? 'body' : null">
        <div class="section-heading compact">
          <h2 id="favorites-heading">收藏的机构</h2>
          <RouterLink :to="{ name: 'customer-favorites' }">查看全部</RouterLink>
        </div>
        <ReadState :pending="favorites.pending.value && !favorites.data.value" :error="favorites.error.value" @retry="favorites.reload">
          <ul v-if="favorites.data.value?.items.length" class="favorite-list">
            <li v-for="item in favorites.data.value.items" :key="item.institutionId">
              <RouterLink :to="{ name: 'institution-detail', params: { id: item.institutionId } }">{{ item.name }}</RouterLink>
              <span>{{ item.address }}</span>
            </li>
          </ul>
          <div v-else class="aside-empty">
            <p>收藏常去的机构，下次预约会更快。</p>
            <RouterLink class="button button-quiet" :to="{ name: 'institutions' }">浏览机构</RouterLink>
          </div>
        </ReadState>
      </section>
    </aside>
  </div>
</template>

<style scoped>
.home-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 1rem;
  margin-bottom: 1.35rem;
}

.home-heading p {
  margin-top: .3rem;
  font-size: .95rem;
}

.care-feature {
  position: relative;
  overflow: hidden;
  display: grid;
  grid-template-columns: minmax(0, 1.25fr) minmax(14rem, .75fr) auto;
  align-items: center;
  gap: clamp(1.2rem, 3vw, 2.5rem);
  padding: clamp(1.25rem, 3vw, 2rem);
  border: 1px solid #c9d0bf;
  border-radius: 16px;
  background: #f2f5ea;
}

.care-feature::after {
  position: absolute;
  right: -4rem;
  bottom: -7rem;
  width: 15rem;
  height: 15rem;
  border: 1px solid rgb(56 81 57 / .1);
  border-radius: 50%;
  content: '';
  pointer-events: none;
}

.care-feature.is-attention {
  border-color: #dfc69a;
  background: #fbf2df;
}

.care-feature.is-empty {
  grid-template-columns: minmax(0, 1fr) auto;
  background: var(--surface);
}

.care-feature.is-empty h2 { font-size: 1.35rem; }
.care-feature.is-empty p { margin-top: .3rem; }

.care-identity {
  display: flex;
  align-items: center;
  gap: 1rem;
  min-width: 0;
}

.care-pet-mark {
  flex: 0 0 auto;
  width: 5rem;
  height: 5rem;
  display: grid;
  place-items: center;
  border-radius: 50%;
  background: #dfe7d6;
  color: var(--accent);
  font-size: 1.8rem;
  font-weight: 780;
}

.care-status-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: .45rem;
}

.care-status {
  font-size: .78rem;
  font-weight: 760;
  letter-spacing: .02em;
}

.customer-order-status {
  padding: .15rem .42rem;
  border-radius: 5px;
  background: rgb(255 255 255 / .58);
  color: var(--accent);
  font-size: .74rem;
  font-weight: 680;
}

.is-attention .customer-order-status { background: #fae7c8; color: #71420d; }

.care-identity h2 {
  margin-top: .35rem;
  font-size: clamp(1.25rem, 2.4vw, 1.65rem);
}

.care-identity p { margin-top: .15rem; }

.care-facts {
  display: grid;
  gap: .65rem;
  margin: 0;
  padding-left: clamp(0rem, 2vw, 1.4rem);
  border-left: 1px solid rgb(56 81 57 / .18);
}

.care-facts dt {
  color: #63695b;
  font-size: .76rem;
  font-weight: 650;
}

.care-facts dd {
  margin: .08rem 0 0;
  font-size: .94rem;
  font-weight: 680;
}

.care-next {
  position: relative;
  z-index: 1;
  display: grid;
  justify-items: end;
  gap: .7rem;
  max-width: 14rem;
}

.care-next p {
  color: #5a614f;
  font-size: .84rem;
  text-align: right;
}

.home-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.7fr) minmax(17rem, .8fr);
  align-items: start;
  gap: 1.1rem;
  margin-top: 1.1rem;
}

.task-panel,
.aside-section {
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--surface);
}

.task-panel { padding: 1.15rem; }

.section-heading {
  display: flex;
  align-items: start;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: .6rem 1rem;
}

.section-heading h2 { font-size: 1.15rem; }
.section-heading p { margin-top: .2rem; font-size: .86rem; }
.section-heading > a { color: var(--accent); font-size: .84rem; font-weight: 680; }
.section-heading.compact { align-items: center; }
.section-heading.compact h2 { font-size: 1rem; }

.task-list,
.pet-list,
.favorite-list {
  padding: 0;
  margin: .8rem 0 0;
  list-style: none;
}

.task-list {
  display: grid;
  gap: .25rem;
}

.task-list li + li { border-top: 1px solid #e6ded2; }

.task-row {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: .8rem;
  min-height: 4.35rem;
  padding: .7rem .25rem;
  text-decoration: none;
}

.task-row:hover .task-copy strong { text-decoration: underline; }

.task-mark {
  width: .55rem;
  height: .55rem;
  border: 2px solid #8f9288;
  border-radius: 50%;
}

.task-mark.is-attention { border-color: #b66a1e; background: #e6a54c; }
.task-mark.is-waiting { border-color: #98805f; background: #d6c4a3; }
.task-mark.is-live { border-color: var(--accent); background: #779a66; }
.task-mark.is-danger { border-color: var(--error); background: #bd655a; }

.task-copy {
  display: grid;
  gap: .15rem;
  min-width: 0;
}

.task-copy strong {
  font-size: .92rem;
  overflow-wrap: anywhere;
}

.task-copy > span {
  color: var(--muted);
  font-size: .8rem;
}

.task-action {
  color: var(--accent);
  font-size: .82rem;
  font-weight: 700;
  white-space: nowrap;
}

.task-empty {
  margin-top: .75rem;
  padding: .9rem;
  border-radius: 9px;
  background: var(--tint);
}

.home-aside {
  display: grid;
  gap: 1.1rem;
}

.aside-section { padding: 1rem; }

.pet-list li + li,
.favorite-list li + li {
  border-top: 1px solid #e6ded2;
}

.pet-list a {
  min-height: 3.8rem;
  display: flex;
  align-items: center;
  gap: .7rem;
  text-decoration: none;
}

.pet-list a:hover strong,
.favorite-list a:hover {
  text-decoration: underline;
}

.pet-mark {
  width: 2.35rem;
  height: 2.35rem;
  display: grid;
  flex: 0 0 auto;
  place-items: center;
  border-radius: 50%;
  background: var(--accent-soft);
  color: var(--accent);
  font-size: .88rem;
  font-weight: 760;
}

.pet-list a > span:last-child {
  display: grid;
  min-width: 0;
}

.pet-list strong { font-size: .9rem; }
.pet-list small { color: var(--muted); font-size: .76rem; }

.favorite-list li {
  display: grid;
  gap: .15rem;
  padding: .65rem 0;
}

.favorite-list a { font-size: .9rem; font-weight: 680; }
.favorite-list span { color: var(--muted); font-size: .76rem; }

.aside-empty {
  display: grid;
  gap: .65rem;
  margin-top: .7rem;
}

.aside-empty p { font-size: .82rem; }
.aside-empty .button { justify-self: start; min-height: 38px; font-size: .82rem; }

@media (max-width: 900px) {
  .care-feature {
    grid-template-columns: minmax(0, 1fr) auto;
  }

  .care-facts {
    grid-column: 1;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    padding: .8rem 0 0;
    border-top: 1px solid rgb(56 81 57 / .16);
    border-left: 0;
  }

  .care-next {
    grid-column: 2;
    grid-row: 1 / span 2;
  }

  .home-grid { grid-template-columns: 1fr; }
  .home-aside { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}

@media (max-width: 640px) {
  .home-heading { align-items: start; }
  .home-heading > .button { display: none; }

  .care-feature,
  .care-feature.is-empty {
    grid-template-columns: 1fr;
    gap: 1rem;
    padding: 1.1rem;
  }

  .care-pet-mark {
    width: 3.9rem;
    height: 3.9rem;
    font-size: 1.35rem;
  }

  .care-facts,
  .care-next {
    grid-column: auto;
    grid-row: auto;
  }

  .care-next {
    justify-items: stretch;
    max-width: none;
  }

  .care-next p { text-align: left; }
  .home-aside { grid-template-columns: 1fr; }
  .task-row { grid-template-columns: auto minmax(0, 1fr); }
  .task-action { grid-column: 2; justify-self: start; }
}
</style>
