<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { dateInZone, dateRangeError, nextDate } from '@/shared/lib/fields'
import { ApiError } from '@/shared/api/api-error'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { useInstitutionProfile } from './profile.store'
import { getService, listCapacity, setCapacity } from './api'

const route = useRoute()
const router = useRouter()
const institution = useInstitutionProfile()
const id = computed(() => route.params.id)
const zone = computed(() => institution.profile?.timeZone || 'Asia/Shanghai')
const range = computed(() => {
  const today = dateInZone(zone.value)
  return { checkIn: route.query.checkIn || today, checkOut: route.query.checkOut || nextDate(today) }
})
const draft = reactive({ checkIn: '', checkOut: '' })
watch(range, (value) => Object.assign(draft, value), { immediate: true })
const mode = ref('default')
const amount = ref(0)
const filter = computed(() => ({ id: id.value, ...range.value }))
const { data: service, pending: loadingService, error: serviceError, reload: reloadService } = useRead(id, getService)
const { data, pending, error, reload } = useRead(filter, ({ id, checkIn, checkOut }, signal) => {
  const message = dateRangeError(checkIn, checkOut)
  if (message) throw new ApiError('INVALID_RANGE', message)
  return listCapacity(id, { checkIn, checkOut }, signal)
})
const write = useWrite()

function loadRange() {
  if (draft.checkIn === range.value.checkIn && draft.checkOut === range.value.checkOut) reload()
  else router.push({ query: { ...draft } })
}

function save() {
  const payload = { ...range.value, ...(mode.value === 'explicit' ? { capacity: amount.value } : {}) }
  return write.run(async (signal) => {
    try {
      await setCapacity(id.value, payload, signal)
    } catch (error) {
      if (error.status === 409) reload()
      throw error
    }
    reload()
  }, mode.value === 'default' ? '已补开区间内尚未开放的日期。' : '已更新所选区间的容量。')
}
</script>

<template>
  <RouterLink :to="{ name: 'institution-services' }">返回寄养套餐</RouterLink>
  <h1 data-page-enter="shell">日容量</h1>
  <span hidden :data-page-enter-state="serviceError || error ? 'settled' : loadingService || pending ? 'pending' : 'ready'" />
  <ReadState :pending="loadingService" :error="serviceError" private-resource @retry="reloadService">
    <p v-if="service">{{ service.name }} · 默认容量 {{ service.defaultCapacity }} · {{ zone }}</p>
    <form class="work-form work-section" data-page-enter="body" @submit.prevent="loadRange">
      <div class="actions">
        <label class="form-field">起始日期<input v-model="draft.checkIn" type="date" required /></label>
        <label class="form-field">截止日期（不含）<input v-model="draft.checkOut" type="date" required /></label>
        <button class="button button-quiet" type="submit" :disabled="write.pending.value">查看日期</button>
      </div>
    </form>
    <section class="work-section">
      <h2>批量设置</h2>
      <p>当前区间 {{ range.checkIn }} 至 {{ range.checkOut }}，截止日期当天不计入。</p>
      <form class="work-form" @submit.prevent="save">
        <fieldset class="form-reset" :disabled="write.pending.value || pending || !!error || draft.checkIn !== range.checkIn || draft.checkOut !== range.checkOut">
          <div class="actions">
            <label class="form-field">更新方式<select v-model="mode"><option value="default">按默认容量补开</option><option value="explicit">统一设置容量</option></select></label>
            <label v-if="mode === 'explicit'" class="form-field">容量<input v-model="amount" type="number" min="0" max="2147483647" step="1" required /></label>
          </div>
          <p>{{ mode === 'default' ? '保留已开放日期的容量。' : '容量为 0 的日期不可预约。' }}</p>
          <button class="button button-primary" type="submit">应用容量设置</button>
        </fieldset>
      </form>
      <WriteState :error="write.error.value" :notice="write.notice.value" />
    </section>
    <ReadState :pending="pending" :error="error" @retry="reload">
      <div v-if="data" class="table-wrap work-section" tabindex="0" aria-label="逐日容量">
        <table>
          <caption>逐日容量</caption>
          <thead><tr><th>日期</th><th>开放状态</th><th>容量</th><th>已占</th><th>可用</th></tr></thead>
          <tbody><tr v-for="day in data" :key="day.stayDate" data-page-enter="row">
            <th scope="row">{{ day.stayDate }}</th><td>{{ day.open ? '已开放' : '未开放' }}</td>
            <td>{{ day.open ? day.capacity : '—' }}</td><td>{{ day.reserved }}</td><td>{{ day.available }}</td>
          </tr></tbody>
        </table>
      </div>
    </ReadState>
  </ReadState>
</template>
