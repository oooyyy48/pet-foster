<script setup>
import { ref } from 'vue'
import { Send, Star } from 'lucide-vue-next'
import { useWrite } from '@/shared/composables/request'
import WriteState from '@/shared/ui/WriteState.vue'
import { createReview } from './api'

const props = defineProps({ orderId: { type: String, required: true } })
const emit = defineEmits(['published', 'refresh'])
const labels = ['很不满意', '不太满意', '一般', '满意', '非常满意']
const stars = ref(5)
const preview = ref(0)
const content = ref('')
const { run, pending, error } = useWrite()
defineExpose({ pending })

async function submit() {
  const text = content.value.trim()
  if (!text) return
  const review = await run(signal => createReview(props.orderId, { stars: stars.value, content: text }, signal))
  if (review) emit('published', review)
}
</script>

<template>
  <form class="composer" @submit.prevent="submit">
    <fieldset :disabled="pending">
      <legend>整体评分</legend>
      <div class="rating">
        <label v-for="n in 5" :key="n" @pointerenter="preview = n" @pointerleave="preview = 0">
          <input v-model="stars" type="radio" name="stars" :value="n" :aria-label="n + ' 星，' + labels[n - 1]"
            @keydown="preview = 0" @change="preview = 0" />
          <Star :size="31" :stroke-width="1.6" :class="{ filled: n <= (preview || stars) }" aria-hidden="true" />
        </label>
        <strong>{{ labels[(preview || stars) - 1] }}</strong>
      </div>
      <label class="text-label">
        <span>评价内容</span>
        <textarea v-model="content" required rows="5" maxlength="2000" aria-label="评价内容"
          placeholder="宠物适应得怎么样？可以聊聊寄养环境、日常照护和沟通体验。" />
      </label>
      <div class="hint"><span>评价将公开展示，请勿填写个人隐私。</span><span>{{ content.length }} / 2000</span></div>
      <WriteState :error="error" />
      <footer>
        <button v-if="error?.status === 409" type="button" class="button button-quiet" @click="emit('refresh')">刷新评价</button>
        <button type="submit" class="button button-primary" :disabled="pending || !content.trim()">
          <Send :size="16" aria-hidden="true" />{{ pending ? '发布中…' : '发布评价' }}
        </button>
      </footer>
    </fieldset>
  </form>
</template>

<style scoped>
.composer fieldset { min-width: 0; margin: 0; padding: 0; border: 0; }
legend, .text-label span { padding: 0; font-size: .94rem; font-weight: 700; }
.rating, .rating label, footer, .hint { display: flex; align-items: center; }
.rating { flex-wrap: wrap; margin: .3rem 0 1.2rem; width: fit-content; }
.rating label { position: relative; justify-content: center; width: clamp(36px, 11vw, 46px); height: 46px; cursor: pointer; }
.rating input { position: absolute; inset: 0; width: 100%; height: 100%; margin: 0; opacity: 0; cursor: pointer; }
.rating svg { pointer-events: none; color: #b0ada1; transition: color .16s, transform .22s ease-out, fill .16s; fill: transparent; }
.rating .filled { color: #dc8b14; fill: #ffba40; }
.rating input:focus-visible + svg { outline: 2px solid var(--accent); outline-offset: 4px; border-radius: 4px; }
.rating label:active svg { transform: scale(.93); }
@media (hover: hover) { .rating label:hover svg { transform: translateY(-2px) scale(1.13); } }
.rating strong { margin-left: .6rem; color: #875317; font-size: .9rem; }
.text-label { display: grid; gap: .55rem; }
.text-label textarea { line-height: 1.75; border-radius: 12px; padding: .85rem 1rem; background: #fff; }
.hint { align-items: start; justify-content: space-between; gap: .5rem; margin: .45rem 0 1rem; color: var(--muted); font-size: .79rem; }
.hint span:last-child { white-space: nowrap; font-variant-numeric: tabular-nums; }
footer { justify-content: flex-end; flex-wrap: wrap; gap: .6rem; margin-top: 1.1rem; }
footer .button { gap: .45rem; padding-inline: 1.4rem; }
footer .button:disabled { cursor: not-allowed; }
@media (max-width: 540px) { footer .button { width: 100%; } }
</style>
