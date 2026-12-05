<script setup>
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { ApiError } from '@/shared/api/api-error'
import { formatTime } from '@/shared/lib/fields'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import PrivateMedia from '@/shared/media/PrivateMedia.vue'
import { reviewDetail, decideReview } from './api'
import { days, reviewLabels, documentLabels } from './fields'

const route = useRoute()
const id = computed(() => route.params.id)
const { data, pending, error, reload } = useRead(id, reviewDetail)
const { pending: saving, error: saveError, notice, run } = useWrite()
const decision = ref('')
const note = ref('')
const snapshot = computed(() => data.value?.profileSnapshot)
const rows = computed(() => snapshot.value ? [
  ['城市编码', snapshot.value.cityCode], ['地址', snapshot.value.address],
  ['经度', snapshot.value.longitude], ['纬度', snapshot.value.latitude], ['时区', snapshot.value.timeZone],
  ['联系人', snapshot.value.contactName], ['联系电话', snapshot.value.contactPhone],
] : [])

function submit() {
  return run(async (signal) => {
    if (!note.value) throw new ApiError('NOTE_REQUIRED', '请填写审核意见。')
    try {
      await decideReview(id.value, { decision: decision.value, note: note.value }, signal)
    } catch (cause) {
      if (cause.status === 409) reload()
      throw cause
    }
    reload()
  }, '审核结果已保存。')
}
</script>

<template>
  <RouterLink :to="{ name: 'admin-institution-reviews', query: route.query }">返回机构审核</RouterLink>
  <h1>{{ snapshot?.name || '审核详情' }}</h1>
  <WriteState :error="saveError" :notice="notice" />
  <ReadState :pending="pending" :error="error" private-resource @retry="reload">
    <template v-if="data">
      <p>第 {{ data.submissionNo }} 次送审 · {{ reviewLabels[data.status] }} · {{ formatTime(data.submittedAt, snapshot.timeZone) }}</p>
      <section class="work-section">
        <h2>送审快照</h2>
        <p class="preserve-lines">{{ snapshot.description }}</p>
        <dl class="data-list"><template v-for="([label, value]) in rows" :key="label"><dt>{{ label }}</dt><dd>{{ value }}</dd></template></dl>
        <h3>营业时间</h3>
        <dl class="data-list"><template v-for="([key, label]) in days" :key="key"><dt>{{ label }}</dt><dd>{{ !snapshot.openingHours?.[key] || snapshot.openingHours[key] === 'CLOSED' ? '休息' : snapshot.openingHours[key] }}</dd></template></dl>
      </section>
      <section class="work-section">
        <h2>资质材料</h2>
        <div class="photo-list">
          <PrivateMedia v-for="doc in data.documents" :key="doc.fileId" :id="doc.fileId" :label="documentLabels[doc.documentType] || doc.documentType" />
        </div>
      </section>
      <section class="work-section">
        <h2>审核意见</h2>
        <form v-if="data.status === 'PENDING'" class="work-form" @submit.prevent="submit">
          <fieldset class="form-reset" :disabled="saving">
            <label class="form-field compact-field">审核决定<select v-model="decision" required>
              <option disabled value="">请选择</option><option value="APPROVED">通过</option><option value="REJECTED">驳回</option>
            </select></label>
            <label class="form-field">审核说明<textarea v-model.trim="note" required maxlength="1000" rows="4" /></label>
            <button class="button button-primary" type="submit">保存审核结果</button>
          </fieldset>
        </form>
        <p v-else class="preserve-lines">{{ data.reviewNote }}</p>
      </section>
    </template>
  </ReadState>
</template>
