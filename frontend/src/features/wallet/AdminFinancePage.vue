<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { CircleDollarSign } from 'lucide-vue-next'
import { useRead, useWrite } from '@/shared/composables/request'
import { ApiError } from '@/shared/api/api-error'
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import FinanceFilters from './FinanceFilters.vue'
import FinanceLedger from './FinanceLedger.vue'
import { useFinanceLedger } from './useFinanceLedger'
import { getFinanceInstitutions, getPlatformLedger, getPlatformRevenue, getWithdrawalQueue, reviewWithdrawal, getCommissionRule, publishCommissionRule } from './api'

const props = defineProps({ withdrawals: Boolean })
const route = useRoute()
const ledger = useFinanceLedger(props.withdrawals ? getWithdrawalQueue : getPlatformLedger, { defaultStatus: props.withdrawals ? 'PENDING' : '' })
const institutions = useRead(() => null, (_, signal) => getFinanceInstitutions(signal))
const overview = useRead(ledger.filters, (filters, signal) => getPlatformRevenue(props.withdrawals ? {} : filters, signal), { keepDataOnReload: true })
const rule = useRead(() => props.withdrawals, (isQueue, signal) => isQueue ? null : getCommissionRule(signal))
const currentRule = reactive({ firstRate: '', secondRate: '', thirdRate: '', reason: '' })
const rateFields = [['firstRate', '前 ¥300'], ['secondRate', '¥300 至 ¥1,000 的部分'], ['thirdRate', '超过 ¥1,000 的部分']]
const ruleWrite = useWrite()
const reviewWrite = useWrite()
const selection = ref(null)
const note = ref('')
const statusOptions = computed(() => props.withdrawals ? { PENDING: '待审核', APPROVED: '已模拟到账', REJECTED: '已驳回' } : null)

watch(rule.data, (value) => {
  if (!value) return
  for (const [field] of rateFields) currentRule[field] = String(Math.round(Number(value[field]) * 10000) / 100)
  currentRule.reason = ''
})
watch(() => route.fullPath, () => { selection.value = null })

function choose(entry) {
  selection.value = entry
  note.value = ''
  reviewWrite.error.value = null
}
function review(decision) {
  return reviewWrite.run(async (signal) => {
    if (!note.value.trim()) throw new ApiError('REASON_REQUIRED', '请填写审核说明。')
    await reviewWithdrawal(selection.value.id, { decision, note: note.value.trim() }, signal)
    selection.value = null
    const page = ledger.visible.value?.page || 1
    if (page > 1 && ledger.visible.value?.items.length === 1 && ledger.filters.value.status === 'PENDING') {
      await ledger.refreshFirst()
    } else ledger.reload()
  }, decision === 'APPROVED' ? '已批准，提现标记为模拟到账。' : '已驳回并解冻机构余额。')
}
function publish() {
  return ruleWrite.run(async (signal) => {
    const rates = Object.fromEntries(rateFields.map(([field]) => [field, (Number(currentRule[field]) / 100).toFixed(4)]))
    if (!currentRule.reason.trim()) throw new ApiError('REASON_REQUIRED', '请填写发布原因。')
    await publishCommissionRule({ ...rates, version: rule.data.value.version, reason: currentRule.reason.trim() }, signal)
    rule.reload()
  }, '新版已发布，后续支付将使用新费率。')
}
</script>

<template>
  <div class="finance-page">
    <header class="finance-heading" data-page-enter="shell">
      <h1>{{ withdrawals ? '机构提现审核' : '平台收益' }}</h1>
      <p>{{ withdrawals ? '审核机构的模拟提现申请，查看冻结资金的处理结果。' : '查看已完结订单的平台抽成和机构到账。' }}</p>
    </header>
    <template v-if="!withdrawals">
      <ReadState v-if="!overview.data.value" :pending="overview.pending.value" :error="overview.error.value" @retry="overview.reload" />
      <section v-else class="finance-balance" aria-label="筛选范围内的模拟收益" data-page-enter="body">
        <dl>
          <div><dt class="finance-inline"><CircleDollarSign :size="17" aria-hidden="true" /> 平台抽成</dt><dd><MoneyAmount :value="overview.data.value.commissionAmount" tone="in" /></dd></div>
          <div><dt>机构到账</dt><dd><MoneyAmount :value="overview.data.value.institutionAmount" tone="in" /></dd></div>
          <div><dt>已结算订单</dt><dd>{{ overview.data.value.settlements }} 笔</dd></div>
        </dl>
      </section>
      <details class="finance-section">
        <summary>管理阶梯抽成规则<span v-if="rule.data.value"> · 版本 {{ rule.data.value.version }}</span></summary>
        <ReadState :pending="rule.pending.value" :error="rule.error.value" @retry="rule.reload">
          <form v-if="rule.data.value" class="finance-form" @submit.prevent="publish">
            <fieldset class="form-reset" :disabled="ruleWrite.pending.value">
              <legend>发布新版费率</legend>
              <p>按订单实收分段计算。新版用于发布后支付的订单。</p>
              <div class="finance-actions">
                <label v-for="[field, label] in rateFields" :key="field" class="form-field">{{ label }}（%）
                  <input v-model="currentRule[field]" type="number" min="0" max="100" step="0.01" required />
                </label>
              </div>
              <label class="form-field">发布原因<textarea v-model="currentRule.reason" maxlength="500" rows="2" required /></label>
              <button class="button button-primary" type="submit">发布费率</button>
            </fieldset>
          </form>
        </ReadState>
        <WriteState :error="ruleWrite.error.value" :notice="ruleWrite.notice.value" />
      </details>
    </template>
    <section class="finance-section">
      <h2>{{ withdrawals ? '提现申请' : '抽成流水' }}</h2>
      <FinanceFilters :draft="ledger.draft" :institutions="institutions.data.value || []" :status-options="statusOptions" data-page-enter="shell" @change="ledger.change" @apply="ledger.apply" @reset="ledger.reset" />
      <WriteState v-if="institutions.error.value || reviewWrite.notice.value" :error="institutions.error.value" :notice="reviewWrite.notice.value" />
      <FinanceLedger :query="ledger" :time-zone="overview.data.value?.timeZone" :withdrawals="withdrawals"
        :order-route="withdrawals ? '' : 'admin-order'" :empty="withdrawals ? '暂无符合条件的提现申请' : '暂无符合条件的抽成流水'">
        <template v-if="withdrawals" #action="{ entry }">
          <button v-if="entry.status === 'PENDING' && selection?.id !== entry.id" class="button button-quiet" type="button" @click="choose(entry)">审核提现</button>
          <form v-if="selection?.id === entry.id" class="finance-form" @submit.prevent="review('APPROVED')">
            <fieldset class="form-reset" :disabled="reviewWrite.pending.value">
              <label class="form-field">审核说明<textarea v-model="note" maxlength="500" rows="2" required /></label>
              <div class="finance-actions">
                <button class="button button-primary" type="submit">批准模拟到账</button>
                <button class="button button-quiet" type="button" @click="review('REJECTED')">驳回并解冻</button>
                <button class="button button-quiet" type="button" @click="selection = null">取消</button>
              </div>
              <WriteState :error="reviewWrite.error.value" />
            </fieldset>
          </form>
        </template>
      </FinanceLedger>
    </section>
  </div>
</template>
