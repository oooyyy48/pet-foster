<script setup>
import { MessageCircle, Star } from 'lucide-vue-next'
import { formatTime } from '@/shared/lib/fields'

defineProps({ review: { type: Object, required: true } })
</script>

<template>
  <div class="feedback">
    <div class="feedback-meta">
      <span class="score" role="img" :aria-label="review.stars + ' 星'">
        <Star v-for="n in 5" :key="n" :size="18" :stroke-width="1.6" :class="{ gold: n <= review.stars }" aria-hidden="true" />
      </span>
      <time :datetime="review.createdAt">{{ formatTime(review.createdAt, 'Asia/Shanghai') }}</time>
    </div>
    <p class="preserve-lines">{{ review.content }}</p>
    <div v-if="review.reply" class="reply">
      <div class="feedback-meta">
        <strong><MessageCircle :size="16" aria-hidden="true" />机构回复</strong>
        <time v-if="review.repliedAt" :datetime="review.repliedAt">{{ formatTime(review.repliedAt, 'Asia/Shanghai') }}</time>
      </div>
      <p class="preserve-lines">{{ review.reply }}</p>
    </div>
    <p v-if="review.status === 'HIDDEN'" class="hidden-note">
      该评价已被平台下架<span v-if="review.hiddenReason">：{{ review.hiddenReason }}</span>
    </p>
  </div>
</template>

<style scoped>
.feedback { display: grid; gap: .65rem; overflow-wrap: anywhere; }
.feedback-meta, .score, strong { display: flex; align-items: center; }
.feedback-meta { flex-wrap: wrap; gap: .25rem .9rem; }
.score { gap: .16rem; color: #bbb5a6; }
.gold { color: #db8f1e; fill: #ffb337; }
time { color: #706e62; font-size: .8rem; font-variant-numeric: tabular-nums; }
.feedback p { color: var(--ink); line-height: 1.8; }
.reply { background: #f1f4eb; border-radius: 12px; padding: .9rem 1.1rem; margin-top: .2rem; }
.reply strong { gap: .4rem; color: var(--accent); font-size: .9rem; }
.reply p { margin-top: .3rem; font-size: .94rem; }
.feedback .hidden-note { color: var(--error); font-size: .9rem; }
</style>
