<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { Plus, Wallet } from 'lucide-vue-next'
import FinanceLedger from './FinanceLedger.vue'
import FinanceFilters from './FinanceFilters.vue'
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
const amountInput = ref(null)
const topupButton = ref(null)
const wallet = useRead(() => null, (_, signal) => getBalance(signal), { keepDataOnReload: true })
const institutions = useRead(() => null, (_, signal) => getTopupInstitutions(signal))
const ledger = useFinanceLedger(getLedger)
const method = ref(topupMethods[0].value)
const amount = ref('')
const write = useWrite()
const attempt = submission()
watch([amount, method], () => attempt.clear(), { flush: 'sync' })

async function toggle(value) {
  editing.value = value
  await nextTick()
  if (value) amountInput.value?.focus()
  else topupButton.value?.focus()
}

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
    amount.value = ''
    await toggle(false)
    await ledger.refreshFirst()
  }, '模拟充值已到账。')
}
</script>

<template>
  <div class="finance-page">
    <header class="page-heading finance-heading">
      <div><h1>模拟钱包</h1><p>充值、支付寄养订单和查看退款记录。</p></div>
      <RouterLink v-if="orderId" class="button button-quiet" :to="{ name: 'customer-order', params: { id: orderId } }">返回预约详情</RouterLink>
    </header>
    <ReadState v-if="!wallet.data.value" :pending="wallet.pending.value" :error="wallet.error.value" @retry="wallet.reload" />
    <section v-else class="finance-balance" aria-label="模拟钱包余额">
      <dl><div><dt class="finance-inline"><Wallet :size="17" aria-hidden="true" /> 可用余额</dt><dd><MoneyAmount :value="wallet.data.value.balance" /></dd></div></dl>
      <button v-if="wallet.data.value.demoTopupEnabled" ref="topupButton" type="button" class="button button-primary finance-inline"
        :aria-expanded="editing" @click="toggle(!editing)"><Plus :size="17" aria-hidden="true" /> 模拟充值</button>
    </section>
    <WriteState :error="write.error.value || (wallet.data.value && wallet.error.value)" :notice="write.notice.value" />
    <form v-if="editing && wallet.data.value?.demoTopupEnabled" class="finance-form" @submit.prevent="submit">
      <fieldset class="form-reset" :disabled="write.pending.value">
        <legend>模拟充值</legend>
        <label class="form-field">充值金额（元）<input ref="amountInput" v-model.trim="amount" required inputmode="decimal"
          maxlength="11" pattern="[0-9]+(\.[0-9]{1,2})?" aria-describedby="topup-limit" /></label>
        <p id="topup-limit" class="finance-meta">单笔上限 <MoneyAmount :value="wallet.data.value.demoTopupMaxAmount" /></p>
        <fieldset class="form-reset">
          <legend>充值方式</legend>
          <div class="finance-methods">
            <label v-for="option in topupMethods" :key="option.value" class="finance-method">
              <input v-model="method" type="radio" name="topup-method" :value="option.value" />
              <component :is="option.icon" :size="17" aria-hidden="true" />{{ option.label }}
            </label>
          </div>
        </fieldset>
        <div class="finance-actions">
          <button class="button button-primary" type="submit">{{ write.pending.value ? '正在充值…' : '确认模拟充值' }}</button>
          <button class="button button-quiet" type="button" @click="toggle(false)">取消</button>
        </div>
      </fieldset>
    </form>
    <section class="finance-section">
      <h2>钱包流水</h2>
      <FinanceFilters :draft="ledger.draft" :institutions="institutions.data.value || []" @change="ledger.change" @apply="ledger.apply" @reset="ledger.reset" />
      <WriteState :error="institutions.error.value" />
      <FinanceLedger :query="ledger" :time-zone="wallet.data.value?.timeZone" order-route="customer-order" />
    </section>
  </div>
</template>
