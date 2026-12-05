<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed } from 'vue'
import { orderStatuses } from './status'
import {
  customerOrderAction,
  customerOrderHint,
  customerOrderTone,
  formatStayRange,
  petInitial,
} from './customer-order-presentation'

const props = defineProps({
  order: { type: Object, required: true },
})

const action = computed(() => customerOrderAction(props.order))
const tone = computed(() => customerOrderTone(props.order.status))
const title = computed(() => props.order.petName
  ? `${props.order.petName} · ${props.order.serviceName}`
  : props.order.serviceName)
const actionTarget = computed(() => {
  if (action.value.kind === 'search') return { name: 'institutions' }
  const target = {
    name: 'customer-order',
    params: { id: props.order.id },
  }
  if (action.value.kind === 'health') target.hash = '#health-records'
  return target
})
</script>

<template>
  <article class="customer-order-card" :class="'is-' + tone">
    <div class="order-pet-mark" aria-hidden="true">{{ petInitial(order.petName) }}</div>
    <div class="order-card-copy">
      <div class="order-card-topline">
        <span class="order-status customer-order-status">{{ orderStatuses[order.status] || order.status }}</span>
        <span class="order-card-reference">{{ order.orderNo }}</span>
      </div>
      <h2><RouterLink :to="{ name: 'customer-order', params: { id: order.id } }">{{ title }}</RouterLink></h2>
      <p class="order-card-context">
        <span v-if="order.institutionName">{{ order.institutionName }}</span>
        <span>{{ formatStayRange(order) }} · {{ order.nights }} 晚</span>
      </p>
      <p v-if="customerOrderHint(order)" class="order-card-hint">{{ customerOrderHint(order) }}</p>
    </div>
    <div class="order-card-action">
      <strong class="money-value"><MoneyAmount :value="order.totalAmount" /></strong>
      <RouterLink class="button" :class="tone === 'attention' ? 'button-primary' : 'button-quiet'" :to="actionTarget">
        {{ action.label }}
      </RouterLink>
    </div>
  </article>
</template>

<style scoped>
.customer-order-card {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: 1rem;
  padding: 1rem;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--surface);
}

.customer-order-card + .customer-order-card { margin-top: .65rem; }

.order-pet-mark {
  display: grid;
  place-items: center;
  width: 3.15rem;
  height: 3.15rem;
  border-radius: 50%;
  background: #e8eadf;
  color: var(--accent);
  font-size: 1.22rem;
  font-weight: 760;
}

.order-card-copy { min-width: 0; }

.order-card-topline {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: .45rem .7rem;
}

.customer-order-status {
  padding: .2rem .48rem;
  border-radius: 5px;
  font-size: .76rem;
  font-weight: 720;
}

.is-attention .customer-order-status { background: #fae7c8; color: #71420d; }
.is-waiting .customer-order-status { background: #efe9d9; color: #67563b; }
.is-live .customer-order-status { background: #e4eddf; color: #36513a; }
.is-danger .customer-order-status { background: var(--error-soft); color: var(--error); }
.is-neutral .customer-order-status { background: #eeece7; color: #5c5d57; }

.order-card-reference {
  color: var(--muted);
  font-size: .75rem;
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;
}

.order-card-copy h2 {
  margin-top: .35rem;
  font-size: 1.08rem;
  line-height: 1.35;
}

.order-card-copy h2 a { text-decoration: none; }
.order-card-copy h2 a:hover { text-decoration: underline; }

.order-card-context,
.order-card-hint {
  margin-top: .25rem;
  font-size: .88rem;
}

.order-card-context {
  display: flex;
  flex-wrap: wrap;
  gap: .15rem .75rem;
}

.order-card-hint { color: #6d5735; }

.order-card-action {
  min-width: 7.5rem;
  display: grid;
  justify-items: end;
  gap: .45rem;
}

.order-card-action .button { min-width: 6.5rem; }

@media (max-width: 640px) {
  .customer-order-card {
    grid-template-columns: auto minmax(0, 1fr);
    align-items: start;
    gap: .75rem;
  }

  .order-pet-mark {
    width: 2.65rem;
    height: 2.65rem;
    font-size: 1rem;
  }

  .order-card-action {
    grid-column: 1 / -1;
    grid-template-columns: 1fr auto;
    align-items: center;
    justify-items: start;
    min-width: 0;
    padding-top: .1rem;
  }

  .order-card-action .button {
    justify-self: end;
    min-width: 7.25rem;
  }
}
</style>
