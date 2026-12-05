<script setup>
import MoneyAmount from '@/shared/ui/MoneyAmount.vue'
import { computed, reactive, shallowRef, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRead, useWrite } from '@/shared/composables/request'
import { dateRangeError, speciesName } from '@/shared/lib/fields'
import { cents } from '@/shared/lib/money'
import { submission } from '@/shared/lib/submission'
import { ApiError } from '@/shared/api/api-error'
import { publicService } from '@/features/catalog/api'
import { listPets } from '@/features/customer-profile/api'
import ReadState from '@/shared/ui/ReadState.vue'
import StatusBlock from '@/shared/ui/StatusBlock.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { createOrder, quoteOrder } from './api'

const route = useRoute()
const router = useRouter()
const serviceId = computed(() => route.params.serviceId)
const inputDate = (value) => typeof value === 'string' ? value : ''
const fields = reactive({ checkIn: '', checkOut: '', petId: '' })
watch(() => [serviceId.value, route.query.checkIn, route.query.checkOut], ([, checkIn, checkOut]) => {
  Object.assign(fields, { checkIn: inputDate(checkIn), checkOut: inputDate(checkOut), petId: '' })
}, { immediate: true })
const service = useRead(serviceId, publicService)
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
    const body = attempt.for(confirmed.body)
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
  <h1>预约准备</h1>
  <ReadState :pending="service.pending.value" :error="service.error.value" @retry="service.reload">
    <template v-if="service.data.value">
      <p>{{ service.data.value.name }} · {{ speciesName(service.data.value.petSpecies) }} · <MoneyAmount :value="service.data.value.nightlyPrice" /> / 晚</p>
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
              <label class="form-field">寄养宠物<select v-model="fields.petId" required><option value="" disabled>选择宠物</option><option v-for="pet in eligible" :key="pet.id" :value="pet.id">{{ pet.name }}</option></select></label>
              <label class="form-field">入住日期<input type="date" v-model="fields.checkIn" required /></label>
              <label class="form-field">离店日期<input type="date" v-model="fields.checkOut" required /></label>
            </div>
            <button class="button button-primary" type="submit">{{ quoteWrite.pending.value ? '正在报价…' : '获取报价' }}</button>
          </fieldset>
        </form>
        <section v-if="quote" class="work-section">
          <h2>寄养报价</h2>
          <dl class="data-list">
            <dt>寄养日期</dt><dd>{{ quote.result.checkIn }} 至 {{ quote.result.checkOut }} · {{ quote.result.timeZone }}</dd>
            <dt>每晚价格</dt><dd><MoneyAmount :value="quote.result.nightlyPrice" /> × {{ quote.result.nights }} 晚</dd>
            <dt>预计总额</dt><dd class="money-value"><MoneyAmount :value="quote.result.totalAmount" /></dd>
            <template v-if="quote.result.cancellationRule">
              <dt>退款比例</dt><dd>入住前 {{ Number(quote.result.cancellationRule.beforeCheckInRatio) * 100 }}% · 入住后 {{ Number(quote.result.cancellationRule.afterCheckInRatio) * 100 }}%</dd>
            </template>
          </dl>
          <p>提交后由机构确认，实际金额以订单为准。</p>
          <button class="button button-primary work-form" type="button" :disabled="busy" @click="book">{{ createWrite.pending.value ? '正在提交…' : createWrite.error.value ? '重试同一笔预约' : '提交预约' }}</button>
        </section>
      </ReadState>
      <WriteState :error="quoteWrite.error.value" />
      <WriteState :error="createWrite.error.value" />
      <RouterLink class="button button-quiet work-form" :to="{ name: 'institution-detail', params: { id: service.data.value.institutionId }, query: { checkIn: fields.checkIn || undefined, checkOut: fields.checkOut || undefined } }">返回机构详情</RouterLink>
    </template>
  </ReadState>
</template>
