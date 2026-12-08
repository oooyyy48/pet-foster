<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { ArrowUpRight, Wallet } from 'lucide-vue-next'
import { useRead, useWrite } from '@/shared/composables/request'
import { cents } from '@/shared/lib/money'
import { submission } from '@/shared/lib/submission'
import { ApiError } from '@/shared/api/api-error'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import FinanceFilters from './FinanceFilters.vue'
import FinanceLedger from './FinanceLedger.vue'
import { useFinanceLedger } from './useFinanceLedger'
import { getInstitutionBalance, getInstitutionLedger, submitWithdrawal } from './api'

const wallet = useRead(() => null, (_, signal) => getInstitutionBalance(signal), { keepDataOnReload: true })
const ledger = useFinanceLedger(getInstitutionLedger)
const write = useWrite()
const attempt = submission()
const amount = ref('')
const editing = ref(false)
const amountInput = ref(null)
const withdrawalButton = ref(null)
const hasBalance = computed(() => (cents(wallet.data.value?.availableBalance) ?? 0n) > 0n)
watch(amount, () => attempt.clear(), { flush: 'sync' })

async function toggle(value) {
  editing.value = value
  await nextTick()
  if (value) amountInput.value?.focus()
  else withdrawalButton.value?.focus()
}

function submit() {
  return write.run(async (signal) => {
    const value = cents(amount.value)
    if (value === null || value <= 0n || value > cents(wallet.data.value.availableBalance)) {
      throw new ApiError('AMOUNT_OUT_OF_RANGE', '请输入大于零且不超过可用余额的金额，最多两位小数。')
    }
    await submitWithdrawal(attempt.for({ amount: amount.value }), signal)
    amount.value = ''
    await toggle(false)
    wallet.reload()
    await ledger.refreshFirst()
  }, '提现申请已提交。对应金额已冻结，等待站长审核。')
}
</script>

<template>
  <div class="finance-page">
    <header class="finance-heading" data-page-enter="shell"><h1>机构钱包</h1><p>查看寄养订单结算、可用金额和模拟提现进度。</p></header>
    <ReadState v-if="!wallet.data.value" :pending="wallet.pending.value" :error="wallet.error.value" @retry="wallet.reload" />
    <section v-else class="finance-balance" aria-label="机构余额" data-page-enter="body">
      <dl>
        <div><dt class="finance-inline"><Wallet :size="17" aria-hidden="true" /> 可用余额</dt><dd><MoneyAmount :value="wallet.data.value.availableBalance" /></dd></div>
        <div><dt>提现冻结</dt><dd><MoneyAmount :value="wallet.data.value.frozenBalance" /></dd></div>
      </dl>
      <button ref="withdrawalButton" class="button button-primary finance-inline" type="button" :disabled="!hasBalance" :aria-expanded="editing" @click="toggle(!editing)">
        <ArrowUpRight :size="17" aria-hidden="true" /> 申请模拟提现
      </button>
    </section>
    <WriteState :error="write.error.value || (wallet.data.value && wallet.error.value)" :notice="write.notice.value" />
    <form v-if="editing && wallet.data.value" class="finance-form" @submit.prevent="submit">
      <fieldset class="form-reset" :disabled="write.pending.value">
        <legend>提现金额</legend>
        <p>申请后冻结对应余额，批准后模拟到账，驳回后解冻。</p>
        <label class="form-field">金额（元）<input ref="amountInput" v-model.trim="amount" required inputmode="decimal" maxlength="11" pattern="[0-9]+(\.[0-9]{1,2})?" /></label>
        <div class="finance-actions">
          <button class="button button-primary" type="submit">{{ write.pending.value ? '正在提交…' : '确认申请' }}</button>
          <button class="button button-quiet" type="button" @click="toggle(false)">取消</button>
        </div>
      </fieldset>
    </form>
    <section class="finance-section">
      <h2>钱包流水</h2>
      <FinanceFilters :draft="ledger.draft" data-page-enter="shell" @change="ledger.change" @apply="ledger.apply" @reset="ledger.reset" />
      <FinanceLedger :query="ledger" :time-zone="wallet.data.value?.timeZone" order-route="institution-order" />
    </section>
  </div>
</template>
