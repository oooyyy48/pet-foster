<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { ApiError } from '@/shared/api/api-error'
import { formatTime, pageNumber } from '@/shared/lib/fields'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import { adminReviews, decideAdminReview } from './api'
import { reviewStatuses } from './review-status'

const route = useRoute()
const router = useRouter()
const filter = computed(() => ({
  page: pageNumber(route.query.page),
  status: Object.hasOwn(reviewStatuses, route.query.status) ? route.query.status : '',
  reported: route.query.reported === 'true',
  keyword: typeof route.query.keyword === 'string' ? route.query.keyword : '',
}))
const reviews = useRead(filter, ({ page, status, reported, keyword }, signal) => adminReviews({
  page, status: status || undefined, reported: reported || undefined, keyword: keyword || undefined,
}, signal))
const toPage = (page) => ({ query: { ...route.query, page } })

const keyword = ref(filter.value.keyword)
watch(() => route.query.keyword, (value) => { keyword.value = typeof value === 'string' ? value : '' })

const write = useWrite()
const active = ref('')
const action = ref('')
const note = ref('')
const actionLabels = { HIDE: '下架评价', RESTORE: '恢复展示', DISMISS_REPORTS: '驳回举报' }

function begin(item, next) {
  active.value = item.id
  action.value = next
  note.value = ''
  write.error.value = null
  write.notice.value = ''
}

function cancel() {
  active.value = ''
  action.value = ''
  note.value = ''
}

function submit() {
  return write.run(async (signal) => {
    if (!note.value) throw new ApiError('NOTE_REQUIRED', '请填写审核说明。')
    await decideAdminReview(active.value, { action: action.value, note: note.value }, signal)
    if (!signal.aborted) {
      cancel()
      reviews.reload()
    }
  }, '评价治理操作已完成。')
}

function search() {
  cancel()
  router.push({ query: { ...route.query, keyword: keyword.value || undefined, page: undefined } })
}

function setStatus(value) {
  cancel()
  router.push({ query: { ...route.query, status: value || undefined, page: undefined } })
}

function setReported(value) {
  cancel()
  router.push({ query: { ...route.query, reported: value || undefined, page: undefined } })
}
</script>
<template>
  <h1 data-page-enter="shell">评价治理</h1>
  <p>查看平台寄养评价，处理机构举报并下架不当内容。下架和恢复会同步重算机构评分。</p>
  <div class="actions review-admin-filters" data-page-enter="shell">
    <label class="form-field compact-field">评价状态
      <select :value="filter.status" @change="setStatus($event.target.value)">
        <option value="">全部状态</option>
        <option v-for="(label, value) in reviewStatuses" :key="value" :value="value">{{ label }}</option>
      </select>
    </label>
    <label class="form-field compact-field">举报
      <select :value="filter.reported ? 'true' : ''" @change="setReported($event.target.value)">
        <option value="">全部评价</option>
        <option value="true">仅有待处理举报</option>
      </select>
    </label>
  </div>
  <form class="actions review-admin-search" data-page-enter="shell" @submit.prevent="search">
    <label class="form-field compact-field">关键词
      <input v-model.trim="keyword" type="search" maxlength="80" placeholder="评价内容、昵称或机构名" />
    </label>
    <button type="submit" class="button button-primary">筛选</button>
  </form>
  <WriteState :error="write.error.value" :notice="write.notice.value" />
  <ReadState page-entrance :pending="reviews.pending.value" :error="reviews.error.value" @retry="reviews.reload">
    <StatusBlock v-if="!reviews.data.value?.items.length" title="没有匹配的评价" message="可以调整筛选条件后再试。" />
    <ul v-else class="records plain-list review-admin-list">
      <li v-for="item in reviews.data.value.items" :key="item.id" data-page-enter="row">
        <div class="review-admin-head">
          <strong>{{ item.institutionName }} · {{ item.nickname || '宠物主人' }} · {{ item.stars }} / 5 分</strong>
          <span class="order-status" :data-status="item.status">{{ reviewStatuses[item.status] }}</span>
        </div>
        <p>
          {{ formatTime(item.createdAt, 'Asia/Shanghai') }} ·
          <RouterLink :to="{ name: 'admin-order', params: { id: item.orderId } }">订单 {{ item.orderId }}</RouterLink>
        </p>
        <p class="preserve-lines">{{ item.content }}</p>
        <div v-if="item.reply" class="review-note">
          <strong>机构回复</strong>
          <p class="preserve-lines">{{ item.reply }}</p>
        </div>
        <p v-if="item.reportReason" class="notice" role="status">
          待处理举报：{{ item.reportReason }}
          <template v-if="item.reportCreatedAt"> · {{ formatTime(item.reportCreatedAt, 'Asia/Shanghai') }}</template>
        </p>
        <p v-if="item.hiddenReason" class="review-admin-reason">下架原因：{{ item.hiddenReason }}</p>
        <div class="actions">
          <button v-if="item.status === 'VISIBLE'" type="button" class="button button-quiet"
            :disabled="write.pending.value" @click="begin(item, 'HIDE')">下架评价</button>
          <button v-else type="button" class="button button-quiet"
            :disabled="write.pending.value" @click="begin(item, 'RESTORE')">恢复展示</button>
          <button v-if="item.reportStatus === 'PENDING'" type="button" class="button button-quiet"
            :disabled="write.pending.value" @click="begin(item, 'DISMISS_REPORTS')">驳回举报</button>
        </div>
        <form v-if="active === item.id" class="work-form" @submit.prevent="submit">
          <fieldset class="form-reset" :disabled="write.pending.value">
            <p><strong>{{ actionLabels[action] }}</strong></p>
            <p v-if="action === 'HIDE' && item.reportStatus === 'PENDING'" class="review-admin-hint">
              下架会同时通过该评价的待处理举报。
            </p>
            <label class="form-field">审核说明<textarea v-model.trim="note" required maxlength="500" rows="3"
              placeholder="说明本次处理依据，会写入审计记录。" /></label>
            <div class="actions work-form">
              <button type="submit" class="button button-primary">{{ write.pending.value ? '正在提交…' : '确认' + actionLabels[action] }}</button>
              <button type="button" class="button button-quiet" @click="cancel">返回</button>
            </div>
          </fieldset>
        </form>
      </li>
    </ul>
    <PageLinks v-if="reviews.data.value" :result="reviews.data.value" :to-page="toPage" />
  </ReadState>
</template>
<style scoped>
.review-admin-filters { margin-block: .75rem 1rem; }
.review-admin-head { display: flex; align-items: center; justify-content: space-between; gap: .75rem; flex-wrap: wrap; }
.review-admin-head strong { overflow-wrap: anywhere; }
.order-status[data-status="HIDDEN"] { background: var(--error-soft); color: var(--error); }
.review-admin-list li { display: grid; gap: .35rem; }
.review-admin-list .notice { margin: 0; }
.review-admin-reason { color: var(--error); }
.review-admin-hint { color: var(--muted); font-size: .85rem; }
</style>
