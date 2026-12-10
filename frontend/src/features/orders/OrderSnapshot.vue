<script setup>
import { ref } from 'vue'
import { ChevronDown, ReceiptText } from 'lucide-vue-next'
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { formatTime } from '@/shared/lib/fields'
import OrderStatusBadge from './OrderStatusBadge.vue'

defineProps({ order: { type: Object, required: true }, showStatus: Boolean })
const open = ref(true)
</script>

<template>
  <section class="snapshot-card">
    <button type="button" class="snapshot-toggle" :aria-expanded="open" @click="open = !open">
      <span class="snapshot-icon" aria-hidden="true"><ReceiptText :size="17" /></span>
      <span class="snapshot-head-copy">
        <h2>{{ showStatus ? order.serviceName : '费用与时间明细' }}</h2>
        <small class="order-reference">{{ order.orderNo }}</small>
      </span>
      <OrderStatusBadge v-if="showStatus" :status="order.status" />
      <ChevronDown class="snapshot-chevron" :class="{ 'is-open': open }" :size="18" aria-hidden="true" />
    </button>

    <div class="snapshot-collapse" :class="{ 'is-open': open }">
      <div class="snapshot-collapse-inner">
        <dl class="snapshot-list">
          <div>
            <dt>寄养日期</dt>
            <dd class="tabular">{{ order.checkIn }} 至 {{ order.checkOut }} · {{ order.timeZone }}</dd>
          </div>
          <div>
            <dt>每晚价格</dt>
            <dd class="tabular"><MoneyAmount :value="order.nightlyPrice" /> × {{ order.nights }} 晚</dd>
          </div>
          <div class="snapshot-total">
            <dt>订单金额</dt>
            <dd class="money-value"><MoneyAmount :value="order.totalAmount" /></dd>
          </div>
          <div v-if="order.paidAt">
            <dt>支付时间</dt>
            <dd class="tabular">{{ formatTime(order.paidAt, order.timeZone) }}</dd>
          </div>
          <div v-if="order.checkedInAt">
            <dt>实际入住</dt>
            <dd class="tabular">{{ formatTime(order.checkedInAt, order.timeZone) }}</dd>
          </div>
          <div v-if="order.checkedOutAt">
            <dt>实际离店</dt>
            <dd class="tabular">{{ formatTime(order.checkedOutAt, order.timeZone) }}</dd>
          </div>
        </dl>
      </div>
    </div>
  </section>
</template>

<style scoped>
.tabular { font-variant-numeric: tabular-nums; }

.snapshot-card {
  padding: clamp(1rem, 2.2vw, 1.35rem);
  border-radius: 16px;
  background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .82);
}
.snapshot-toggle {
  display: flex;
  align-items: center;
  gap: .7rem;
  width: 100%;
  padding: 0;
  border: 0;
  background: transparent;
  color: inherit;
  font: inherit;
  text-align: left;
  cursor: pointer;
}
.snapshot-icon {
  display: grid;
  place-items: center;
  flex: none;
  width: 2.1rem;
  height: 2.1rem;
  border-radius: 10px;
  background: var(--accent-soft);
  color: var(--accent);
}
.snapshot-head-copy {
  display: grid;
  flex: 1;
  min-width: 0;
}
.snapshot-head-copy h2 {
  font-size: 1.06rem;
  margin: 0;
}
.order-reference {
  margin-top: .12rem;
  color: var(--muted);
  font-size: .8rem;
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;
}
.snapshot-chevron {
  flex: none;
  color: var(--muted);
  transition: transform .26s cubic-bezier(.22, 1, .36, 1), color .15s ease;
}
.snapshot-toggle:hover .snapshot-chevron { color: var(--accent); }
.snapshot-chevron.is-open { transform: rotate(180deg); }

.snapshot-collapse {
  display: grid;
  grid-template-rows: 0fr;
  opacity: 0;
  transition: grid-template-rows .26s cubic-bezier(.22, 1, .36, 1), opacity .2s ease;
}
.snapshot-collapse.is-open {
  grid-template-rows: 1fr;
  opacity: 1;
}
.snapshot-collapse-inner {
  overflow: hidden;
  min-height: 0;
}

.snapshot-list {
  display: grid;
  gap: .55rem;
  margin: .9rem 0 0;
  padding-top: .85rem;
  border-top: 1px solid rgb(217 207 193 / .68);
}
.snapshot-list > div {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: .75rem;
  font-size: .89rem;
}
.snapshot-list dt {
  color: var(--muted);
  flex: none;
}
.snapshot-list dd {
  margin: 0;
  color: var(--ink);
  text-align: right;
  overflow-wrap: anywhere;
}
.snapshot-total {
  padding-top: .45rem;
  margin-top: .15rem;
  border-top: 1px dashed rgb(217 207 193 / .8);
}
.snapshot-total dt {
  color: var(--ink);
  font-weight: 650;
}
.snapshot-total dd {
  color: var(--accent);
  font-size: 1.05rem;
}

@media (prefers-reduced-motion: reduce) {
  .snapshot-chevron, .snapshot-collapse { transition: none; }
}
</style>
