<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { ArrowUpRight, ChartNoAxesCombined, CircleHelp, LockKeyhole, RefreshCw, RotateCcw, Search, Wallet, X } from 'lucide-vue-next'
import { useRead, useWrite } from '@/shared/composables/request'
import { cents } from '@/shared/lib/money'
import { submission } from '@/shared/lib/submission'
import { ApiError } from '@/shared/api/api-error'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import AccountLines from './AccountLines.vue'
import './institution-books.css'
import './institution-wallet.css'
import FinanceLedger from './FinanceLedger.vue'
import { useFinanceLedger } from './useFinanceLedger'
import { getInstitutionBalance, getInstitutionLedger, getInstitutionWithdrawals, submitWithdrawal } from './api'

const wallet = useRead(() => null, (_, signal) => getInstitutionBalance(signal), { keepDataOnReload: true })
const ledger = useFinanceLedger(({ view, ...params }, signal) => view === 'withdrawals'
  ? getInstitutionWithdrawals(params, signal)
  : getInstitutionLedger(params, signal), { institutionWallet: true })
const withdrawals = computed(() => ledger.filters.value.view === 'withdrawals')
const filtered = computed(() => {
  const { from, to, orderNo } = ledger.filters.value
  return Boolean(from || to || orderNo)
})
const balance = wallet.data
const records = ledger.visible
const busy = computed(() => ledger.pending.value || wallet.pending.value)
const dateError = computed(() => ledger.draft.from && ledger.draft.to && ledger.draft.from > ledger.draft.to)

function refresh() {
  wallet.reload()
  ledger.reload()
}
function viewLink(view) {
  return ledger.toPage(1, { ...ledger.filters.value, view, orderNo: '' })
}

const write = useWrite()
const attempt = submission()
const amount = ref('')
const editing = ref(false)
const amountInput = ref(null)
const withdrawalButton = ref(null)
const available = computed(() => cents(balance.value?.availableBalance) ?? 0n)
const hasBalance = computed(() => available.value > 0n)
const limit = 9999999999n // Money.MAX in cents
const invalidAmount = computed(() => {
  const value = cents(amount.value)
  return value === null || value <= 0n || value > available.value || value > limit
})
const amountHint = computed(() => available.value > limit
  ? '单次提现金额须大于零且不超过 99,999,999.99 元，最多两位小数。'
  : '请输入大于零且不超过可用余额的金额，最多两位小数。')
watch(amount, () => {
  attempt.clear()
  write.error.value = null
}, { flush: 'sync' })

async function toggle(value) {
  if (write.pending.value && value) return
  editing.value = value
  write.error.value = null
  write.notice.value = ''
  await nextTick()
  if (value) amountInput.value?.focus()
  else withdrawalButton.value?.focus()
}

function submit() {
  return write.run(async (signal) => {
    if (invalidAmount.value) {
      throw new ApiError('AMOUNT_OUT_OF_RANGE', amountHint.value)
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
  <div class="books finance-page institution-wallet">
    <header class="book-heading" data-page-enter="shell">
      <div><h1>机构钱包</h1><p class="book-meta">寄养订单结算与模拟提现</p></div>
      <RouterLink class="button button-quiet" :to="{ name: 'institution-reports' }">
        <ChartNoAxesCombined :size="17" />订单报表
      </RouterLink>
    </header>
    <ReadState v-if="!balance" :pending="wallet.pending.value" :error="wallet.error.value" @retry="wallet.reload" />
    <section v-else class="book-feature wallet-overview" aria-label="机构余额" data-page-enter="body">
      <AccountLines />
      <dl>
        <div>
          <dt><Wallet :size="18" />可用余额 · {{ balance.currency }}</dt>
          <dd><MoneyAmount :value="balance.availableBalance" /></dd>
        </div>
        <div>
          <dt><LockKeyhole :size="16" />提现冻结</dt>
          <dd><MoneyAmount :value="balance.frozenBalance" /></dd>
        </div>
      </dl>
      <div class="wallet-cta">
        <button ref="withdrawalButton" class="button button-primary" type="button"
          :disabled="!hasBalance || wallet.pending.value || !!wallet.error.value || write.pending.value"
          :aria-expanded="editing" aria-controls="withdraw-form" @click="toggle(!editing)">
          <ArrowUpRight :size="18" />申请模拟提现
        </button>
        <p v-if="!hasBalance">订单结算到账后可提现</p>
      </div>
    </section>
    <div v-if="balance && wallet.error.value" class="book-feedback" role="alert">
      余额更新失败，当前显示上次的余额。
      <button type="button" class="button button-quiet" @click="wallet.reload">重试</button>
    </div>
    <WriteState :notice="write.notice.value" />
    <Transition name="withdraw">
      <form v-if="editing && balance" id="withdraw-form" class="book-panel wallet-form" novalidate
        @submit.prevent="submit" @keydown.esc="!write.pending.value && toggle(false)">
        <div class="book-heading">
          <h2>提现金额</h2>
          <button type="button" class="wallet-cancel" aria-label="关闭提现表单" :disabled="write.pending.value" @click="toggle(false)"><X :size="18" /></button>
        </div>
        <p class="book-meta"><CircleHelp :size="15" />申请后冻结对应余额，批准后模拟到账，驳回后解冻。</p>
        <div class="book-actions">
          <div class="wallet-input">
            <span>¥</span>
            <input ref="amountInput" v-model.trim="amount" aria-label="金额（元）" placeholder="请输入提现金额" required inputmode="decimal"
              maxlength="11" :disabled="write.pending.value" :aria-invalid="!!amount && invalidAmount" />
            <button type="button" :disabled="write.pending.value" @click="amount = available > limit ? '99999999.99' : balance.availableBalance">
              {{ available > limit ? '单次上限' : '全部提现' }}
            </button>
          </div>
          <button class="button button-primary" type="submit" :disabled="write.pending.value || wallet.pending.value || !!wallet.error.value">
            {{ write.pending.value ? '正在提交…' : '确认申请' }}
          </button>
          <button class="button button-quiet" type="button" :disabled="write.pending.value" @click="toggle(false)">取消</button>
        </div>
        <WriteState v-if="write.error.value" :error="write.error.value" />
        <p v-else-if="amount && invalidAmount" class="field-error" role="status">{{ amountHint }}</p>
      </form>
    </Transition>
    <section class="book-panel wallet-history" aria-label="交易记录">
      <FinanceLedger :query="ledger" :time-zone="balance?.timeZone" order-route="institution-order" :withdrawals="withdrawals">
        <template #toolbar>
          <div class="wallet-toolbar" data-page-enter="shell">
            <div class="book-heading">
              <nav aria-label="记录类型">
                <RouterLink :to="viewLink('')" :aria-current="!withdrawals ? 'page' : null" aria-current-value="false">钱包流水</RouterLink>
                <RouterLink :to="viewLink('withdrawals')" :aria-current="withdrawals ? 'page' : null" aria-current-value="false">提现记录</RouterLink>
              </nav>
              <div class="book-actions">
                <span v-if="records" class="book-meta" role="status">共 {{ records.total }} 条</span>
                <button type="button" class="button button-quiet" :disabled="busy" @click="refresh">
                  <RefreshCw :size="15" :class="{ rotating: busy }" />刷新
                </button>
              </div>
            </div>
            <form class="book-filters" role="search" @submit.prevent="!dateError && ledger.apply()">
              <div v-if="!withdrawals" class="book-search">
                <Search :size="16" />
                <input v-model.trim="ledger.draft.orderNo" type="search" aria-label="搜索订单号" placeholder="搜索订单号" maxlength="64" />
                <button v-if="ledger.draft.orderNo" type="button" aria-label="清空订单号" @click="ledger.change('orderNo', ''); !dateError && ledger.apply()"><X :size="15" /></button>
              </div>
              <div class="book-range">
                <input v-model="ledger.draft.from" type="date" aria-label="开始日期" min="1000-01-01" max="9998-12-31" />
                <span>至</span>
                <input v-model="ledger.draft.to" type="date" aria-label="结束日期" min="1000-01-01" max="9998-12-31" />
              </div>
              <div class="book-actions">
                <button type="submit" class="button button-primary"><Search :size="15" />筛选</button>
                <button type="button" class="button button-quiet" @click="ledger.reset"><RotateCcw :size="15" />重置</button>
              </div>
              <p v-if="dateError" class="field-error" role="alert">结束日期不能早于开始日期。</p>
            </form>
            <p v-if="records && ledger.error.value" class="book-feedback">暂显示上次成功读取的记录。</p>
          </div>
        </template>
        <template #empty>
          <div class="book-empty">
            <Wallet :size="28" />
            <strong>{{ filtered ? '没有符合条件的记录' : withdrawals ? '暂无提现记录' : '暂无钱包流水' }}</strong>
            <p>{{ filtered ? '请调整日期或清除筛选条件。' : withdrawals ? '提交申请后，可在这里查看审核进度。' : '订单结算和模拟提现后，交易会显示在这里。' }}</p>
            <button v-if="filtered" type="button" class="button button-quiet" @click="ledger.reset">清除筛选</button>
          </div>
        </template>
      </FinanceLedger>
    </section>
  </div>
</template>
