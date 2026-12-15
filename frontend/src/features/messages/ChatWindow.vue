<script setup>
import { computed, nextTick, onMounted, onScopeDispose, ref, watch } from 'vue'
import { ArrowDown, MessagesSquare } from 'lucide-vue-next'
import { http } from '@/shared/api/http'
import { formatTime } from '@/shared/lib/fields'
import { useMessages } from './message.store'
import ChatComposer from './ChatComposer.vue'
import MessageBubble from './MessageBubble.vue'

const store = useMessages()
const channel = store.channel, anchor = store.target || store.topic.firstUnread
const divider = store.topic.firstUnread
const log = ref(), rows = ref([]), pending = ref(true), older = ref(false), away = ref(false), more = ref(false)
const controller = new AbortController()
const newer = ref(false)
const pageSize = 50, maxRows = 150
const outbox = computed(() => store.queue.filter(i => i.channelId === channel && !rows.value.some(m => m.requestId === i.requestId)))
const get = params => http.get('/chat/channels/' + channel + '/messages', { params, signal: controller.signal })
let reading, busy = false, again = false, attached = true
const seen = new Set()
function inspect() {
  if (!log.value || document.hidden || !store.open || !attached) return
  const rect = log.value.getBoundingClientRect()
  if (!rect.height || !rect.width) return
  for (const node of log.value.querySelectorAll('[data-unread]')) {
    const box = node.getBoundingClientRect()
    if (box.height && box.top < rect.bottom - 5 && box.bottom > rect.top + 5) seen.add(node.dataset.unread)
  }
  if (!seen.size || reading) return
  reading = setTimeout(async () => {
    reading = null
    const ids = [...seen].slice(0,100)
    seen.clear()
    if (!attached || document.hidden || !log.value?.clientHeight || document.querySelector('.mc-preview[open]')) return
    try { await store.markVisible(channel, ids) } catch (e) { store.report(e) }
  }, 160)
}
function scroll() {
  const el = log.value
  if (!el) return
  away.value = el.scrollHeight - el.scrollTop - el.clientHeight > 65
  if (!away.value) more.value = false
  if (el.scrollTop < 6 && older.value) loadOlder()
  else if (!away.value && newer.value) loadNewer()
  inspect()
}
async function latest() {
  if (newer.value) {
    if (busy) return
    busy = true
    try {
      rows.value = await get({})
      older.value = rows.value.length === pageSize
      newer.value = false
      reconcile()
    } catch (e) {
      if (attached) store.report(e)
      return
    } finally { finish() }
  }
  await bottom()
}
async function bottom() {
  await nextTick()
  if (log.value) log.value.scrollTop = log.value.scrollHeight
  more.value = false
  inspect()
}
async function loadOlder() {
  if (busy || !rows.value.length || !older.value) return
  busy = true
  try {
    const extra = await get({ before: rows.value[0].id })
    if (!attached) return
    const first = log.value.querySelector('[data-id]')
    const top = first.getBoundingClientRect().top
    older.value = extra.length === pageSize
    rows.value.unshift(...extra)
    if (rows.value.length > maxRows) {
      rows.value.length = maxRows
      newer.value = true
    }
    await nextTick()
    if (log.value) log.value.scrollTop += first.getBoundingClientRect().top - top
    inspect()
  } catch (e) { if (attached) store.report(e) }
  finally { finish() }
}
async function loadNewer() {
  if (busy || !rows.value.length || !newer.value) return
  busy = true
  try {
    const extra = await get({ after: rows.value.at(-1).id })
    if (!attached) return
    const last = log.value.querySelectorAll('[data-id]')[rows.value.length - 1]
    const top = last.getBoundingClientRect().top
    newer.value = extra.length === pageSize
    rows.value.push(...extra)
    if (rows.value.length > maxRows) {
      rows.value.splice(0, rows.value.length - maxRows)
      older.value = true
    }
    reconcile()
    await nextTick()
    if (log.value) log.value.scrollTop += last.getBoundingClientRect().top - top
    inspect()
  } catch (e) { if (attached) store.report(e) }
  finally { finish() }
}
function reconcile() {
  const requests = new Set(rows.value.map(row => row.requestId))
  for (const item of store.queue) {
    if (item.channelId === channel && requests.has(item.requestId)) store.discard(item)
  }
}
function finish() {
  busy = false
  if (again && attached) { again = false; sync() }
}
async function sync() {
  if (busy) { again = true; return }
  busy = true
  try {
    const first = pending.value
    const previous = rows.value.at(-1)?.id
    const start = rows.value[0]?.id
    const batch = first && anchor ? await get({ around: anchor }) : await get(start ? { after: String(BigInt(start) - 1n) } : {})
    if (first || !start) {
      older.value = first && anchor ? batch.findIndex(m => m.id === anchor) >= 15 : batch.length === pageSize
      newer.value = Boolean(first && anchor && batch.filter(m => BigInt(m.id) >= BigInt(anchor)).length === 35)
    } else {
      // Refresh receipts and recalls in a bounded window. Never download an entire
      // channel just to jump to an old search hit or the first unread message.
      const limit = newer.value ? rows.value.length : maxRows
      let full = batch.length === pageSize
      while (full && batch.length <= limit && attached) {
        const extra = await get({ after: batch.at(-1).id })
        batch.push(...extra)
        full = extra.length === pageSize
      }
      if (!newer.value && !away.value && batch.length > limit) {
        batch.splice(0, batch.length - limit)
        older.value = true
        newer.value = full
      } else {
        newer.value = batch.length > limit
        if (newer.value) batch.length = limit
      }
    }
    if (!attached) return
    const pinned = !away.value && !newer.value
    rows.value = batch
    pending.value = false
    reconcile()
    await nextTick()
    const node = first && anchor && log.value?.querySelector('[data-id="' + anchor + '"]')
    if (node) {
      const area = log.value.getBoundingClientRect()
      log.value.scrollTop += node.getBoundingClientRect().top - area.top - area.height / 3
    }
    else if (pinned) await bottom()
    else if (!first && previous !== batch.at(-1)?.id) more.value = true
    inspect()
  } catch (e) { if (attached) store.report(e) }
  finally { finish() }
}
watch(() => store.change, sync)
watch(() => store.detail, () => nextTick(inspect))
let observer
onMounted(() => {
  observer = new ResizeObserver(inspect)
  observer.observe(log.value)
  log.value.addEventListener('close', inspect, true)
  document.addEventListener('visibilitychange', inspect)
  sync()
})
onScopeDispose(() => {
  attached = false
  observer?.disconnect()
  clearTimeout(reading)
  controller.abort()
  document.removeEventListener('visibilitychange', inspect)
})
</script>

<template>
  <div ref="log" class="mc-scroll mc-log" role="log" aria-label="聊天记录" aria-live="polite" @scroll.passive="scroll">
    <div v-if="pending" class="mc-empty">正在读取消息…</div>
    <div v-else-if="!rows.length && !outbox.length" class="mc-empty"><MessagesSquare :size="32" />{{ store.topic.orderId ? '和对方确认照护细节与接送时间吧' : '可以在这里咨询寄养安排' }}</div>
    <button v-if="older" class="mc-older" type="button" @click="loadOlder">加载较早消息</button>
    <div v-for="(row, i) in rows" :key="row.id" :data-id="row.id" :class="{ 'mc-target': store.target === row.id }"
      :data-unread="!row.own && !row.read && !row.recalled ? row.id : undefined">
      <div v-if="!i || Date.parse(row.createdAt) - Date.parse(rows[i-1].createdAt) > 300000" class="mc-time">{{ formatTime(row.createdAt, 'Asia/Shanghai') }}</div>
      <div v-if="divider === row.id" class="mc-divider">以下是新消息</div>
      <MessageBubble :row="row" />
    </div>
    <div v-for="item in outbox" :key="item.requestId" class="mc-line own">
      <img v-if="item.preview" class="mc-photo" :src="item.preview" alt="待发送图片" />
      <div v-else class="mc-bubble">{{ item.content }}</div>
      <div v-if="item.failed" class="mc-meta" role="alert">{{ item.failed }}
        <button type="button" @click="store.deliver(item)">重试</button><button type="button" @click="store.discard(item)">移除</button>
      </div>
      <small v-else>{{ item.sent ? '已发送' : item.progress ? '上传 ' + item.progress + '%' : '发送中…' }}</small>
    </div>
    <button v-if="newer" class="mc-older" type="button" @click="loadNewer">加载后续消息</button>
    <button v-if="away || newer" type="button" class="mc-jump" @click="latest"><ArrowDown :size="15" />{{ more ? '有新消息' : '回到底部' }}</button>
  </div>
  <ChatComposer @sent="latest" />
</template>
