<script setup>
import { MessageSquareText } from 'lucide-vue-next'
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { pageNumber } from '@/shared/lib/fields'
import { useRead } from '@/shared/composables/request'
import ReadState from '@/shared/ui/ReadState.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import ReviewContent from './ReviewContent.vue'
import { publicReviews } from './api'

const props = defineProps({ institutionId: { type: String, required: true } })
const route = useRoute()
const query = computed(() => ({ id: props.institutionId, page: pageNumber(route.query.reviewPage) }))
const reviews = useRead(query, ({ id, page }, signal) => publicReviews(id, page, signal))
const toPage = (reviewPage) => ({ query: { ...route.query, reviewPage }, hash: '#institution-reviews' })
</script>

<template>
  <section id="institution-reviews" class="work-section" tabindex="-1">
    <h2 tabindex="-1">寄养评价</h2>
    <ReadState :pending="reviews.pending.value" :error="reviews.error.value" @retry="reviews.reload">
      <p v-if="!reviews.data.value?.items.length" class="empty"><MessageSquareText :size="27" aria-hidden="true" />暂无寄养评价。</p>
      <ul v-else class="records plain-list">
        <li v-for="review in reviews.data.value.items" :key="review.id">
          <ReviewContent :review="review" />
        </li>
      </ul>
      <PageLinks v-if="reviews.data.value" :result="reviews.data.value" :to-page="toPage" />
    </ReadState>
  </section>
</template>

<style scoped>
.empty { display: grid; justify-items: center; gap: .55rem; padding: 1.5rem 0; }
.records { margin-bottom: 0; }
.records > li:last-child { border-bottom: 0; padding-bottom: 0; }
</style>
