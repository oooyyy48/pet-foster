<script setup>
import { computed, ref } from 'vue'
import { useRead } from '@/shared/composables/request'
import { ChevronRight } from 'lucide-vue-next'
import ReadState from '@/shared/ui/ReadState.vue'
import ReviewComposer from './ReviewComposer.vue'
import CustomerFeedback from './CustomerFeedback.vue'
import { orderReview } from './api'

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
const published = ref(false)

function onPublish(result) {
  review.data.value = result
  published.value = true
}
</script>

<template>
  <section class="work-section">
    <header class="review-heading">
      <h2 tabindex="-1">寄养评价</h2>
      <RouterLink :to="{ name: 'customer-reviews' }">全部评价 <ChevronRight :size="16" aria-hidden="true" /></RouterLink>
    </header>
    <p v-if="published" class="notice" role="status">评价已发布。</p>
    <ReadState :pending="review.pending.value" :error="review.error.value" @retry="review.reload">
      <CustomerFeedback v-if="review.data.value" :review="review.data.value" />
      <ReviewComposer v-else :order-id="id" @published="onPublish" @refresh="review.reload" />
    </ReadState>
  </section>
</template>

<style scoped>
.review-heading, .review-heading a { display: flex; align-items: center; }
.review-heading { flex-wrap: wrap; justify-content: space-between; gap: .5rem; margin-bottom: 1rem; }
.review-heading h2 { margin: 0; font-size: 1.16rem; }
.review-heading a { color: var(--accent); font-weight: 650; font-size: .88rem; text-decoration: none; min-height: 40px; }
.review-heading a:hover { text-decoration: underline; }
</style>
