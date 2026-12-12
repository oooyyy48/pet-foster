<script setup>
import { computed, ref } from 'vue'
import { useRead, useWrite } from '@/shared/composables/request'
import { ApiError } from '@/shared/api/api-error'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import ReviewContent from './ReviewContent.vue'
import { createReview, orderReview } from './api'

const props = defineProps({ order: { type: Object, required: true } })
const id = computed(() => props.order.id)
const review = useRead(id, async (id, signal) => {
  try {
    return await orderReview(id, signal)
  } catch (error) {
    if (error.status === 404 && error.code === 'NOT_FOUND') return null
    throw error
  }
})
const stars = ref(5)
const content = ref('')
const write = useWrite()

function submit() {
  return write.run(async (signal) => {
    if (!content.value) throw new ApiError('REVIEW_REQUIRED', '请填写评价内容。')
    try {
      await createReview(id.value, { stars: stars.value, content: content.value }, signal)
      content.value = ''
    } finally {
      if (!signal.aborted) review.reload()
    }
  }, '评价已发布。')
}
</script>
<template>
  <section class="work-section">
    <h2 tabindex="-1">寄养评价</h2>
    <WriteState :error="write.error.value" :notice="write.notice.value" />
    <ReadState :pending="review.pending.value" :error="review.error.value" @retry="review.reload">
      <div v-if="review.data.value">
        <p v-if="review.data.value.status === 'HIDDEN'" class="notice" role="status">
          该评价已被平台下架<span v-if="review.data.value.hiddenReason">：{{ review.data.value.hiddenReason }}</span>
        </p>
        <ReviewContent :review="review.data.value" />
      </div>
      <form v-else class="work-form" @submit.prevent="submit">
        <fieldset class="form-reset" :disabled="write.pending.value">
          <label class="form-field compact-field">评分<select v-model="stars"><option v-for="n in 5" :key="n" :value="n">{{ n }} 分</option></select></label>
          <label class="form-field">评价内容<textarea v-model.trim="content" required maxlength="2000" rows="4" /></label>
          <button type="submit" class="button button-primary">发布评价</button>
        </fieldset>
      </form>
    </ReadState>
  </section>
</template>
