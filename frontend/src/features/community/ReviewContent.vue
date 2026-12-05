<script setup>
import { formatTime } from '@/shared/lib/fields'
defineProps({ review: { type: Object, required: true } })
</script>
<template>
  <div>
    <div class="page-heading">
      <strong>{{ review.nickname || '宠物主人' }} · {{ review.stars }} / 5 分</strong>
      <time :datetime="review.createdAt">{{ formatTime(review.createdAt, 'Asia/Shanghai') }}</time>
    </div>
    <p class="preserve-lines">{{ review.content }}</p>
    <div v-if="review.reply" class="review-note">
      <strong>机构回复</strong>
      <p class="preserve-lines">{{ review.reply }}</p>
    </div>
  </div>
</template>
