<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed } from 'vue'
import OrderStatusBadge from './OrderStatusBadge.vue'
import PetPhoto from '@/features/customer-profile/PetPhoto.vue'
import {
  customerOrderAction,
  customerOrderHint,
  customerOrderTone,
  formatStayRange,
  petInitial,
} from './customer-order-presentation'

const props = defineProps({
  order: { type: Object, required: true },
  query: { type: Object, default: () => ({}) },
})

const action = computed(() => customerOrderAction(props.order))
const tone = computed(() => customerOrderTone(props.order.status))
const title = computed(() => props.order.petName
  ? `${props.order.petName} · ${props.order.serviceName}`
  : props.order.serviceName)
const detailTarget = computed(() => ({ name: 'customer-order', params: { id: props.order.id }, query: props.query }))
const actionTarget = computed(() => {
  if (action.value.kind === 'search') return { name: 'institutions' }
  const target = { ...detailTarget.value }
  if (action.value.kind === 'health') target.hash = '#health-records'
  if (props.order.status === 'AWAITING_PAYMENT') target.hash = '#order-actions'
  if (props.order.status === 'REFUND_PENDING') target.hash = '#order-refunds'
  return target
})
</script>

<template>
  <article :id="'order-row-' + order.id" tabindex="-1" class="customer-order-card" :class="'is-' + tone">
    <PetPhoto v-if="order.petPhotoFileId" :pet="{ photoFileId: order.petPhotoFileId }" class="order-pet-mark" />
    <div v-else class="order-pet-mark" aria-hidden="true">{{ petInitial(order.petName) }}</div>
    <div class="order-card-copy">
      <div class="order-card-topline">
        <OrderStatusBadge :status="order.status" />
        <span class="order-card-reference">{{ order.orderNo }}</span>
      </div>
      <h3><RouterLink :to="detailTarget">{{ title }}</RouterLink></h3>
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

.order-card-reference {
  color: var(--muted);
  font-size: .75rem;
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;
}

.order-card-copy h3 {
  margin-top: .35rem;
  font-size: 1.08rem;
  line-height: 1.35;
}

.order-card-copy h3 a { text-decoration: none; }
.order-card-copy h3 a:hover { text-decoration: underline; }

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
