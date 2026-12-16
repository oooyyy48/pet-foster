<script setup>
import { ArrowUpRight, RefreshCw } from 'lucide-vue-next'
import { formatTime } from '@/shared/lib/fields'
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import FinancePager from './FinancePager.vue'
import { icons, moneyTone, statuses, topupMethods, transactionTypes } from './presentation'
import './finance.css'

const props = defineProps({
  query: { type: Object, required: true },
  timeZone: { type: String, default: 'Asia/Shanghai' },
  orderRoute: { type: String, default: '' },
  empty: { type: String, default: '暂无符合条件的流水' },
  withdrawals: Boolean,
})

const rows = () => props.query.visible.value?.items || []
const methodFor = (entry) => topupMethods.find((method) => method.value === entry.topupMethod)
const typeFor = (entry) => transactionTypes[props.withdrawals ? 'WITHDRAWAL_REQUESTED' : entry.businessType]
const toneFor = (entry) => {
  if (props.withdrawals && props.orderRoute === 'institution-order') return 'neutral'
  return moneyTone(props.withdrawals ? 'OUT' : entry.direction)
}
</script>

<template>
  <div class="finance-ledger" :aria-busy="query.pending.value"
    :data-page-enter-state="query.visible.value ? 'ready' : query.pending.value ? 'pending' : 'settled'">
    <div v-if="!$slots.toolbar" class="finance-ledger-actions">
      <span v-if="query.visible.value" class="finance-count">共 <strong>{{ query.visible.value.total }}</strong> 条</span>
      <span v-else class="finance-count">流水记录</span>
      <button type="button" class="button button-quiet finance-inline finance-refresh-btn" :disabled="query.pending.value" @click="query.reload">
        <RefreshCw :size="15" aria-hidden="true" :class="{ 'is-spinning': query.pending.value }" /> 刷新
      </button>
    </div>
    <slot name="toolbar" />
    <div v-if="query.error.value" class="finance-ledger-message" role="alert">
      <p>{{ query.error.value.message }}</p>
      <button class="button button-quiet" type="button" @click="query.reload">重试</button>
    </div>
    <div v-if="query.pending.value && !query.visible.value" class="finance-skeleton" role="status">
      <span class="finance-sr">正在加载流水…</span>
      <div v-for="n in 4" :key="n" class="finance-skeleton-row" aria-hidden="true" :style="{ '--i': n }">
        <span class="finance-skeleton-icon" /><span class="finance-skeleton-bar" /><span class="finance-skeleton-bar is-short" />
      </div>
    </div>
    <div v-else-if="!query.error.value && !rows().length && !query.pending.value" class="finance-ledger-message finance-empty" role="status">
      <slot name="empty">{{ empty }}</slot>
    </div>
    <template v-if="rows().length">
      <div class="finance-table">
        <div class="finance-head" aria-hidden="true">
          <span>交易</span><span>机构</span><span>时间</span><span class="is-end">金额</span><span class="is-end">状态</span>
        </div>
        <ul class="finance-rows plain-list" aria-label="流水">
          <li v-for="entry in rows()" :key="entry.id" class="finance-row" data-page-enter="row">
            <div class="finance-identity">
              <span class="finance-type-icon" :data-tone="toneFor(entry)"><component :is="typeFor(entry)?.icon || ArrowUpRight" :size="19" aria-hidden="true" /></span>
              <div>
                <strong>{{ typeFor(entry)?.label || entry.businessType }}</strong>
                <span v-if="methodFor(entry)" class="finance-meta">
                  <component :is="methodFor(entry).icon" :size="14" aria-hidden="true" />{{ methodFor(entry).label }}
                </span>
                <RouterLink v-if="entry.orderId && orderRoute" class="finance-meta finance-order-link" :title="entry.orderNo" :to="{ name: orderRoute, params: { id: entry.orderId } }">
                  <span v-if="entry.orderNo" class="record-number">{{ entry.orderNo }}</span><template v-else>关联预约</template>
                </RouterLink>
              </div>
            </div>
            <span class="finance-meta finance-institution"><component :is="icons.Building2" :size="15" aria-hidden="true" />{{ entry.institutionName || '—' }}</span>
            <time class="finance-meta finance-time" :datetime="entry.createdAt"><component :is="icons.Clock3" :size="15" aria-hidden="true" />{{ formatTime(entry.createdAt, timeZone) }}</time>
            <div class="finance-row-money">
              <MoneyAmount class="finance-transaction-amount" :value="entry.amount" :tone="toneFor(entry)" :signed="entry.direction !== 'OUT' || withdrawals" />
              <span v-if="entry.balanceAfter != null" class="finance-meta">可用余额 <MoneyAmount :value="entry.balanceAfter" /></span>
            </div>
            <span class="finance-status" :data-status="entry.status">{{ statuses[entry.status] || entry.status }}</span>
            <details v-if="entry.paidAmount != null" class="finance-row-detail">
              <summary>结算明细</summary>
              <p v-if="entry.orderNo && orderRoute === 'institution-order'" class="finance-meta">订单号 {{ entry.orderNo }}</p>
              <dl class="finance-breakdown">
                <div><dt>实付</dt><dd><MoneyAmount :value="entry.paidAmount" /></dd></div>
                <div><dt>退款</dt><dd><MoneyAmount :value="entry.refundedAmount" /></dd></div>
                <div><dt>平台抽成</dt><dd><MoneyAmount :value="entry.commissionAmount" :tone="entry.businessType === 'PLATFORM_COMMISSION' ? 'in' : 'out'" /></dd></div>
                <div><dt>机构到账</dt><dd><MoneyAmount :value="entry.institutionAmount" tone="in" /></dd></div>
                <div><dt>费率版本</dt><dd>{{ entry.ruleVersion }}</dd></div>
              </dl>
            </details>
            <p v-if="entry.reviewNote && (withdrawals || entry.businessType !== 'WITHDRAWAL_REQUESTED')" class="finance-row-detail finance-meta">审核说明 · {{ entry.reviewNote }}</p>
            <div v-if="$slots.action && !query.pending.value && !query.error.value" class="finance-row-detail"><slot name="action" :entry="entry" /></div>
          </li>
        </ul>
      </div>
    </template>
    <FinancePager v-if="query.visible.value && !query.pending.value && !query.error.value" :result="query.visible.value" :to-page="query.toPage" />
  </div>
</template>
