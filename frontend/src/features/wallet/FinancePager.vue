<script setup>
import { computed, ref, useId, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ChevronLeft, ChevronRight } from 'lucide-vue-next'
import './finance.css'

const props = defineProps({
  result: { type: Object, required: true },
  toPage: { type: Function, required: true },
})
const MAX_PAGE = 100000
const router = useRouter()
const id = useId()
const jumpValue = ref('')
const jumpInvalid = ref(false)

const current = computed(() => props.result.page)
const last = computed(() => Math.max(1, Math.min(MAX_PAGE, Math.ceil(props.result.total / props.result.pageSize))))
const items = computed(() => {
  const end = last.value
  const page = current.value
  const seeds = [1, end, page - 1, page, page + 1]
  if (page <= 3) seeds.push(2, 3, 4)
  if (page >= end - 2) seeds.push(end - 3, end - 2, end - 1)
  const numbers = [...new Set(seeds.filter((n) => n >= 1 && n <= end))].sort((a, b) => a - b)
  const out = []
  numbers.forEach((n, index) => {
    const gap = index ? n - numbers[index - 1] : 1
    if (gap === 2) out.push({ number: n - 1, key: n - 1 })
    else if (gap > 2) out.push({ gap: true, key: 'gap-' + n })
    out.push({ number: n, key: n })
  })
  return out
})

watch(current, () => {
  jumpValue.value = ''
  jumpInvalid.value = false
})

function jump() {
  const raw = jumpValue.value.trim()
  if (!/^\d+$/.test(raw) || Number(raw) < 1) {
    jumpInvalid.value = true
    return
  }
  jumpInvalid.value = false
  const target = Math.min(Number(raw), last.value)
  if (target === current.value) {
    jumpValue.value = ''
    return
  }
  router.push(props.toPage(target))
}
</script>

<template>
  <nav v-if="result.total > result.pageSize || result.page > 1" class="finance-pager" aria-label="分页">
    <p class="finance-pager-info">第 <strong>{{ current }}</strong> / {{ last }} 页</p>
    <div class="finance-pager-nav">
      <RouterLink aria-current-value="false" v-if="current > 1" class="finance-page-btn finance-page-step" rel="prev" :to="toPage(Math.min(current - 1, last))">
        <ChevronLeft :size="16" aria-hidden="true" /><span class="finance-page-label">上一页</span>
      </RouterLink>
      <ol class="finance-pager-pages">
        <template v-for="item in items" :key="item.key">
          <li v-if="item.gap" class="finance-page-gap" aria-hidden="true">…</li>
          <li v-else>
            <span v-if="item.number === current" class="finance-page-btn is-current" aria-current="page">{{ item.number }}</span>
            <RouterLink aria-current-value="false" v-else class="finance-page-btn" :to="toPage(item.number)" :aria-label="'第 ' + item.number + ' 页'">{{ item.number }}</RouterLink>
          </li>
        </template>
      </ol>
      <RouterLink aria-current-value="false" v-if="current < last" class="finance-page-btn finance-page-step" rel="next" :to="toPage(current + 1)">
        <span class="finance-page-label">下一页</span><ChevronRight :size="16" aria-hidden="true" />
      </RouterLink>
    </div>
    <form class="finance-jump" novalidate @submit.prevent="jump">
      <label :for="id + '-jump'">跳至</label>
      <input :id="id + '-jump'" v-model="jumpValue" class="finance-jump-input" type="text" inputmode="numeric" maxlength="6"
        autocomplete="off" :placeholder="String(current)" :aria-invalid="jumpInvalid" :aria-describedby="jumpInvalid ? id + '-jump-error' : undefined" />
      <span aria-hidden="true">页</span>
      <button type="submit" class="button button-quiet finance-jump-go">跳转</button>
      <span v-if="jumpInvalid" :id="id + '-jump-error'" class="finance-jump-error" role="alert">请输入有效页码</span>
    </form>
  </nav>
</template>
