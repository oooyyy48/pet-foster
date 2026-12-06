<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, reactive, shallowRef, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { dateRangeError, speciesName } from '@/shared/lib/fields'
import { cents } from '@/shared/lib/money'
import { submission } from '@/shared/lib/submission'
import { ApiError } from '@/shared/api/api-error'
import { availability, institutionDetail, publicService } from '@/features/catalog/api'
import { listPets } from '@/features/customer-profile/api'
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
const today = computed(() => {
  if (!institution.data.value?.timeZone) return ''
  const parts = new Intl.DateTimeFormat('en', { timeZone: institution.data.value.timeZone,
    year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(new Date())
  const part = type => parts.find(value => value.type === type).value
  return `${part('year')}-${part('month')}-${part('day')}`
})
const dateOffset = shallowRef(0)
const calendarQuery = computed(() => today.value ? { id: serviceId.value,
  checkIn: moveDate(today.value, dateOffset.value), checkOut: moveDate(today.value, dateOffset.value + 14) } : null)
const calendar = useRead(calendarQuery, (range, signal) => range
  ? availability(range.id, { checkIn: range.checkIn, checkOut: range.checkOut }, signal) : null)
function chooseDay(date) {
  if (renewalId.value || (fields.checkIn && date > fields.checkIn && !fields.checkOut)) fields.checkOut = date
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
const payload = computed(() => ({ serviceId: serviceId.value, petId: fields.petId, checkIn: fields.checkIn, checkOut: fields.checkOut }))
const quote = shallowRef(null)
const quoteWrite = useWrite()
const createWrite = useWrite()
const attempt = submission()
const busy = computed(() => quoteWrite.pending.value || createWrite.pending.value)
watch(payload, () => {
  quote.value = null
  quoteWrite.error.value = null
  createWrite.error.value = null
  attempt.clear()
}, { flush: 'sync' })

function calculate() {
  return quoteWrite.run(async (signal) => {
    const body = payload.value
    const dateError = dateRangeError(body.checkIn, body.checkOut)
    if (dateError) throw new ApiError('INVALID_RANGE', dateError)
    try {
      const result = await quoteOrder(body, signal)
      if (body === payload.value) quote.value = { result, body }
    } catch (error) {
      if (error.code === 'STATE_CONFLICT' || error.status === 404) pets.reload()
      throw error
    }
  })
}

function book() {
  const confirmed = quote.value
  if (!confirmed || confirmed.body !== payload.value) return
  return createWrite.run(async (signal) => {
    const body = attempt.for({ ...confirmed.body, quoteRevision: confirmed.result.quoteRevision, previousOrderId: renewalId.value })
    try {
      const order = await createOrder(body, signal)
      await router.push({
        name: 'customer-order', params: { id: order.id },
        state: { quotedAmount: cents(confirmed.result.totalAmount) !== cents(order.totalAmount) ? confirmed.result.totalAmount : null },
      })
    } catch (error) {
      if ([400, 404, 409].includes(error.status) && error.code !== 'REQUEST_CONFLICT') {
        quote.value = null
        if (error.code === 'STATE_CONFLICT' || error.status === 404) pets.reload()
      }
      throw error
    }
  })
}
</script>

<template>
  <h1>{{ renewalId ? '申请续住' : '预约准备' }}</h1>
  <ReadState :pending="service.pending.value" :error="service.error.value" @retry="service.reload">
    <template v-if="service.data.value">
      <p>{{ institution.data.value?.name }} · {{ service.data.value.name }} · {{ speciesName(service.data.value.petSpecies) }}</p>
      <div class="booking-grid">
      <ReadState :pending="pets.pending.value" :error="pets.error.value" @retry="pets.reload">
        <StatusBlock v-if="!eligible.length" title="没有适用的宠物资料" :message="'该套餐适用于' + speciesName(service.data.value.petSpecies) + '。'">
          <RouterLink class="button button-primary" :to="{ name: 'customer-pets', query: {
            new: '1', returnTo: router.resolve({ name: 'customer-booking', params: { serviceId }, query: { checkIn: fields.checkIn || undefined, checkOut: fields.checkOut || undefined } }).fullPath,
            species: service.data.value.petSpecies,
          } }">新增宠物并返回</RouterLink>
        </StatusBlock>
        <form v-else class="work-section work-form" @submit.prevent="calculate">
          <fieldset class="form-reset" :disabled="busy">
            <div class="field-grid">
              <label class="form-field booking-pet">寄养宠物<select v-model="fields.petId" :disabled="!!renewalId" required><option value="" disabled>选择宠物</option><option v-for="pet in eligible" :key="pet.id" :value="pet.id">{{ pet.name }}{{ pet.breed ? ' · ' + pet.breed : '' }}</option></select></label>
              <label class="form-field">入住日期<input type="date" v-model="fields.checkIn" :readonly="!!renewalId" :min="today || undefined" required /></label>
              <label class="form-field">离店日期<input type="date" v-model="fields.checkOut" :min="fields.checkIn ? moveDate(fields.checkIn, 1) : today || undefined" required /></label>
            </div>
            <div v-if="calendarQuery" class="booking-calendar">
              <div class="page-heading">
                <div><h2>可订日期</h2><small>{{ calendarQuery.checkIn }} 至 {{ moveDate(calendarQuery.checkOut, -1) }}</small></div>
                <div class="actions">
                  <button type="button" class="button button-quiet" :disabled="!dateOffset" @click="dateOffset -= 14">前两周</button>
                  <button type="button" class="button button-quiet" @click="dateOffset += 14">后两周</button>
                </div>
              </div>
              <ReadState :pending="calendar.pending.value" :error="calendar.error.value" @retry="calendar.reload">
                <div class="booking-days">
                  <button v-for="day in calendar.data.value?.days" :key="day.stayDate" type="button"
                    :disabled="renewalId ? day.stayDate <= fields.checkIn : (!day.open || !day.available) && !(fields.checkIn && !fields.checkOut && day.stayDate > fields.checkIn)"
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
            <WriteState :error="quoteWrite.error.value" />
            <button class="button button-primary" type="submit">{{ quoteWrite.pending.value ? '正在报价…' : '获取报价' }}</button>
          </fieldset>
        </form>
      </ReadState>
      <aside class="booking-summary">
          <h2>费用与预约摘要</h2>
          <p v-if="!quote"><MoneyAmount :value="service.data.value.nightlyPrice" /> / 晚 · 选择日期后获取完整报价。</p>
          <template v-else>
          <dl class="data-list">
            <dt>寄养日期</dt><dd>{{ quote.result.checkIn }} 至 {{ quote.result.checkOut }} · {{ quote.result.timeZone }}</dd>
            <dt>每晚价格</dt><dd><MoneyAmount :value="quote.result.nightlyPrice" /> × {{ quote.result.nights }} 晚</dd>
            <dt>预计总额</dt><dd class="money-value"><MoneyAmount :value="quote.result.totalAmount" /></dd>
            <template v-if="quote.result.cancellationRule">
              <dt>退款比例</dt><dd>入住前 {{ Number(quote.result.cancellationRule.beforeCheckInRatio) * 100 }}% · 入住后 {{ Number(quote.result.cancellationRule.afterCheckInRatio) * 100 }}%</dd>
            </template>
          </dl>
          <button class="button button-primary work-form" type="button" :disabled="busy" @click="book">{{ createWrite.pending.value ? '正在提交…' : createWrite.error.value ? '重试同一笔预约' : '提交预约' }}</button>
          </template>
          <WriteState :error="createWrite.error.value" />
          <p>提交后等待机构接单，接单后再使用模拟钱包支付。</p>
      </aside>
      </div>
      <RouterLink class="button button-quiet work-form" :to="{ name: 'institution-detail', params: { id: service.data.value.institutionId }, query: { checkIn: fields.checkIn || undefined, checkOut: fields.checkOut || undefined } }">返回机构详情</RouterLink>
    </template>
  </ReadState>
</template>

<style scoped>
.booking-grid { display: grid; grid-template-columns: minmax(0, 1.6fr) minmax(16rem, 1fr); gap: 2rem; align-items: start; margin-top: 1rem; }
.booking-pet { grid-column: 1 / -1; }
.booking-calendar { margin-block: 1.25rem; }
.booking-calendar h2, .booking-summary h2 { font-size: 1.15rem; }
.booking-days { display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); gap: .35rem; }
.booking-days button { min-height: 3rem; color: var(--ink); background: var(--surface); border: 1px solid var(--line); border-radius: .4rem; padding: .2rem; }
.booking-days button[aria-pressed="true"] { background: var(--accent-soft); border-color: var(--accent); }
.booking-days button:disabled { opacity: .55; }
.booking-days small { display: block; white-space: nowrap; }
.booking-calendar p, .booking-summary p { margin-block: .6rem; }
.booking-summary { border: 1px solid var(--line); border-radius: var(--radius); padding: 1.25rem; background: var(--surface); }
@media (max-width: 780px) {
  .booking-grid { grid-template-columns: minmax(0, 1fr); gap: 1rem; }
}
</style>
