<script setup>
import { computed, nextTick, onBeforeUnmount, ref, useId, watch } from 'vue'
import { CalendarDays, Check, ChevronDown, MessagesSquare, PawPrint } from 'lucide-vue-next'
import { orderStatuses } from '@/features/orders/status'
import { useMessages } from './message.store'

const store = useMessages()
const listId = useId()
const root = ref(), trigger = ref(), list = ref()
const expanded = ref(false), activeId = ref(null)
const current = computed(() => store.topic)
const choices = computed(() => [
  ...store.topics.filter(t => !t.orderId),
  ...store.topics.filter(t => t.orderId),
])
const canSwitch = computed(() => choices.value.length > 1)
const otherUnread = computed(() => choices.value.reduce((sum, t) =>
  sum + (t.id === store.channel ? 0 : Number(t.unread || 0)), 0))

function dates(topic) {
  const start = topic.start, end = topic.end
  const sameYear = start.slice(0, 4) === end.slice(0, 4)
  const short = date => date.slice(5).replace('-', '/')
  if (!sameYear) return start + ' – ' + end
  const year = start.slice(0, 4)
  const prefix = year === String(new Date().getFullYear()) ? '' : year + '/'
  return prefix + short(start) + ' – ' + short(end)
}
function describe(t) {
  const name = t.orderId
    ? [t.pet, t.start + ' 至 ' + t.end, orderStatuses[t.status], '订单 #' + t.orderId].join('，')
    : '日常咨询'
  return name + (t.unread ? '，' + t.unread + ' 条未读' : '')
}
function highlight(id) {
  activeId.value = id
  nextTick(() => list.value?.querySelector('.is-active')?.scrollIntoView({ block: 'nearest' }))
}
function open() {
  if (!canSwitch.value) return
  expanded.value = true
  trigger.value.focus({ preventScroll: true })
  highlight(store.channel)
}
function close() {
  expanded.value = false
  activeId.value = null
}
function choose(id) {
  close()
  trigger.value.focus({ preventScroll: true })
  store.switchChannel(id)
}
function handleKey(event) {
  if (!canSwitch.value || event.isComposing) return
  const key = event.key
  if (key === 'Tab') return close()
  if (key === 'Escape' && expanded.value) {
    event.preventDefault()
    event.stopPropagation()
    close()
    return
  }
  if (expanded.value && (key === 'Enter' || key === ' ')) {
    event.preventDefault()
    choose(activeId.value)
    return
  }
  if (!['ArrowDown', 'ArrowUp', 'Home', 'End'].includes(key)) return
  event.preventDefault()
  if (!expanded.value) open()
  const items = choices.value
  const index = items.findIndex(t => t.id === activeId.value)
  const last = items.length - 1
  const next = key === 'Home' ? 0 : key === 'End' ? last : index + (key === 'ArrowDown' ? 1 : -1)
  highlight(items[Math.min(last, Math.max(0, next))].id)
}
function outside(event) {
  if (!root.value.contains(event.target)) close()
}
watch(expanded, visible => {
  if (visible) document.addEventListener('pointerdown', outside, true)
  else document.removeEventListener('pointerdown', outside, true)
})
onBeforeUnmount(() => document.removeEventListener('pointerdown', outside, true))
watch(choices, items => {
  if (!expanded.value) return
  if (!canSwitch.value) close()
  else if (!items.some(t => t.id === activeId.value)) highlight(store.channel)
})
</script>

<template>
  <div ref="root" class="channel-picker">
    <button ref="trigger" type="button" class="channel-trigger" role="combobox"
      :aria-label="'切换预约，当前为' + describe(current) + (otherUnread ? '，其他会话 ' + otherUnread + ' 条未读' : '')"
      :title="describe(current)" :disabled="!canSwitch" :aria-expanded="expanded"
      :aria-controls="expanded ? listId : undefined" :aria-activedescendant="expanded ? listId + '-' + activeId : undefined"
      @click="expanded ? close() : open()" @keydown="handleKey" @blur="close">
      <component :is="current.orderId ? CalendarDays : MessagesSquare" :size="16" aria-hidden="true" />
      <strong>{{ current.orderId ? current.pet : '日常咨询' }}</strong>
      <template v-if="current.orderId">
        <span class="channel-dates">{{ dates(current) }}</span>
        <span class="channel-status" :data-status="current.status">{{ orderStatuses[current.status] }}</span>
      </template>
      <span v-if="otherUnread" class="channel-dot" aria-hidden="true"></span>
      <ChevronDown v-if="canSwitch" class="channel-chevron" :size="16" aria-hidden="true" />
    </button>

    <Transition name="channel-drop" @before-leave="el => el.inert = true">
      <div v-if="expanded" :id="listId" ref="list" class="channel-options" role="listbox" tabindex="-1" aria-label="聊天频道"
        @mousedown.prevent>
        <template v-for="(item, index) in choices" :key="item.id">
          <div v-if="item.orderId && !choices[index - 1]?.orderId" class="channel-heading" aria-hidden="true">预约聊天</div>
          <div :id="listId + '-' + item.id" role="option" class="channel-option" :aria-label="describe(item)"
            :class="{ 'is-active': activeId === item.id }" :aria-selected="store.channel === item.id"
            :title="describe(item)" @click="choose(item.id)">
            <span class="channel-symbol" aria-hidden="true">
              <component :is="item.orderId ? PawPrint : MessagesSquare" :size="18" />
            </span>
            <div class="channel-info">
              <div class="channel-name">
                <strong>{{ item.orderId ? item.pet : '日常咨询' }}</strong>
                <span v-if="item.orderId" class="channel-status" :data-status="item.status">{{ orderStatuses[item.status] }}</span>
              </div>
              <small v-if="item.orderId">{{ dates(item) }} <span>·</span> #{{ item.orderId }}</small>
            </div>
            <span v-if="item.unread" class="mc-badge">{{ item.unread > 99 ? '99+' : item.unread }}</span>
            <Check v-if="store.channel === item.id" class="channel-check" :size="18" :stroke-width="2.6" aria-hidden="true" />
          </div>
        </template>
      </div>
    </Transition>
  </div>
</template>

<style scoped>
.channel-picker { position: relative; margin-top: 5px; }
.mc .channel-trigger {
  display: flex;
  max-width: 100%;
  min-height: 34px;
  padding: 4px 9px;
  gap: 8px;
  border: 1px solid #dce5d7;
  border-radius: 10px;
  background: #f2f6ee;
  color: var(--mc-leaf);
  font-size: 13px;
  white-space: nowrap;
}
.mc .channel-trigger:disabled { opacity: 1; padding-inline: 0; border-color: transparent; background: transparent; }
.mc .channel-trigger:is(:hover:not(:disabled), [aria-expanded=true]) { background: var(--mc-light); border-color: #abc0a5; }
.mc .channel-trigger:focus-visible { outline: 2px solid #62805b; outline-offset: 2px; }
.channel-picker svg { flex: none; }
.channel-picker strong { font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.channel-dates { font-variant-numeric: tabular-nums; overflow: hidden; text-overflow: ellipsis; flex: none; max-width: 46%; }
.channel-trigger strong { min-width: min(2em, 30%); }
.channel-dot { width: 7px; height: 7px; border-radius: 50%; background: #b4412e; flex: none; }
.channel-chevron { transition: transform 160ms ease; }
[aria-expanded=true] .channel-chevron { transform: rotate(180deg); }
.channel-options {
  position: absolute;
  top: calc(100% + 7px);
  left: 0;
  z-index: 3;
  width: 336px;
  max-height: min(390px, 86dvh - 110px);
  padding: 6px;
  overflow-y: auto;
  overscroll-behavior: contain;
  scroll-padding-block: 6px;
  scrollbar-width: thin;
  scrollbar-color: #c4cdbf transparent;
  background: var(--mc-surface);
  border: 1px solid var(--mc-border);
  border-radius: 16px;
  box-shadow: 0 12px 32px #22371e1a, 0 2px 6px #22371e0d;
  transform-origin: top left;
}
.channel-heading {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 11px 12px 5px;
  color: var(--mc-muted);
  font-size: 12px;
}
.channel-heading::after { content: ''; flex: 1; height: 1px; background: var(--mc-border); }
.channel-option {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 10px 12px;
  border-radius: 11px;
  cursor: pointer;
  font-size: 14px;
  transition: background-color 140ms;
}
.channel-option + .channel-option { margin-top: 2px; }
.channel-option:hover { background: #f3f2eb; }
.channel-option[aria-selected=true] { background: var(--mc-light); color: var(--mc-leaf); }
.channel-trigger:focus-visible + .channel-options .is-active { outline: 2px solid #62805b; outline-offset: -2px; }
.mc .channel-trigger[aria-expanded=true]:focus-visible { outline: none; }
.channel-symbol {
  display: grid;
  place-items: center;
  flex: none;
  width: 34px;
  height: 34px;
  border-radius: 11px;
  background: #f3efe5;
  color: #776349;
}
[aria-selected=true] .channel-symbol { background: var(--mc-leaf); color: white; }
.channel-info { flex: 1; min-width: 0; }
.channel-name { display: flex; align-items: center; gap: 8px; }
.channel-name strong { white-space: normal; overflow-wrap: anywhere; text-wrap: balance; }
.channel-info small { display: block; margin-top: 3px; font-variant-numeric: tabular-nums; overflow-wrap: anywhere; }
.channel-info small span { margin: 0 3px; }
.channel-status { flex: none; font-weight: 500; font-size: 12px; line-height: 20px; padding-inline: 7px; border-radius: 6px; background: #e0ebdc; color: #365a36; }
.channel-status:is([data-status=CANCELLED], [data-status=REFUNDED], [data-status=REJECTED]) { background: #edebe6; color: #655f56; }
.channel-status:is([data-status=PENDING_CONFIRMATION], [data-status=AWAITING_PAYMENT], [data-status=REFUND_PENDING]) { background: #faebd5; color: #895018; }
.channel-drop-enter-active, .channel-drop-leave-active { transition: opacity 140ms ease, transform 160ms ease; }
.channel-drop-leave-active { pointer-events: none; transition-duration: 110ms; }
.channel-drop-enter-from, .channel-drop-leave-to { opacity: 0; transform: translateY(-4px) scale(.985); }
@media (max-width: 767px) {
  .mc .channel-trigger { min-height: 40px; gap: 6px; padding-inline: 8px; }
  .channel-options { left: clamp(-34px, (100% - 336px) / 2, 0px); width: min(336px, 100vw - 28px); max-height: min(410px, 100dvh - 120px); }
}
@media (max-width: 410px) {
  .channel-picker:has(.channel-dates) { margin-inline: -32px; }
  .channel-picker:has(.channel-dates) .channel-options { left: max(-2px, (100% - 336px) / 2); }
  .mc .channel-trigger:has(.channel-dates) { width: 100%; }
  .channel-trigger:has(.channel-dates) strong { margin-right: auto; }
}
@media (max-width: 365px) {
  .mc .channel-trigger { gap: 5px; font-size: 12px; }
  .channel-trigger:has(.channel-dates) > svg:first-child { display: none; }
  .channel-option { padding-inline: 9px; gap: 8px; }
}
</style>
