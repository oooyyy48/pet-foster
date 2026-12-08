<script setup>
import RecoveryCodeSettings from '@/features/auth/RecoveryCodeSettings.vue'
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { pageNumber, formatTime } from '@/shared/lib/fields'
import { ApiError } from '@/shared/api/api-error'
import { uploadMedia } from '@/shared/media/upload'
import PrivateMedia from '@/shared/media/PrivateMedia.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import PageLinks from '@/shared/ui/PageLinks.vue'
import { useInstitutionProfile } from './profile.store'
import { getReviews, submitReview } from './api'
import { reviewLabels, reviewTypeLabel, documentLabels } from './fields'
import { profileForm, profilePayload } from './profile-form'
import ProfileFields from './ProfileFields.vue'

const route = useRoute()
const router = useRouter()
const institution = useInstitutionProfile()
const form = ref(profileForm(institution.profile))
const fileType = ref('BUSINESS_LICENSE')
const files = ref([])
const page = computed(() => pageNumber(route.query.page))
const target = computed(() => typeof route.query.reviewId === 'string' && /^[1-9]\d*$/.test(route.query.reviewId) ? route.query.reviewId : '')
const toPage = (page) => ({ name: route.name, query: page > 1 ? { page } : {} })
const filter = computed(() => [page.value, target.value])
const { data: history, pending, error, reload } = useRead(filter, async ([page, id], signal) => {
  for (let cursor = page; cursor <= 100000; cursor++) {
    const result = await getReviews(cursor, signal)
    if (!id || result.items.some((item) => item.id === id)) return result
    if (!result.items.length || cursor * result.pageSize >= result.total) break
  }
  throw new ApiError('NOT_FOUND', '该送审批次不存在或无法访问。', { status: 404 })
})
const { pending: submitting, error: submitError, notice, run } = useWrite()
const status = computed(() => institution.profile?.status)
watch(history, async (result) => {
  if (!result || !target.value) return
  await nextTick()
  const heading = document.getElementById('institution-review-' + target.value)
  heading?.scrollIntoView({ block: 'center' })
  heading?.focus({ preventScroll: true })
})
watch(() => institution.profile, (profile) => {
  if (profile) form.value = profileForm(profile)
})

function selectFiles(event) {
  const chosen = Array.from(event.target.files)
  const free = Math.max(0, 100 - files.value.length)
  files.value.push(...chosen.slice(0, free).map((file) => ({ file, type: fileType.value, id: null })))
  event.target.value = ''
}

function submit() {
  return run(async (signal) => {
    if (!files.value.length) throw new ApiError('DOCUMENT_REQUIRED', '请先选择资质文件。')
    const profile = profilePayload(form.value)
    for (const document of files.value) {
      document.id ||= (await uploadMedia(document.file, 'INSTITUTION_DOCUMENT', signal)).id
    }
    await submitReview({ profile, documents: files.value.map(({ id, type }) => ({ fileId: id, documentType: type })) }, signal)
    files.value = []
    await refresh()
  }, '材料已提交。')
}

async function refresh() {
  institution.reset()
  await institution.load()
  if (institution.profile?.status === 'APPROVED' && route.name === 'institution-onboarding') {
    await router.replace({ name: 'institution-dashboard' })
  } else if (page.value !== 1) {
    await router.replace(toPage(1))
  } else {
    reload()
  }
}
</script>

<template>
  <header class="page-heading" data-page-enter="shell">
    <div><h1>{{ route.meta.title }}</h1><p v-if="institution.profile?.name">{{ institution.profile.name }}</p></div>
    <button class="button button-quiet" type="button" :disabled="submitting" @click="run(refresh)">刷新审核状态</button>
  </header>
  <StatusBlock :title="reviewLabels[status] || '尚未建立机构档案'"
    :message="status === 'PENDING' ? '档案已提交。审核完成后可在这里查看结果。' :
      status === 'REJECTED' ? '请查看审核意见，补充资料后重新提交。' : status === 'APPROVED' ? '' : '请填写机构资料并提交资质。'" />
  <WriteState :error="submitError" :notice="notice" />

  <section class="work-section" v-if="status !== 'PENDING' && status !== 'APPROVED'" data-page-enter="shell">
    <h2>提交机构资料</h2>
    <form class="work-form" :aria-busy="submitting" @submit.prevent="submit">
      <fieldset :disabled="submitting" class="form-reset">
        <ProfileFields v-model="form" />
        <section class="work-section">
          <h3>机构资质</h3>
          <div class="field-grid">
            <label class="form-field">材料类型<select v-model="fileType"><option v-for="(label, value) in documentLabels" :key="value" :value="value">{{ label }}</option></select></label>
            <label class="form-field">选择资质文件<input type="file" accept="image/jpeg,image/png,image/webp,application/pdf" multiple @change="selectFiles" /></label>
          </div>
          <ul v-if="files.length" class="plain-list">
            <li v-for="(entry, index) in files" :key="index" class="inline-row">
              <span>{{ documentLabels[entry.type] }} · {{ entry.file.name }}</span>
              <button class="button button-quiet" type="button" @click="files.splice(index, 1)">移除</button>
            </li>
          </ul>
        </section>
        <button class="button button-primary" type="submit">{{ submitting ? '正在提交…' : '提交审核' }}</button>
      </fieldset>
    </form>
  </section>
  <section class="work-section">
    <h2>送审批次</h2>
    <ReadState page-entrance :pending="pending" :error="error" private-resource @retry="reload">
      <StatusBlock v-if="!history?.items.length" title="暂无送审记录" />
      <ol v-else class="records plain-list">
        <li v-for="review in history.items" :key="review.id" data-page-enter="row">
          <h3 :id="'institution-review-' + review.id" tabindex="-1">第 {{ review.submissionNo }} 次送审 · {{ reviewTypeLabel(review.reviewType) }} · {{ reviewLabels[review.status] }}</h3>
          <p>{{ formatTime(review.submittedAt, institution.profile?.timeZone) }}</p>
          <p v-if="review.reviewType === 'LOCATION_CHANGE'">{{ review.previousLocation?.address }} → {{ review.profileSnapshot.address }}</p>
          <p v-if="review.reviewNote" class="preserve-lines">{{ review.reviewNote }}</p>
          <PrivateMedia v-for="doc in review.documents" :key="doc.fileId" :id="doc.fileId" :label="documentLabels[doc.documentType] || '资质文件'" />
        </li>
      </ol>
      <PageLinks v-if="history" :result="history" :to-page="toPage" />
    </ReadState>
  </section>
  <RecoveryCodeSettings />
</template>
