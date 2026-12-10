<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, nextTick, onMounted, ref, useId } from 'vue'
import { BadgeCheck, CalendarCheck2, CircleAlert, DoorOpen, LogOut, Wallet, X } from 'lucide-vue-next'
import { cents } from '@/shared/lib/money'
import WriteState from '@/shared/ui/WriteState.vue'

const props = defineProps({
  kind: { type: String, required: true },
  order: { type: Object, required: true },
  allowed: { type: Array, required: true },
  walletData: { type: Object, default: null },
  busy: Boolean,
  error: { type: Object, default: null },
})

const reason = defineModel('reason', { type: String, default: '' })
const emit = defineEmits(['confirm', 'close'])

const dialog = ref()
const heading = ref()
const closing = ref(false)
const headingId = useId()

const meta = computed(() => ({
  'payments/wallet': {
    title: '确认钱包支付',
    subtitle: '模拟钱包扣款后订单立即生效',
    confirmLabel: '确认支付',
    tone: 'primary',
    icon: Wallet,
  },
  cancel: {
    title: '确认取消预约',
    subtitle: '取消后本次预约将关闭',
    confirmLabel: '确认取消预约',
    tone: 'danger',
    icon: CircleAlert,
  },
  accept: {
    title: '确认接单',
    subtitle: '接单后将通知客户在截止时间前完成支付',
    confirmLabel: '确认接单',
    tone: 'primary',
    icon: BadgeCheck,
  },
  reject: {
    title: '确认拒单',
    subtitle: '拒单后请写明原因，便于客户另行安排',
    confirmLabel: '确认拒单',
    tone: 'danger',
    icon: CircleAlert,
  },
  'check-in': {
    title: '确认登记入住',
    subtitle: '入住后可开始记录每日照护健康日报',
    confirmLabel: '确认登记入住',
    tone: 'primary',
    icon: DoorOpen,
  },
  'check-out': {
    title: '确认登记离店',
    subtitle: '提交后会结单并释放未使用的后续日期',
    confirmLabel: '确认登记离店',
    tone: 'primary',
    icon: LogOut,
  },
}[props.kind] || {
  title: '确认操作',
  subtitle: '',
  confirmLabel: '确认',
  tone: 'primary',
  icon: CalendarCheck2,
}))

const stillAllowed = computed(() => props.allowed.includes(props.kind))
const insufficient = computed(() => props.kind === 'payments/wallet'
  && props.walletData
  && cents(props.walletData.balance) !== null
  && cents(props.order.totalAmount) !== null
  && cents(props.walletData.balance) < cents(props.order.totalAmount))

const quickReasons = computed(() => {
  if (props.kind === 'cancel') return ['行程有变，暂不寄养', '日期或机构需重新选择', '已另行安排照护']
  if (props.kind === 'reject') return ['所选日期接待容量已满', '暂不具备该宠物的特殊照护条件', '门店营业时间有临时调整']
  return []
})

onMounted(() => {
  dialog.value.showModal()
  heading.value.focus({ preventScroll: true })
})

async function close() {
  if (props.busy || closing.value) return
  const modal = dialog.value
  closing.value = true
  await nextTick()
  await Promise.allSettled(modal.getAnimations().map((animation) => animation.finished))
  if (modal.open) modal.close()
  emit('close')
}

function chooseQuickReason(text) {
  if (!reason.value.trim()) reason.value = text
  else if (!reason.value.includes(text)) reason.value = reason.value.trimEnd() + '\n' + text
}

defineExpose({ close })
</script>

<template>
  <dialog ref="dialog" class="action-dialog" :class="{ 'is-closing': closing }" :aria-labelledby="headingId"
    @cancel.prevent="close">
    <header class="action-dialog-head">
      <div class="action-dialog-title">
        <span class="action-dialog-tone" :data-tone="meta.tone" aria-hidden="true">
          <component :is="meta.icon" :size="18" />
        </span>
        <div>
          <h2 :id="headingId" ref="heading" tabindex="-1">{{ meta.title }}</h2>
          <p v-if="meta.subtitle">{{ meta.subtitle }}</p>
        </div>
      </div>
      <button type="button" class="action-dialog-close" :disabled="busy || closing" aria-label="关闭" @click="close">
        <X :size="18" aria-hidden="true" />
      </button>
    </header>

    <form class="action-dialog-form" @submit.prevent="emit('confirm')">
      <fieldset class="form-reset action-dialog-body" :disabled="busy || closing" :inert="closing">
        <WriteState :error="error" />

        <p v-if="!stillAllowed && !busy && !closing" class="action-unavailable" role="status">
          原操作已不可用。查看最新状态后继续办理。已填写的原因仍保留在本页。
        </p>

        <div class="action-order-brief">
          <div>
            <span>预约对象</span>
            <strong>{{ order.petName || order.serviceName }}</strong>
          </div>
          <div>
            <span>寄养周期</span>
            <strong class="tabular">{{ order.checkIn }} 至 {{ order.checkOut }}（{{ order.nights }} 晚）</strong>
          </div>
        </div>

        <template v-if="kind === 'payments/wallet'">
          <div class="payment-confirm-box">
            <p class="payment-deduct">
              本次将从模拟钱包扣除 <MoneyAmount :value="order.totalAmount" tone="out" />。
            </p>
            <div v-if="walletData" class="payment-balance-row">
              <span>当前模拟钱包余额</span>
              <strong class="tabular"><MoneyAmount :value="walletData.balance" /></strong>
            </div>
            <p v-if="insufficient" class="payment-warn" role="status">
              余额不足，请先前往模拟钱包充值后再支付。
            </p>
          </div>
        </template>

        <p v-if="kind === 'check-out'" class="action-tip">
          确认宠物已经离店。提交后会结单并释放未使用的后续日期。
        </p>

        <template v-if="kind === 'cancel' || kind === 'reject'">
          <div v-if="quickReasons.length" class="quick-reasons">
            <span>常用原因</span>
            <div class="quick-reasons-list">
              <button v-for="item in quickReasons" :key="item" type="button" class="quick-reason-chip"
                @click="chooseQuickReason(item)">{{ item }}</button>
            </div>
          </div>
          <label class="form-field">
            <span>{{ kind === 'reject' ? '拒单原因' : '取消原因（选填）' }}</span>
            <textarea v-model="reason" rows="3" maxlength="1000" :required="kind === 'reject'"
              :placeholder="kind === 'reject' ? '请填写无法接单的具体原因…' : '可填写取消原因，方便机构了解情况…'" />
          </label>
        </template>

        <footer class="action-dialog-actions">
          <button type="button" class="button button-quiet" :disabled="busy || closing" @click="close">返回</button>
          <button type="submit" class="button"
            :class="meta.tone === 'danger' ? 'button-danger' : 'button-primary'"
            :disabled="!stillAllowed || busy || closing">
            {{ busy ? '正在处理…' : meta.confirmLabel }}
          </button>
        </footer>
      </fieldset>
    </form>
  </dialog>
</template>

<style scoped>
.tabular { font-variant-numeric: tabular-nums; }

.action-dialog {
  position: fixed;
  width: min(32rem, calc(100% - 2rem));
  max-height: min(44rem, calc(100dvh - 2rem));
  padding: 0;
  margin: auto;
  border: 1px solid var(--line);
  border-radius: 16px;
  background: var(--surface);
  color: var(--ink);
  box-shadow: 0 24px 56px -22px rgb(41 44 35 / .45);
  overflow: hidden;
}
.action-dialog[open] {
  display: flex;
  flex-direction: column;
  animation: action-dialog-in 220ms cubic-bezier(.16, 1, .3, 1) both;
}
.action-dialog[open]::backdrop {
  background: rgb(28 34 25 / .46);
  animation: action-backdrop-in 180ms ease-out both;
}
.action-dialog[open].is-closing {
  animation: action-dialog-out 140ms ease-in both;
}
.action-dialog[open].is-closing::backdrop {
  animation: action-backdrop-in 140ms ease-in reverse both;
}

.action-dialog-head {
  display: flex;
  align-items: start;
  justify-content: space-between;
  gap: .75rem;
  padding: 1rem 1.2rem;
  border-bottom: 1px solid var(--line);
}
.action-dialog-title {
  display: flex;
  align-items: center;
  gap: .75rem;
  min-width: 0;
}
.action-dialog-title h2 { font-size: 1.12rem; margin: 0; }
.action-dialog-title h2:focus { outline: none; }
.action-dialog-title p { margin-top: .15rem; font-size: .85rem; color: var(--muted); }
.action-dialog-tone {
  display: grid;
  place-items: center;
  flex: none;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: var(--accent-soft);
  color: var(--accent);
}
.action-dialog-tone[data-tone="danger"] {
  background: var(--error-soft);
  color: var(--error);
}
.action-dialog-close {
  display: grid;
  place-items: center;
  flex: none;
  width: 36px;
  height: 36px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
}
.action-dialog-close:hover:not(:disabled) {
  background: var(--tint);
  color: var(--ink);
}

.action-dialog-form {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: auto;
}
.action-dialog-body {
  display: grid;
  gap: .9rem;
  padding: 1.1rem 1.2rem 0;
}
.action-unavailable {
  padding: .75rem .9rem;
  border-radius: 10px;
  background: #fbeed6;
  color: #71420d;
  font-size: .88rem;
}
.action-order-brief {
  display: grid;
  gap: .45rem;
  padding: .85rem 1rem;
  border-radius: 12px;
  background: var(--paper);
  border: 1px solid rgb(217 207 193 / .8);
}
.action-order-brief > div {
  display: flex;
  justify-content: space-between;
  gap: .75rem;
  font-size: .88rem;
}
.action-order-brief span { color: var(--muted); }
.action-order-brief strong { color: var(--ink); font-weight: 650; text-align: right; }

.payment-confirm-box {
  display: grid;
  gap: .55rem;
  padding: .85rem 1rem;
  border-radius: 12px;
  background: var(--accent-soft);
  border: 1px solid rgb(56 81 57 / .22);
}
.payment-deduct {
  color: var(--ink);
  font-size: .95rem;
  font-weight: 600;
}
.payment-balance-row {
  display: flex;
  justify-content: space-between;
  gap: .75rem;
  font-size: .86rem;
  color: var(--muted);
}
.payment-warn {
  padding: .45rem .65rem;
  border-radius: 8px;
  background: var(--error-soft);
  color: var(--error);
  font-size: .84rem;
  font-weight: 600;
}
.action-tip {
  padding: .8rem .95rem;
  border-radius: 10px;
  background: var(--paper);
  color: var(--ink);
  font-size: .9rem;
}

.quick-reasons { display: grid; gap: .4rem; }
.quick-reasons > span { font-size: .82rem; font-weight: 650; color: var(--muted); }
.quick-reasons-list { display: flex; flex-wrap: wrap; gap: .38rem; }
.quick-reason-chip {
  padding: .25rem .6rem;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: var(--paper);
  color: var(--ink);
  font: inherit;
  font-size: .8rem;
  cursor: pointer;
  transition: border-color .15s ease, background-color .15s ease, color .15s ease;
}
.quick-reason-chip:hover {
  border-color: var(--accent);
  background: var(--accent-soft);
  color: var(--accent);
}

.action-dialog-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: .6rem;
  margin: .35rem -1.2rem 0;
  padding: .85rem 1.2rem;
  border-top: 1px solid var(--line);
  background: var(--paper);
}
.button-danger { background: var(--error); color: #fff; }
.button-danger:hover:not(:disabled) { background: #76251d; }

@keyframes action-dialog-in { from { opacity: 0; transform: translateY(10px) scale(.98); } }
@keyframes action-dialog-out { to { opacity: 0; transform: translateY(6px) scale(.99); } }
@keyframes action-backdrop-in { from { opacity: 0; } }
@media (prefers-reduced-motion: reduce) {
  .action-dialog[open], .action-dialog[open]::backdrop, .action-dialog[open].is-closing,
  .action-dialog[open].is-closing::backdrop { animation: none; }
}
</style>
