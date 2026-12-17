<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, reactive, shallowRef, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { dateInZone, dateRangeError, speciesName } from '@/shared/lib/fields'
import { cents } from '@/shared/lib/money'
import { submission } from '@/shared/lib/submission'
import { availability, institutionDetail, publicService } from '@/features/catalog/api'
import { listPets } from '@/features/customer-profile/api'
import PetPhoto from '@/features/customer-profile/PetPhoto.vue'
import ServiceMediaGallery from '@/features/catalog/ServiceMediaGallery.vue'
import ReadState from '@/shared/ui/ReadState.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { createOrder, quoteOrder } from './api'

const route = useRoute()
const router = useRouter()
const serviceId = computed(() => route.params.serviceId)
const inputDate = (value) => typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value)
  && Number.isFinite(Date.parse(value + 'T00:00:00Z')) ? value : ''
const fields = reactive({ checkIn: '', checkOut: '', petId: '' })
const renewalId = computed(() => typeof route.query.previousOrderId === 'string' && /^[1-9]\d*$/.test(route.query.previousOrderId)
  ? route.query.previousOrderId : undefined)
watch(() => [serviceId.value, route.query.checkIn, route.query.checkOut, route.query.petId], ([, checkIn, checkOut, petId]) => {
  Object.assign(fields, { checkIn: inputDate(checkIn), checkOut: inputDate(checkOut), petId: typeof petId === 'string' ? petId : '' })
}, { immediate: true })
const service = useRead(serviceId, publicService)
const institutionId = computed(() => service.data.value?.institutionId)
const institution = useRead(institutionId, (id, signal) => id ? institutionDetail(id, signal) : null)
function moveDate(date, days) {
  const value = new Date(date + 'T00:00:00Z')
  value.setUTCDate(value.getUTCDate() + days)
  return value.toISOString().slice(0, 10)
}
const today = computed(() => institution.data.value?.timeZone ? dateInZone(institution.data.value.timeZone) : '')
const dateOffset = shallowRef(0)
const calendarQuery = computed(() => today.value ? { id: serviceId.value,
  checkIn: moveDate(today.value, dateOffset.value), checkOut: moveDate(today.value, dateOffset.value + 14) } : null)
const calendar = useRead(calendarQuery, (range, signal) => range
  ? availability(range.id, { checkIn: range.checkIn, checkOut: range.checkOut }, signal) : null)
const choosingDeparture = computed(() => !!renewalId.value || (!!fields.checkIn && !fields.checkOut))
function unavailable(day) {
  if (choosingDeparture.value) return day.stayDate <= fields.checkIn
  return !day.open || !day.available
}
function chooseDay(date) {
  if (choosingDeparture.value) fields.checkOut = date
  else {
    fields.checkIn = date
    fields.checkOut = ''
  }
}
const pets = useRead(serviceId, async (_, signal) => {
  const items = []
  for (let page = 1; page <= 100000; page++) {
    const result = await listPets({ page, pageSize: 100 }, signal)
    items.push(...result.items)
    if (!result.items.length || items.length >= result.total) break
  }
  return items
})
const eligible = computed(() => pets.data.value?.filter((pet) => pet.species === service.data.value?.petSpecies) || [])
const selectedPet = computed(() => eligible.value.find(pet => pet.id === fields.petId))
const payload = computed(() => ({ serviceId: serviceId.value, petId: fields.petId, checkIn: fields.checkIn, checkOut: fields.checkOut }))
const dateError = computed(() => fields.checkIn && fields.checkOut
  ? dateRangeError(fields.checkIn, fields.checkOut) || (today.value && fields.checkIn < today.value ? '入住日期已经过去。' : '') : '')
const quoteInput = computed(() => selectedPet.value && fields.checkIn && fields.checkOut && !dateError.value
  ? payload.value : null)
const quoteRequest = useRead(quoteInput, async (body, signal) => {
  if (!body) return null
  await new Promise(resolve => {
    const timer = setTimeout(resolve, 300)
    signal.addEventListener('abort', () => {
      clearTimeout(timer)
      resolve()
    }, { once: true })
  })
  if (signal.aborted) return null
  return quoteOrder(body, signal)
})
const quote = computed(() => quoteRequest.dataSource.value === quoteInput.value ? quoteRequest.data.value : null)
const createWrite = useWrite()
const attempt = submission()
const refreshedQuote = shallowRef(false)
watch(payload, () => {
  refreshedQuote.value = false
  createWrite.error.value = null
  attempt.clear()
}, { flush: 'sync' })

function book() {
  const confirmed = quote.value
  if (!confirmed || quoteRequest.pending.value) return
  return createWrite.run(async (signal) => {
    refreshedQuote.value = false
    const body = attempt.for({ ...payload.value, quoteRevision: confirmed.quoteRevision, previousOrderId: renewalId.value })
    try {
      const order = await createOrder(body, signal)
      await router.push({
        name: 'customer-order', params: { id: order.id },
        state: { quotedAmount: cents(confirmed.totalAmount) !== cents(order.totalAmount) ? confirmed.totalAmount : null },
      })
    } catch (error) {
      if ([400, 404, 409].includes(error.status) && error.code !== 'REQUEST_CONFLICT') {
        if (error.code === 'QUOTE_CHANGED') refreshedQuote.value = true
        quoteRequest.reload()
        if (error.code === 'NO_AVAILABILITY') calendar.reload()
        if (error.code === 'STATE_CONFLICT' || error.status === 404) pets.reload()
      }
      throw error
    }
  })
}
</script>

<template>
  <h1 data-page-enter="shell">{{ renewalId ? '申请续住' : '预约准备' }}</h1>
  <ReadState page-entrance :pending="service.pending.value" :error="service.error.value" @retry="service.reload">
    <template v-if="service.data.value">
      <p class="booking-context" data-page-enter="body"><strong>{{ institution.data.value?.name || '寄养机构' }}</strong> · {{ service.data.value.name }} · {{ speciesName(service.data.value.petSpecies) }} · <MoneyAmount :value="service.data.value.nightlyPrice" /> / 晚</p>
      <ServiceMediaGallery compact :environment-images="service.data.value.environmentImages" :food-images="service.data.value.foodImages" :name="service.data.value.name" />
      <div class="booking-grid">
      <ReadState :pending="pets.pending.value" :error="pets.error.value" @retry="pets.reload">
        <StatusBlock v-if="renewalId && !selectedPet" title="原预约的宠物当前不可续住">
          <RouterLink class="button button-quiet" :to="{ name: 'customer-order', params: { id: renewalId } }">返回原预约</RouterLink>
        </StatusBlock>
        <StatusBlock v-else-if="!eligible.length" title="没有适用的宠物资料" :message="'该套餐适用于' + speciesName(service.data.value.petSpecies) + '。'">
          <RouterLink class="button button-primary" :to="{ name: 'customer-pets', query: {
            new: '1', returnTo: router.resolve({ name: 'customer-booking', params: { serviceId }, query: { checkIn: fields.checkIn || undefined, checkOut: fields.checkOut || undefined } }).fullPath,
            species: service.data.value.petSpecies,
          } }">新增宠物并返回</RouterLink>
        </StatusBlock>
        <div v-else class="booking-inputs" data-page-enter="body">
          <fieldset class="form-reset" :disabled="createWrite.pending.value || !!renewalId">
            <legend>寄养宠物</legend>
            <div class="booking-pets">
              <label v-for="pet in (renewalId ? eligible.filter(item => item.id === fields.petId) : eligible)" :key="pet.id" class="booking-pet">
                <input v-model="fields.petId" type="radio" name="booking-pet" :value="pet.id" :aria-label="pet.name" />
                <PetPhoto :pet="pet" class="booking-pet-photo" />
                <span><strong>{{ pet.name }}</strong><small>{{ pet.breed || speciesName(pet.species) }}</small>
                  <small v-if="pet.specialCareNotes" class="booking-care">{{ pet.specialCareNotes }}</small></span>
              </label>
            </div>
          </fieldset>
          <fieldset class="form-reset" :disabled="createWrite.pending.value">
            <legend>寄养日期</legend>
            <div class="field-grid">
              <label class="form-field">入住日期<input type="date" v-model="fields.checkIn" :readonly="!!renewalId" :min="today || undefined" @change="fields.checkOut = ''" /></label>
              <label class="form-field">离店日期<input type="date" v-model="fields.checkOut" :min="fields.checkIn ? moveDate(fields.checkIn, 1) : today || undefined" required /></label>
            </div>
            <p v-if="dateError" class="field-error" role="alert">{{ dateError }}</p>
            <div v-if="calendarQuery" class="booking-calendar">
              <div class="page-heading">
                <div><h2>可订日期</h2><small>{{ calendarQuery.checkIn }} 至 {{ moveDate(calendarQuery.checkOut, -1) }}</small></div>
                <div class="actions">
                  <button type="button" class="button button-quiet" :disabled="!dateOffset" @click="dateOffset -= 14">前两周</button>
                  <button type="button" class="button button-quiet" @click="dateOffset += 14">后两周</button>
                </div>
              </div>
              <p aria-live="polite">{{ choosingDeparture ? '选择离店日' : fields.checkOut ? '已选日期，可重新选择入住日' : '选择入住日' }}</p>
              <ReadState :pending="calendar.pending.value" :error="calendar.error.value" @retry="calendar.reload">
                <div class="booking-days">
                  <button v-for="day in calendar.data.value?.days" :key="day.stayDate" type="button"
                    :disabled="unavailable(day)"
                    :class="{ 'in-stay': day.stayDate > fields.checkIn && day.stayDate < fields.checkOut }"
                    :aria-pressed="day.stayDate === fields.checkIn || day.stayDate === fields.checkOut"
                    :aria-label="day.stayDate + (day.open ? `，剩余 ${day.available} 个名额` : '，未开放')"
                    @click="chooseDay(day.stayDate)">
                    <strong>{{ Number(day.stayDate.slice(8)) }}日</strong>
                    <small>{{ day.open ? day.available ? '余 ' + day.available : '已满' : '未开放' }}</small>
                  </button>
                </div>
              </ReadState>
              <p>离店日不占当晚名额。提交前会核对整个日期区间。</p>
            </div>
          </fieldset>
        </div>
      </ReadState>
      <aside class="booking-summary">
          <h2>费用与预约摘要</h2>
          <p v-if="quoteInput && quoteRequest.pending.value" role="status">正在核对费用和名额…</p>
          <p v-else-if="!quote && !quoteRequest.error.value">选好宠物和日期后查看费用。</p>
          <ReadState v-if="quoteRequest.error.value" :error="quoteRequest.error.value" @retry="quoteRequest.reload" />
          <template v-else>
          <dl v-if="quote" class="data-list">
            <dt>寄养日期</dt><dd>{{ quote.checkIn }} 至 {{ quote.checkOut }} · {{ quote.timeZone }}</dd>
            <dt>每晚价格</dt><dd><MoneyAmount :value="quote.nightlyPrice" /> × {{ quote.nights }} 晚</dd>
            <template v-if="quote.cancellationRule">
              <dt>退款比例</dt><dd>入住前 {{ Number(quote.cancellationRule.beforeCheckInRatio) * 100 }}% · 入住后 {{ Number(quote.cancellationRule.afterCheckInRatio) * 100 }}%</dd>
            </template>
          </dl>
          </template>
          <p v-if="refreshedQuote && quote" class="notice" role="status">价格或退款规则已更新，请核对后再次提交。</p>
          <WriteState v-if="!refreshedQuote" :error="createWrite.error.value" />
          <p>提交后等待机构接单，接单后再使用模拟钱包支付。</p>
          <div v-if="quote" class="booking-submit">
            <div>预计总额 <strong class="money-value"><MoneyAmount :value="quote.totalAmount" /></strong></div>
            <button class="button button-primary" type="button" :disabled="createWrite.pending.value || quoteRequest.pending.value" @click="book">{{ createWrite.pending.value ? '正在提交…' : !refreshedQuote && createWrite.error.value ? '重试同一笔预约' : '提交预约' }}</button>
          </div>
      </aside>
      </div>
      <RouterLink class="button button-quiet work-form" :to="{ name: 'institution-detail', params: { id: service.data.value.institutionId }, query: { checkIn: fields.checkIn || undefined, checkOut: fields.checkOut || undefined } }">返回机构详情</RouterLink>
    </template>
  </ReadState>
</template>

<style scoped>
.booking-grid { display: grid; grid-template-columns: minmax(0, 1.6fr) minmax(16rem, 1fr); gap: 2rem; align-items: start; margin-top: 1rem; }
.booking-context { color: var(--muted); }
.booking-context strong { color: var(--ink); }
.booking-inputs fieldset + fieldset { margin-top: 1.6rem; }
.booking-inputs legend { font-weight: 700; margin-bottom: .7rem; }
.booking-pets { display: grid; gap: .55rem; }
.booking-pet { display: grid; grid-template-columns: auto 3.1rem minmax(0, 1fr); align-items: center; gap: .75rem; padding: .65rem; border: 1px solid var(--line); border-radius: .65rem; cursor: pointer; }
.booking-pet:has(:checked) { background: var(--accent-soft); border-color: var(--accent); }
.booking-pet-photo { width: 3.1rem; height: 3.1rem; border-radius: .45rem; }
.booking-pet-photo :deep(.pet-photo-label) { inset: auto 0 0; padding: .1rem; font-size: .64rem; text-align: center; }
.booking-pet small { display: block; overflow-wrap: anywhere; color: var(--muted); }
.booking-care { display: -webkit-box !important; -webkit-box-orient: vertical; -webkit-line-clamp: 2; overflow: hidden; }
.booking-calendar { margin-block: 1.25rem; }
.booking-calendar h2, .booking-summary h2 { font-size: 1.15rem; }
.booking-days { display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); gap: .35rem; }
.booking-days button { min-height: 3rem; color: var(--ink); background: var(--surface); border: 1px solid var(--line); border-radius: .4rem; padding: .2rem; }
.booking-days button[aria-pressed="true"] { background: var(--accent-soft); border-color: var(--accent); }
.booking-days button.in-stay { background: var(--accent-soft); opacity: 1; }
.booking-days button:disabled { opacity: .55; }
.booking-days small { display: block; white-space: nowrap; }
.booking-calendar p, .booking-summary p { margin-block: .6rem; }
.booking-summary { border: 1px solid var(--line); border-radius: var(--radius); padding: 1.25rem; background: var(--surface); }
.booking-submit { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: .6rem; margin-top: 1rem; }
@media (max-width: 900px) {
  .booking-grid { grid-template-columns: minmax(0, 1fr); gap: 1rem; }
  .booking-grid:has(.booking-submit) { padding-bottom: 4.4rem; }
  .booking-submit { position: fixed; z-index: 29; bottom: calc(54px + .7rem + 1px + env(safe-area-inset-bottom)); inset-inline: 0; padding: .65rem max(1rem, env(safe-area-inset-right)) .65rem max(1rem, env(safe-area-inset-left)); background: var(--surface); border-top: 1px solid var(--line); }
  .booking-days { gap: .25rem; }
}
</style>
