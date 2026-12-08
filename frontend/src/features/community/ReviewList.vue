<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { pageNumber } from '@/shared/lib/fields'
import { useRead, useWrite } from '@/shared/composables/request'
import { ApiError } from '@/shared/api/api-error'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import ReviewContent from './ReviewContent.vue'
import { replyToReview, reviewsFor } from './api'

const props = defineProps({ institutionId: String })
const route = useRoute()
const query = computed(() => ({ id: props.institutionId, page: pageNumber(route.query.reviewPage) }))
const reviews = useRead(query, ({ id, page }, signal) => reviewsFor(id, page, signal))
const active = ref('')
const content = ref('')
const write = useWrite()
watch(query, () => { active.value = ''; content.value = '' })
const toPage = (reviewPage) => ({ query: { ...route.query, reviewPage }, hash: '#institution-reviews' })

function submit() {
  return write.run(async (signal) => {
    if (!content.value) throw new ApiError('REPLY_REQUIRED', '请填写回复内容。')
    try {
      await replyToReview(active.value, content.value, signal)
      active.value = ''
      content.value = ''
    } finally {
      if (!signal.aborted) reviews.reload()
    }
  }, '回复已发布。')
}
</script>
<template>
  <section id="institution-reviews" class="work-section" tabindex="-1">
    <component :is="institutionId ? 'h2' : 'h1'" tabindex="-1" :data-page-enter="institutionId ? null : 'shell'">{{ institutionId ? '寄养评价' : '评价管理' }}</component>
    <WriteState :error="write.error.value" :notice="write.notice.value" />
    <ReadState :page-entrance="!institutionId" :pending="reviews.pending.value" :error="reviews.error.value" @retry="reviews.reload">
      <p v-if="!reviews.data.value?.items.length">暂无寄养评价。</p>
      <ul v-else class="records plain-list">
        <li v-for="review in reviews.data.value.items" :key="review.id" :data-page-enter="institutionId ? null : 'row'">
          <ReviewContent :review="review" />
          <template v-if="!institutionId && !review.reply">
            <form v-if="active === review.id" class="work-form" @submit.prevent="submit">
              <fieldset class="form-reset" :disabled="write.pending.value">
                <label class="form-field">回复内容<textarea v-model.trim="content" required maxlength="2000" rows="3" /></label>
                <div class="actions work-form">
                  <button type="submit" class="button button-primary">发布回复</button>
                  <button type="button" class="button button-quiet" @click="active = ''">返回</button>
                </div>
              </fieldset>
            </form>
            <button v-else type="button" class="button button-quiet work-form" :disabled="write.pending.value" @click="active = review.id; content = ''">回复评价</button>
          </template>
        </li>
      </ul>
      <PageLinks v-if="reviews.data.value" :result="reviews.data.value" :to-page="toPage" />
    </ReadState>
  </section>
</template>
