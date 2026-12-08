<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { Plus, Wallet } from 'lucide-vue-next'
import FinanceLedger from './FinanceLedger.vue'
import FinanceFilters from './FinanceFilters.vue'
import RechargeDialog from './RechargeDialog.vue'
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { topupMethods } from './presentation'
import { useFinanceLedger } from './useFinanceLedger'
import { cents } from '@/shared/lib/money'
import { submission } from '@/shared/lib/submission'
import { ApiError } from '@/shared/api/api-error'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { getBalance, getLedger, getTopupInstitutions, topUp } from './api'

const route = useRoute()
const orderId = computed(() => typeof route.query.orderId === 'string' && /^\d+$/.test(route.query.orderId) ? route.query.orderId : null)
const editing = ref(route.query.topup === '1')
const topupButton = ref(null)
const wallet = useRead(() => null, (_, signal) => getBalance(signal), { keepDataOnReload: true })
const institutions = useRead(() => null, (_, signal) => getTopupInstitutions(signal))
const ledger = useFinanceLedger(getLedger)
const method = ref(topupMethods[0].value)
const amount = ref('')
const write = useWrite()
const success = ref(null)
const attempt = submission()
watch([amount, method], () => attempt.clear(), { flush: 'sync' })

async function toggle(value) {
  if (value) success.value = null
  editing.value = value
  await nextTick()
  if (!value) topupButton.value?.focus()
}

const settle = (ms) => new Promise((resolve) => setTimeout(resolve, ms))

function submit() {
  return write.run(async (signal) => {
    const value = cents(amount.value)
    const limit = cents(wallet.data.value.demoTopupMaxAmount)
    if (value === null || value <= 0n || (limit !== null && value > limit)) {
      throw new ApiError('TOPUP_AMOUNT', '请输入大于零且不超过单笔上限的金额，最多两位小数。')
    }
    const result = await topUp(attempt.for({ amount: amount.value, method: method.value }), signal)
    wallet.data.value = { ...wallet.data.value, balance: result.balanceAfter }
    wallet.reload()
    success.value = { amount: amount.value, balance: result.balanceAfter }
    await ledger.refreshFirst()
    await settle(1300)
    amount.value = ''
    await toggle(false)
  }, '模拟充值已到账。')
}
</script>

<template>
  <div class="finance-page">
    <header class="page-heading finance-heading" data-page-enter="shell">
      <div><h1>模拟钱包</h1><p>充值、支付寄养订单和查看退款记录。</p></div>
      <RouterLink v-if="orderId" class="button button-quiet" :to="{ name: 'customer-order', params: { id: orderId } }">返回预约详情</RouterLink>
    </header>
    <ReadState v-if="!wallet.data.value" :pending="wallet.pending.value" :error="wallet.error.value" @retry="wallet.reload" />
    <section v-else class="finance-balance finance-balance--hero" aria-label="模拟钱包余额" data-page-enter="body">
      <dl><div><dt class="finance-inline"><Wallet :size="17" aria-hidden="true" /> 可用余额</dt><dd><MoneyAmount :value="wallet.data.value.balance" /></dd></div></dl>
      <button v-if="wallet.data.value.demoTopupEnabled" ref="topupButton" type="button" class="button button-primary finance-inline"
        :aria-expanded="editing" @click="toggle(!editing)"><Plus :size="17" aria-hidden="true" /> 模拟充值</button>
    </section>
    <WriteState :error="(!editing && write.error.value) || (wallet.data.value && wallet.error.value)" :notice="write.notice.value" />
    <RechargeDialog v-if="wallet.data.value?.demoTopupEnabled" v-model:amount="amount" v-model:method="method" :open="editing"
      :balance="wallet.data.value.balance" :limit="wallet.data.value.demoTopupMaxAmount" :pending="write.pending.value"
      :error="write.error.value" :success="success" @submit="submit" @close="toggle(false)" />
    <section class="finance-section">
      <h2>钱包流水</h2>
      <FinanceFilters :draft="ledger.draft" :institutions="institutions.data.value || []" data-page-enter="shell" @change="ledger.change" @apply="ledger.apply" @reset="ledger.reset" />
      <WriteState :error="institutions.error.value" />
      <FinanceLedger :query="ledger" :time-zone="wallet.data.value?.timeZone" order-route="customer-order" />
    </section>
  </div>
</template>
