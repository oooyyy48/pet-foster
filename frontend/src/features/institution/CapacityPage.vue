<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ArrowLeft, CalendarDays, ChevronDown, ChevronLeft, ChevronRight } from 'lucide-vue-next'
import { useRead, useWrite } from '@/shared/composables/request'
import { dateInZone } from '@/shared/lib/fields'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { useInstitutionProfile } from './profile.store'
import { getService, listCapacity, setCapacity, setServiceStatus } from './api'
import {
  addDays, addMonths, buildWindowDays, clampRange, daysBetween, formatDayLong, formatRange, groupIntervals,
  monthCells, monthKey, monthLabel, nextGap, selectionSummary, startOfMonth,
} from './capacity-model'
import { listQuery, maxCapacity } from './service-model'
import './packages.css'
import './capacity.css'

const route = useRoute()
const institution = useInstitutionProfile()
const id = computed(() => route.params.id)
const zone = computed(() => institution.profile?.timeZone || 'Asia/Shanghai')
const zoneLabel = computed(() => zone.value === 'Asia/Shanghai' ? '北京时间' : zone.value)
const today = computed(() => dateInZone(zone.value))

const WINDOW_MONTHS = 2
const MAX_OFFSET = 5
const windowOffset = ref(0)
const monthKeys = computed(() => {
  const base = addMonths(startOfMonth(today.value), windowOffset.value * WINDOW_MONTHS)
  return Array.from({ length: WINDOW_MONTHS }, (_, index) => monthKey(addMonths(base, index)))
})
const windowStart = computed(() => monthKeys.value[0] + '-01')
const windowEnd = computed(() => addMonths(monthKeys.value.at(-1) + '-01', 1))
const windowLabel = computed(() => `${monthLabel(monthKeys.value[0])} – ${monthLabel(monthKeys.value[1])}`)
const windowFilter = computed(() => ({ id: id.value, checkIn: windowStart.value, checkOut: windowEnd.value }))

const { data: service, pending: loadingService, error: serviceError, reload: reloadService } = useRead(id, getService)
const { data: rows, pending, error, reload } = useRead(windowFilter,
  ({ id, checkIn, checkOut }, signal) => listCapacity(id, { checkIn, checkOut }, signal))
const write = useWrite()

const weekdays = ['一', '二', '三', '四', '五', '六', '日']
const stateLabels = { past: '已过去', open: '可预约', full: '已满', closed: '容量 0', unopened: '未开放' }
const legend = [
  { state: 'open', label: '可预约' },
  { state: 'full', label: '已满' },
  { state: 'closed', label: '容量 0' },
  { state: 'unopened', label: '未开放' },
  { state: 'past', label: '已过去' },
]

const windowDays = computed(() => {
  if (!rows.value) return []
  return buildWindowDays(rows.value, windowStart.value, windowEnd.value, today.value)
})
const dayByDate = computed(() => new Map(windowDays.value.map((day) => [day.date, day])))
const futureDays = computed(() => windowDays.value.filter((day) => day.state !== 'past'))
const summary = computed(() => selectionSummary(futureDays.value, { start: windowStart.value, end: windowEnd.value }))
const coveragePercent = computed(() => Math.round(summary.value.coverage * 100))
const calendars = computed(() => monthKeys.value.map((key) => ({
  key,
  label: monthLabel(key),
  cells: monthCells(key).map((date) => date ? { date, day: dayByDate.value.get(date) } : null),
})))

const selection = ref(null)
const anchor = ref(null)
const selectingEnd = ref(false)
const mode = ref('open')
const amount = ref(0)
const enableAfterSave = ref(false)

const selectionDays = computed(() => selection.value
  ? windowDays.value.filter((day) => day.date >= selection.value.start && day.date < selection.value.end)
  : [])
const selectionStats = computed(() => selectionSummary(windowDays.value, selection.value))
const selectionKinds = computed(() => ['open', 'full', 'closed', 'unopened']
  .filter((state) => selectionStats.value[state] > 0).length)
const selectionNights = computed(() => selection.value ? daysBetween(selection.value.start, selection.value.end) : 0)
const nextGapRange = computed(() => nextGap(windowDays.value))
const intervals = computed(() => groupIntervals(futureDays.value))
const configuredIntervals = computed(() => intervals.value.filter((interval) => interval.state !== 'unopened'))
const unopenedIntervals = computed(() => intervals.value.filter((interval) => interval.state === 'unopened'))
const selectedWholeInterval = computed(() => selection.value
  ? intervals.value.find((interval) => interval.start === selection.value.start && interval.end === selection.value.end)
  : null)

const canPrev = computed(() => windowOffset.value > 0)
const canNext = computed(() => windowOffset.value < MAX_OFFSET)

function shiftWindow(delta) {
  const next = Math.min(MAX_OFFSET, Math.max(0, windowOffset.value + delta))
  if (next !== windowOffset.value) windowOffset.value = next
}

function resetWindow() {
  windowOffset.value = 0
}

function defaultSelection() {
  const days = windowDays.value
  if (!days.length) return null
  const gap = nextGap(days)
  if (gap) return gap
  const start = today.value >= windowStart.value && today.value < windowEnd.value
    ? today.value
    : (days.find((day) => day.state !== 'past')?.date ?? windowStart.value)
  return { start, end: addDays(start, 1) }
}

function querySelection() {
  const start = typeof route.query.checkIn === 'string' ? route.query.checkIn : ''
  const end = typeof route.query.checkOut === 'string' ? route.query.checkOut : ''
  const valid = /^\d{4}-\d{2}-\d{2}$/.test(start) && /^\d{4}-\d{2}-\d{2}$/.test(end)
    && Number.isFinite(Date.parse(start + 'T00:00:00Z')) && Number.isFinite(Date.parse(end + 'T00:00:00Z'))
  if (!valid || start >= end || start < windowStart.value || end > windowEnd.value || start < today.value) return null
  return { start, end }
}

function syncModeToSelection() {
  if (!selection.value) return
  const stats = selectionStats.value
  if (stats.unopened > 0) {
    mode.value = 'open'
    amount.value = service.value?.defaultCapacity ?? 0
    return
  }
  mode.value = 'set'
  const capacities = selectionDays.value.filter((day) => day.state !== 'unopened').map((day) => day.capacity)
  if (capacities.length && Math.min(...capacities) === Math.max(...capacities)) amount.value = capacities[0]
  else amount.value = service.value?.defaultCapacity ?? 0
}

function setSelection(start, end) {
  selection.value = { start, end }
  anchor.value = null
  selectingEnd.value = false
  syncModeToSelection()
}

let initialized = false
watch([windowDays, windowStart], () => {
  if (!windowDays.value.length) return
  if (!initialized) {
    initialized = true
    selection.value = querySelection() || defaultSelection()
  } else if (!selection.value || selection.value.start < windowStart.value || selection.value.start >= windowEnd.value) {
    selection.value = defaultSelection()
  }
  selectingEnd.value = false
  if (selection.value) syncModeToSelection()
}, { immediate: true })

watch(windowOffset, () => {
  selection.value = null
  anchor.value = null
  selectingEnd.value = false
})

watch(service, (value) => {
  if (value) {
    if (!selection.value) amount.value = value.defaultCapacity
    else syncModeToSelection()
  }
})

watch(() => selectionStats.value.unopened, (unopened) => {
  if (selection.value && unopened === 0 && mode.value === 'open') mode.value = 'set'
})

function isSelected(date) {
  return Boolean(selection.value && date >= selection.value.start && date < selection.value.end)
}

function isRangeStart(date) {
  return Boolean(selection.value && selection.value.start === date)
}

function isRangeEnd(date) {
  return Boolean(selection.value && selection.value.end === addDays(date, 1))
}

function isIntervalSelected(interval) {
  return Boolean(selection.value
    && selection.value.start === interval.start
    && selection.value.end === interval.end)
}

function selectDay(day) {
  if (!day || day.state === 'past') return
  if (selectingEnd.value) {
    if (day.date === anchor.value) {
      selectingEnd.value = false
      return
    }
    if (day.date > anchor.value) {
      setSelection(anchor.value, addDays(day.date, 1))
      return
    }
  }
  anchor.value = day.date
  selectingEnd.value = true
  selection.value = { start: day.date, end: addDays(day.date, 1) }
  syncModeToSelection()
}

function selectInterval(interval) {
  setSelection(interval.start, interval.end)
}

function selectNextGap() {
  if (nextGapRange.value) setSelection(nextGapRange.value.start, nextGapRange.value.end)
}

function selectUpcoming(nights) {
  const start = today.value >= windowStart.value && today.value < windowEnd.value ? today.value : windowStart.value
  const range = clampRange(start, nights, windowStart.value, windowEnd.value)
  if (range.start < range.end) setSelection(range.start, range.end)
}

function stateLabel(state) {
  return stateLabels[state] || ''
}

function dayTitle(day) {
  if (!day) return ''
  const parts = [formatDayLong(day.date), stateLabel(day.state)]
  if (day.open) parts.push(`容量 ${day.capacity}，已占 ${day.reserved}，可用 ${day.available}`)
  else parts.push(`默认容量 ${service.value?.defaultCapacity ?? '—'}`)
  return parts.join(' · ')
}

function dayAria(day) {
  if (!day) return ''
  const parts = [dayTitle(day)]
  if (isSelected(day.date)) parts.push('已选中')
  return parts.join('，')
}

function intervalDetail(interval) {
  if (interval.state === 'unopened') return '未开放'
  if (interval.state === 'closed') return '容量 0 · 不可预约'
  const capacity = interval.capacityMin === interval.capacityMax
    ? `${interval.capacityMin}`
    : `${interval.capacityMin}–${interval.capacityMax}`
  if (interval.state === 'full') return `已满 · 容量 ${capacity}`
  const available = interval.availableMin === interval.availableMax
    ? `${interval.availableMin}`
    : `${interval.availableMin}–${interval.availableMax}`
  return `容量 ${capacity} · 余 ${available}`
}

function decreaseAmount() {
  const current = Number(amount.value)
  amount.value = Number.isFinite(current) ? Math.max(0, Math.floor(current) - 1) : 0
}

function increaseAmount() {
  const current = Number(amount.value)
  amount.value = Number.isFinite(current) ? Math.floor(current) + 1 : 1
}

const canApply = computed(() => {
  if (!selection.value || selectingEnd.value || write.pending.value) return false
  if (mode.value === 'open') return selectionStats.value.unopened > 0
  if (amount.value === '' || amount.value === null) return false
  const value = Number(amount.value)
  return Number.isInteger(value) && value >= 0 && value <= maxCapacity
})

const applyLabel = computed(() => {
  if (!selection.value) return '请选择档期'
  if (selectingEnd.value) return '请选择结束日期'
  if (mode.value === 'open') {
    const days = selectionStats.value.unopened
    return days > 0
      ? `补开 ${days} 天 · 默认容量 ${service.value?.defaultCapacity ?? '—'}`
      : '所选档期已全部开放'
  }
  return `设置 ${selectionNights.value} 天 · 容量 ${amount.value === '' ? '—' : amount.value}`
})

function apply() {
  if (!canApply.value) return
  const selected = selection.value
  const nights = selectionNights.value
  const openedDays = selectionStats.value.unopened
  const enable = enableAfterSave.value && service.value?.status !== 'ACTIVE'
  const payload = {
    checkIn: selected.start,
    checkOut: selected.end,
    ...(mode.value === 'set' ? { capacity: Number(amount.value) } : {}),
  }
  return write.run(async (signal) => {
    try {
      await setCapacity(id.value, payload, signal)
    } catch (error) {
      if (error.status === 409) reload()
      throw error
    }
    let activationError = null
    if (enable) {
      try {
        await setServiceStatus(id.value, 'ACTIVE', signal)
      } catch (error) {
        activationError = error
      }
    }
    reload()
    reloadService()
    if (activationError) throw activationError
  }, mode.value === 'set'
    ? (enable ? '容量已保存并启用套餐。' : `已统一设置 ${nights} 天容量。`)
    : (enable ? '档期已开放并启用套餐。' : `已补开 ${openedDays} 天档期。`))
}
</script>

<template>
  <div class="capacity-page pkg-page">
    <span hidden :data-page-enter-state="serviceError || error ? 'settled' : loadingService || pending ? 'pending' : 'ready'" />
    <RouterLink class="pkg-back" :to="{ name: 'institution-services', query: listQuery(route.query) }">
      <ArrowLeft :size="16" aria-hidden="true" />返回寄养套餐
    </RouterLink>
    <ReadState :pending="loadingService" :error="serviceError" private-resource @retry="reloadService">
      <template v-if="service">
        <header class="capacity-heading" data-page-enter="shell">
          <div class="capacity-title">
            <div class="capacity-kicker">
              <span class="capacity-status" :data-status="service.status">{{ service.status === 'ACTIVE' ? '已启用' : '已停用' }}</span>
              <strong>{{ service.name }}</strong>
            </div>
            <h1>日容量</h1>
            <p class="capacity-context">默认容量 {{ service.defaultCapacity }} · {{ zoneLabel }}</p>
          </div>
          <div class="capacity-window" role="group" aria-label="档期时间段">
            <button type="button" class="capacity-window-step" :disabled="!canPrev" aria-label="上一段时间" @click="shiftWindow(-1)">
              <ChevronLeft aria-hidden="true" :size="17" />
            </button>
            <span class="capacity-window-label"><CalendarDays aria-hidden="true" :size="15" /><strong>{{ windowLabel }}</strong></span>
            <button type="button" class="capacity-window-step" :disabled="!canNext" aria-label="下一段时间" @click="shiftWindow(1)">
              <ChevronRight aria-hidden="true" :size="17" />
            </button>
            <button v-if="windowOffset" type="button" class="capacity-window-reset" @click="resetWindow">回到本月</button>
          </div>
        </header>

        <ReadState :pending="pending" :error="error" @retry="reload">
          <div v-if="windowDays.length" data-page-enter="body">
            <section class="capacity-summary" aria-label="档期概览">
              <div class="capacity-stat" data-state="open"><span>可预约</span><strong>{{ summary.open }}</strong><small>天</small></div>
              <div class="capacity-stat" data-state="unavailable"><span>不可预约</span><strong>{{ summary.full + summary.closed }}</strong><small>天</small></div>
              <div class="capacity-stat" data-state="unopened"><span>未开放</span><strong>{{ summary.unopened }}</strong><small>天</small></div>
              <div class="capacity-coverage">
                <div class="capacity-coverage-label">
                  <span>已配置覆盖</span>
                  <strong>{{ coveragePercent }}%</strong>
                </div>
                <div class="capacity-coverage-track" role="progressbar" :aria-valuenow="coveragePercent" aria-valuemin="0" aria-valuemax="100" :aria-label="'档期配置覆盖率 ' + coveragePercent + '%'">
                  <span :style="{ transform: 'scaleX(' + coveragePercent / 100 + ')' }"></span>
                </div>
              </div>
            </section>

            <div class="capacity-layout">
              <section class="capacity-board" aria-labelledby="capacity-calendar-title">
                <div class="capacity-board-head">
                  <div>
                    <h2 id="capacity-calendar-title">档期地图</h2>
                    <p>先点一天开始，再点一天结束。</p>
                  </div>
                  <ul class="capacity-legend" aria-label="档期状态">
                    <li v-for="item in legend" :key="item.state"><span class="capacity-swatch" :data-state="item.state" aria-hidden="true"></span>{{ item.label }}</li>
                  </ul>
                </div>

                <div class="capacity-intervals">
                  <section class="capacity-interval-group" aria-labelledby="configured-intervals-title">
                    <div class="capacity-interval-head">
                      <h3 id="configured-intervals-title">已配置档期</h3>
                    </div>
                    <ul v-if="configuredIntervals.length" class="capacity-interval-list">
                      <li v-for="interval in configuredIntervals" :key="interval.state + interval.start">
                        <button type="button" class="capacity-interval" :data-state="interval.state"
                          :aria-pressed="isIntervalSelected(interval)"
                          :class="{ 'is-selected': isIntervalSelected(interval) }" @click="selectInterval(interval)">
                          <span class="capacity-interval-mark" :data-state="interval.state" aria-hidden="true"></span>
                          <span class="capacity-interval-copy">
                            <strong>{{ formatRange(interval.start, interval.end) }}</strong>
                            <small>{{ interval.nights }} 天 · {{ intervalDetail(interval) }}</small>
                          </span>
                        </button>
                      </li>
                    </ul>
                    <p v-else class="capacity-interval-empty">这段时间还没有已配置的档期。</p>
                  </section>

                  <section class="capacity-interval-group" aria-labelledby="unopened-intervals-title">
                    <div class="capacity-interval-head">
                      <h3 id="unopened-intervals-title">可开放区间</h3>
                    </div>
                    <ul v-if="unopenedIntervals.length" class="capacity-interval-list">
                      <li v-for="interval in unopenedIntervals" :key="'gap-' + interval.start">
                        <button type="button" class="capacity-interval" data-state="unopened"
                          :aria-pressed="isIntervalSelected(interval)"
                          :class="{ 'is-selected': isIntervalSelected(interval) }" @click="selectInterval(interval)">
                          <span class="capacity-interval-mark" data-state="unopened" aria-hidden="true"></span>
                          <span class="capacity-interval-copy">
                            <strong>{{ formatRange(interval.start, interval.end) }}</strong>
                            <small>{{ interval.nights }} 天 · 未开放</small>
                          </span>
                        </button>
                      </li>
                    </ul>
                    <p v-else class="capacity-interval-empty">这段时间已经全部开放。</p>
                  </section>
                </div>

                <div class="capacity-months">
                  <article v-for="month in calendars" :key="month.key" class="capacity-month">
                    <header>
                      <h3>{{ month.label }}</h3>
                    </header>
                    <div class="capacity-weekdays" aria-hidden="true"><span v-for="label in weekdays" :key="label">{{ label }}</span></div>
                    <div class="capacity-days" role="group" :aria-label="month.label + '档期'">
                      <template v-for="(cell, cellIndex) in month.cells" :key="cell?.date || 'blank-' + cellIndex">
                        <span v-if="!cell" class="capacity-day is-blank" aria-hidden="true"></span>
                        <button v-else type="button" class="capacity-day"
                          :class="{ 'is-selected': isSelected(cell.date), 'is-range-start': isRangeStart(cell.date), 'is-range-end': isRangeEnd(cell.date), 'is-today': cell.date === today }"
                          :data-state="cell.day?.state || 'unopened'"
                          :disabled="cell.day?.state === 'past' || write.pending.value"
                          :aria-pressed="isSelected(cell.date)"
                          :aria-label="dayAria(cell.day)"
                          :title="dayTitle(cell.day)"
                          @click="selectDay(cell.day)">
                          <span class="capacity-day-number">{{ Number(cell.date.slice(8)) }}</span>
                          <span v-if="cell.day?.state === 'open'" class="capacity-day-note">余{{ cell.day.available }}</span>
                          <span v-else-if="cell.day?.state === 'full'" class="capacity-day-note">满</span>
                          <span v-else-if="cell.day?.state === 'closed'" class="capacity-day-note">0</span>
                        </button>
                      </template>
                    </div>
                  </article>
                </div>
              </section>

              <aside id="capacity-editor" class="capacity-side" aria-labelledby="capacity-editor-title">
                <div class="capacity-editor">
                  <header class="capacity-editor-head">
                    <span class="capacity-editor-icon"><CalendarDays aria-hidden="true" :size="18" /></span>
                    <div>
                      <h2 id="capacity-editor-title">编辑所选档期</h2>
                    </div>
                  </header>

                  <template v-if="selection">
                    <WriteState :error="write.error.value" :notice="write.notice.value" />
                    <div class="capacity-selection">
                      <strong>{{ formatRange(selection.start, selection.end) }}</strong>
                      <span>{{ selectingEnd ? '1 天' : selectionNights + ' 天' }}</span>
                    </div>
                    <p v-if="selectingEnd" class="capacity-selection-note is-pending">已选开始日 {{ formatDayLong(selection.start) }}，请再点一个日期作为结束日；再点同一天可只选 1 天。</p>
                    <p v-else-if="selectedWholeInterval" class="capacity-selection-note">{{ selectedWholeInterval.state === 'unopened' ? '已选中整段可开放区间' : '已选中整段已配置区间' }}</p>
                    <div v-if="selectionKinds > 1" class="capacity-chip-row" aria-live="polite">
                      <span v-if="selectionStats.open" class="capacity-chip" data-state="open">可预约 {{ selectionStats.open }} 天</span>
                      <span v-if="selectionStats.full" class="capacity-chip" data-state="full">已满 {{ selectionStats.full }} 天</span>
                      <span v-if="selectionStats.closed" class="capacity-chip" data-state="closed">容量 0 {{ selectionStats.closed }} 天</span>
                      <span v-if="selectionStats.unopened" class="capacity-chip" data-state="unopened">未开放 {{ selectionStats.unopened }} 天</span>
                    </div>

                    <div class="capacity-presets" role="group" aria-label="快捷选择">
                      <button type="button" :disabled="write.pending.value" @click="selectUpcoming(7)">未来 7 天</button>
                      <button type="button" :disabled="write.pending.value" @click="selectUpcoming(30)">未来 30 天</button>
                      <button type="button" :disabled="!nextGapRange || write.pending.value" @click="selectNextGap">下个空档</button>
                    </div>

                    <fieldset class="capacity-modes" :disabled="write.pending.value">
                      <legend>更新方式</legend>
                      <label class="capacity-mode" :class="{ 'is-active': mode === 'open' }" :data-disabled="selectionStats.unopened === 0 || undefined">
                        <input v-model="mode" type="radio" value="open" :disabled="selectionStats.unopened === 0" />
                        <span><strong>补开未开放日期</strong><small>保留已有容量，只开放缺口</small></span>
                      </label>
                      <label class="capacity-mode" :class="{ 'is-active': mode === 'set' }">
                        <input v-model="mode" type="radio" value="set" />
                        <span><strong>统一设置容量</strong><small>覆盖所选区间的全部日期</small></span>
                      </label>
                    </fieldset>

                    <template v-if="mode === 'set'">
                      <label class="capacity-amount-label" for="capacity-amount">每天容量</label>
                      <div class="capacity-stepper">
                        <button type="button" aria-label="减少容量" @click="decreaseAmount">−</button>
                        <input id="capacity-amount" v-model.number="amount" type="number" inputmode="numeric" min="0" max="2147483647" step="1" />
                        <button type="button" aria-label="增加容量" :disabled="amount >= maxCapacity" @click="increaseAmount">+</button>
                      </div>
                      <p class="capacity-hint">0 表示不可预约；默认容量 {{ service.defaultCapacity }}。</p>
                    </template>

                    <label v-if="service.status !== 'ACTIVE'" class="capacity-enable">
                      <input v-model="enableAfterSave" type="checkbox" :disabled="write.pending.value" />
                      <span>应用后同时启用套餐<small>需未来 30 天内有可售日期</small></span>
                    </label>

                    <button class="button button-primary capacity-apply" type="button" :disabled="!canApply" @click="apply">{{ applyLabel }}</button>
                  </template>
                </div>
              </aside>
            </div>

            <details v-if="selection" class="capacity-details">
              <summary>
                <span class="capacity-details-title">所选区间逐日明细</span>
                <span class="capacity-details-meta">{{ selectionNights }} 天</span>
                <span class="capacity-details-toggle" aria-hidden="true"></span>
                <ChevronDown class="capacity-details-chevron" aria-hidden="true" :size="16" />
              </summary>
              <div class="table-wrap">
                <table>
                  <caption class="capacity-table-caption">所选区间逐日容量</caption>
                  <thead><tr><th scope="col">日期</th><th scope="col">状态</th><th scope="col">容量</th><th scope="col">已占</th><th scope="col">可用</th></tr></thead>
                  <tbody>
                    <tr v-for="day in selectionDays" :key="day.date">
                      <th scope="row">{{ day.date }}</th>
                      <td><span class="capacity-state" :data-state="day.state">{{ stateLabel(day.state) }}</span></td>
                      <td>{{ day.open ? day.capacity : '—' }}</td>
                      <td>{{ day.open ? day.reserved : '—' }}</td>
                      <td>{{ day.open ? day.available : '—' }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </details>

            <div v-if="selection" class="capacity-mobile-bar">
              <div class="capacity-mobile-bar-copy">
                <strong>{{ formatRange(selection.start, selection.end) }}</strong>
                <span v-if="write.error.value" class="is-error">保存失败，请在编辑区查看</span>
                <span v-else-if="write.notice.value">{{ write.notice.value }}</span>
                <span v-else>{{ selectionNights }} 天 · {{ selectingEnd ? '选择结束日' : mode === 'open' ? (selectionStats.unopened ? '默认容量 ' + service.defaultCapacity : '已全部开放') : '设置容量' }}</span>
              </div>
              <button v-if="mode === 'open' && selectionStats.unopened" class="button button-primary" type="button" :disabled="!canApply" @click="apply">{{ selectingEnd ? '请选择结束日' : '补开 ' + selectionStats.unopened + ' 天' }}</button>
              <a v-else class="button button-quiet" href="#capacity-editor">去设置容量</a>
            </div>
          </div>
        </ReadState>
      </template>
    </ReadState>
  </div>
</template>
