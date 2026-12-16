<script setup>
import { computed } from 'vue'
import { formatMoney } from '@/shared/lib/money'

const props = defineProps({
  value: { type: [String, Number], default: null },
  tone: { type: String, default: 'neutral' },
  signed: Boolean,
})
const display = computed(() => formatMoney(props.value, props.signed ? props.tone : 'neutral'))
</script>

<template>
  <span class="money-amount" :class="'money-' + tone">{{ display }}</span>
</template>

<style>
.money-amount {
  font-family: var(--font-numeric, inherit);
  font-variant-numeric: tabular-nums;
  letter-spacing: normal;
  white-space: nowrap;
}
.money-in { color: #226447; }
.money-out { color: #a33138; }
</style>
