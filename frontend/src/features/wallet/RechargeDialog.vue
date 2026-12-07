<script setup>
import { computed, nextTick, onBeforeUnmount, ref, useId, watch } from 'vue'
import { Check, ShieldCheck, Wallet, X } from 'lucide-vue-next'
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { cents } from '@/shared/lib/money'
import { topupMethods } from './presentation'
import './finance.css'

const props = defineProps({
  open: Boolean,
  amount: { type: String, default: '' },
  method: { type: String, required: true },
  balance: { type: String, default: null },
  limit: { type: String, default: null },
  pending: Boolean,
  error: { type: Object, default: null },
  success: { type: Object, default: null },
})
const emit = defineEmits(['update:amount', 'update:method', 'submit', 'close'])

const id = useId()
const panel = ref(null)
const amountInput = ref(null)
const presets = [50, 100, 200, 500, 1000, 2000]

const fromCents = (value) => `${value / 100n}.${String(value % 100n).padStart(2, '0')}`
const limitCents = computed(() => (props.limit == null ? null : cents(String(props.limit))))
const value = computed(() => cents(props.amount))
const typing = computed(() => /\.$/.test(props.amount))
const errorText = computed(() => {
  if (props.amount === '' || typing.value) return ''
  if (value.value === null) return '请输入金额，最多两位小数'
  if (value.value <= 0n) return '充值金额需大于 0'
  if (limitCents.value !== null && value.value > limitCents.value) return '超过单笔充值上限'
  return ''
})
const canSubmit = computed(() => value.value !== null && value.value > 0n && !errorText.value && !props.pending)
const quickAmounts = computed(() => presets.filter((n) => limitCents.value === null || BigInt(n) * 100n <= limitCents.value))
const balanceAfter = computed(() => {
  const current = cents(String(props.balance ?? ''))
  return canSubmit.value && current !== null ? fromCents(current + value.value) : null
})
const isPreset = (n) => value.value !== null && value.value === BigInt(n) * 100n

function onInput(event) {
  const [whole, ...rest] = event.target.value.replace(/[^\d.]/g, '').split('.')
  const next = rest.length ? whole + '.' + rest.join('').slice(0, 2) : whole
  event.target.value = next
  emit('update:amount', next)
}

function onKeydown(event) {
  if (event.key === 'Escape') {
    event.stopPropagation()
    if (!props.pending) emit('close')
    return
  }
  if (event.key !== 'Tab' || !panel.value) return
  const nodes = [...panel.value.querySelectorAll('button, input, a[href]')].filter((node) => !node.disabled && node.offsetParent !== null)
  if (!nodes.length) return
  const first = nodes[0]
  const last = nodes[nodes.length - 1]
  if (event.shiftKey && document.activeElement === first) {
    event.preventDefault()
    last.focus()
  } else if (!event.shiftKey && document.activeElement === last) {
    event.preventDefault()
    first.focus()
  }
}

let restore = null
function lock(on) {
  const body = document.body
  if (on && !restore) {
    const gutter = window.innerWidth - document.documentElement.clientWidth
    restore = { overflow: body.style.overflow, paddingRight: body.style.paddingRight }
    body.style.overflow = 'hidden'
    if (gutter > 0) body.style.paddingRight = gutter + 'px'
  } else if (!on && restore) {
    body.style.overflow = restore.overflow
    body.style.paddingRight = restore.paddingRight
    restore = null
  }
}
watch(() => props.open, async (open) => {
  lock(open)
  if (open) {
    await nextTick()
    amountInput.value?.focus({ preventScroll: true })
  }
}, { immediate: true })
onBeforeUnmount(() => lock(false))
</script>

<template>
  <Teleport to="body">
    <Transition name="recharge" appear :duration="{ enter: 920, leave: 320 }">
      <div v-if="open" class="recharge-backdrop" @pointerdown.self="!pending && emit('close')" @keydown="onKeydown">
        <section ref="panel" class="recharge-panel" role="dialog" aria-modal="true" :aria-labelledby="id + '-title'">
          <header class="recharge-head recharge-stagger" style="--i: 0">
            <span class="recharge-badge"><Wallet :size="22" aria-hidden="true" /></span>
            <div>
              <h2 :id="id + '-title'">模拟充值</h2>
              <p><ShieldCheck :size="14" aria-hidden="true" /> 演示环境，不产生真实扣款</p>
            </div>
            <button type="button" class="recharge-close" aria-label="关闭充值面板" :disabled="pending" @click="emit('close')">
              <X :size="18" aria-hidden="true" />
            </button>
          </header>

          <form class="recharge-body" @submit.prevent="canSubmit && emit('submit')">
            <fieldset class="form-reset recharge-fields" :disabled="pending">
              <legend class="recharge-sr">模拟充值</legend>
              <div class="recharge-balance recharge-stagger" style="--i: 1">
                <span>当前余额</span><MoneyAmount :value="balance" />
              </div>

              <div class="recharge-field recharge-stagger" style="--i: 2">
                <label :for="id + '-amount'">充值金额（元）</label>
                <div class="recharge-amount" :class="{ 'is-invalid': errorText }">
                  <span class="recharge-yen" aria-hidden="true">¥</span>
                  <input :id="id + '-amount'" ref="amountInput" class="recharge-input" :value="amount" required inputmode="decimal"
                    maxlength="11" pattern="[0-9]+(\.[0-9]{1,2})?" autocomplete="off" placeholder="0.00"
                    :aria-invalid="!!errorText" :aria-describedby="id + '-hint'" @input="onInput" />
                </div>
                <p :id="id + '-hint'" class="recharge-hint" :class="{ 'is-error': errorText }" aria-live="polite">
                  <template v-if="errorText">{{ errorText }}</template>
                  <template v-else-if="limit != null">单笔上限 <MoneyAmount :value="limit" /></template>
                </p>
                <div v-if="quickAmounts.length" class="recharge-chips" role="group" aria-label="快捷金额">
                  <button v-for="n in quickAmounts" :key="n" type="button" class="recharge-chip" :aria-pressed="isPreset(n)"
                    @click="emit('update:amount', String(n))">¥{{ n }}</button>
                </div>
              </div>

              <fieldset class="form-reset recharge-methods recharge-stagger" style="--i: 3">
                <legend>充值方式</legend>
                <div class="recharge-method-grid">
                  <label v-for="option in topupMethods" :key="option.value" class="recharge-method"
                    :class="{ 'is-selected': option.value === method }">
                    <input type="radio" name="topup-method" :value="option.value" :checked="option.value === method"
                      @change="emit('update:method', option.value)" />
                    <span class="recharge-method-icon"><component :is="option.icon" :size="20" aria-hidden="true" /></span>
                    <span class="recharge-method-text"><strong>{{ option.label }}</strong><small>{{ option.hint }}</small></span>
                    <span class="recharge-method-check" aria-hidden="true"><Check :size="14" /></span>
                  </label>
                </div>
              </fieldset>
            </fieldset>

            <WriteState :error="error" />

            <footer class="recharge-foot recharge-stagger" style="--i: 4">
              <dl class="recharge-summary">
                <div><dt>充值后余额</dt>
                  <dd><MoneyAmount v-if="balanceAfter" :value="balanceAfter" tone="in" /><span v-else class="recharge-placeholder">—</span></dd>
                </div>
              </dl>
              <div class="recharge-buttons">
                <button class="button button-quiet" type="button" :disabled="pending" @click="emit('close')">取消</button>
                <button class="button button-primary recharge-submit" type="submit" :disabled="!canSubmit">
                  {{ pending ? '正在充值…' : '确认模拟充值' }}
                </button>
              </div>
            </footer>
          </form>

          <Transition name="recharge-done">
            <div v-if="success" class="recharge-success" role="status">
              <svg class="recharge-tick" viewBox="0 0 52 52" aria-hidden="true">
                <circle class="recharge-tick-ring" cx="26" cy="26" r="23" fill="none" />
                <path class="recharge-tick-mark" d="M15 27.5l8 8 15-17" fill="none" />
              </svg>
              <h3>充值成功</h3>
              <MoneyAmount class="recharge-success-amount" :value="success.amount" tone="in" signed />
              <p>当前余额 <MoneyAmount :value="success.balance" /></p>
            </div>
          </Transition>
        </section>
      </div>
    </Transition>
  </Teleport>
</template>
