<script setup>
import { computed, ref, watch } from 'vue'
import { useRead, useWrite } from '@/shared/composables/request'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { latestLocationChange, submitLocationChange } from './api'
import LocationFields from './LocationFields.vue'
import { reviewLabels } from './fields'
import { locationForm, locationPayload } from './profile-form'
import { GCJ02 } from '@/shared/maps/amap'

const props = defineProps({ profile: { type: Object, required: true } })
const emit = defineEmits(['refresh-profile'])
const id = computed(() => props.profile.id)
const { data: latest, pending, error, reload } = useRead(id, (_, signal) => latestLocationChange(signal), { keepDataOnReload: true })
const write = useWrite()
const opened = ref(false)
const form = ref(locationForm(props.profile))
const historyLink = computed(() => ({ name: 'institution-review-history', query: { reviewId: latest.value?.id } }))

watch(latest, (review) => {
  if (review?.status === 'APPROVED' && (props.profile.coordinateSystem !== GCJ02
    || props.profile.address !== review.profileSnapshot.address
    || props.profile.cityCode !== review.profileSnapshot.cityCode
    || Number(props.profile.longitude) !== Number(review.profileSnapshot.longitude)
    || Number(props.profile.latitude) !== Number(review.profileSnapshot.latitude))) emit('refresh-profile')
  if (review?.status === 'PENDING') opened.value = false
})

function open() {
  form.value = locationForm(latest.value?.status === 'REJECTED' ? latest.value.profileSnapshot : props.profile)
  opened.value = true
}

function submit() {
  return write.run(async (signal) => {
    await submitLocationChange(locationPayload(form.value), signal)
    opened.value = false
    reload()
  }, '改址申请已提交。审核通过前仍按原址营业。')
}
</script>

<template>
  <section class="work-section" data-page-enter="body" aria-labelledby="location-change-title">
    <header class="move-heading">
      <div><h2 id="location-change-title">申请改址</h2><p>审核通过前，公开地址和预约安排不变。</p></div>
      <button class="button button-quiet" type="button" :disabled="pending" @click="reload">刷新改址状态</button>
    </header>
    <WriteState :error="write.error.value" :notice="write.notice.value" />
    <ReadState :pending="pending" :error="error" @retry="reload">
      <dl class="data-list move-status">
        <dt>当前公开地址</dt><dd>{{ profile.address }}<span v-if="profile.coordinateSystem !== GCJ02"> · 坐标待复核</span></dd>
        <template v-if="latest">
          <dt>最近申请</dt><dd>{{ reviewLabels[latest.status] }} · {{ latest.profileSnapshot.address }} · <RouterLink :to="historyLink">送审记录</RouterLink></dd>
          <template v-if="latest.reviewNote"><dt>审核意见</dt><dd class="preserve-lines">{{ latest.reviewNote }}</dd></template>
        </template>
      </dl>
      <p v-if="latest?.status === 'PENDING'">申请待审核；如有未结束的预约，需等预约结束后才能通过。</p>
      <form v-else-if="opened" class="work-form" @submit.prevent="submit">
        <fieldset class="form-reset" :disabled="write.pending.value">
          <LocationFields v-model="form" />
          <div class="actions move-actions">
            <button type="submit" class="button button-primary">提交改址申请</button>
            <button type="button" class="button button-quiet" @click="opened = false">取消编辑</button>
          </div>
        </fieldset>
      </form>
      <button v-else class="button button-quiet" type="button" @click="open">{{ latest?.status === 'REJECTED' ? '重新申请改址' : '填写新地址' }}</button>
    </ReadState>
  </section>
</template>

<style scoped>
.move-heading { display: flex; flex-wrap: wrap; align-items: flex-start; justify-content: space-between; gap: .6rem; }
.move-heading p { color: var(--muted); margin-top: .25rem; font-size: .9rem; }
.move-status, .move-actions { margin-block: .8rem; }
.move-status dd { overflow-wrap: anywhere; }
</style>
