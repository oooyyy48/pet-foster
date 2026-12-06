<script setup>
import { nextTick, onScopeDispose, ref } from 'vue'
import { formatTime } from '@/shared/lib/fields'
import { submission } from '@/shared/lib/submission'
import { apiBase } from '@/shared/api/http'
import { useSessionStore } from '@/features/auth/session.store'
import WriteState from '@/shared/ui/WriteState.vue'
import { listOrderMessages, sendOrderMessage } from './api'

const props = defineProps({ id: { type: String, required: true }, timeZone: { type: String, required: true }, highlighted: Boolean })
const open = ref(false)
const history = ref([])
const loaded = ref(false)
const more = ref(false)
const busy = ref(false)
const sending = ref(false)
const content = ref('')
const error = ref(null)
const sendError = ref(null)
const log = ref(null)
const attempt = submission()
const lifetime = new AbortController()
const session = useSessionStore()
let timer
let stream

async function load(older = false) {
  if (busy.value || !open.value || document.hidden || lifetime.signal.aborted) return
  busy.value = true
  try {
    const current = history.value
    const params = older ? { before: current[0].id } : loaded.value && current.length ? { after: current.at(-1).id } : {}
    const rows = await listOrderMessages(props.id, params, lifetime.signal)
    const keepBottom = !older && (!loaded.value || (log.value && log.value.scrollHeight - log.value.scrollTop - log.value.clientHeight < 60))
    history.value = older ? [...rows, ...current] : [...current, ...rows]
    if (older || !loaded.value) more.value = rows.length === 50
    loaded.value = true
    error.value = null
    if (keepBottom && rows.length) {
      await nextTick()
      if (log.value) log.value.scrollTop = log.value.scrollHeight
    }
  } catch (failure) {
    if (!lifetime.signal.aborted) error.value = failure
  } finally {
    busy.value = false
  }
}

async function listen(controller) {
  const active = session.current()
  if (!active.token || document.hidden) return
  const signal = AbortSignal.any([controller.signal, active.signal])
  try {
    const response = await fetch(`${apiBase.replace(/\/$/, '')}/order-conversations/${props.id}/messages/events`, {
      signal, headers: { Authorization: `Bearer ${active.token}`, Accept: 'text/event-stream' },
    })
    if (response.status === 401) session.invalidate(active.version)
    if (!response.ok || !response.headers.get('content-type')?.startsWith('text/event-stream')) return
    const reader = response.body.getReader()
    try {
      while (!(await reader.read()).done && !signal.aborted) load()
    } finally {
      reader.releaseLock()
    }
  } catch {
    // Cursor reads continue when a proxy or network interrupts the push connection.
  } finally {
    if (stream === controller) stream = undefined
  }
}

function refresh() {
  if (!open.value || document.hidden) return
  load()
  if (!stream) {
    stream = new AbortController()
    listen(stream)
  }
}

function toggle(event) {
  open.value = event.target.open
  clearInterval(timer)
  stream?.abort()
  stream = undefined
  if (open.value) {
    refresh()
    timer = setInterval(refresh, 3000)
  }
}

async function send() {
  if (!content.value.trim() || sending.value) return
  sending.value = true
  sendError.value = null
  try {
    await sendOrderMessage(props.id, attempt.for({ content: content.value.trim() }), lifetime.signal)
    content.value = ''
    attempt.clear()
    await load()
  } catch (failure) {
    if (!lifetime.signal.aborted) sendError.value = failure
  } finally {
    sending.value = false
  }
}

onScopeDispose(() => {
  clearInterval(timer)
  stream?.abort()
  lifetime.abort()
})
</script>

<template>
  <details id="order-conversation" class="work-section" :open="highlighted || open" @toggle="toggle">
    <summary>预约沟通</summary>
    <WriteState :error="error" />
    <button v-if="more" class="button button-quiet" type="button" :disabled="busy" @click="load(true)">加载较早消息</button>
    <p v-if="loaded && !history.length">暂无消息。</p>
    <ol v-if="history.length" ref="log" class="order-messages plain-list" aria-label="预约消息" aria-live="polite">
      <li v-for="message in history" :key="message.id" :class="{ own: message.own }">
        <small>{{ message.own ? '我' : '对方' }} · {{ formatTime(message.createdAt, timeZone) }}</small>
        <p>{{ message.content }}</p>
      </li>
    </ol>
    <form class="work-form" @submit.prevent="send">
      <label class="form-field">消息<textarea v-model="content" rows="2" maxlength="1000" :disabled="sending" required /></label>
      <WriteState :error="sendError" />
      <button class="button button-primary" type="submit" :disabled="sending || !content.trim()">{{ sending ? '正在发送…' : '发送消息' }}</button>
    </form>
  </details>
</template>

<style scoped>
summary { cursor: pointer; font-size: 1.15rem; font-weight: 650; }
.order-messages { display: grid; gap: .65rem; max-height: 22rem; overflow: auto; padding: .5rem 0; }
.order-messages li { max-width: 85%; justify-self: start; background: var(--surface); border: 1px solid var(--line); padding: .55rem .8rem; border-radius: .6rem; }
.order-messages .own { justify-self: end; background: var(--accent-soft); }
.order-messages p { white-space: pre-wrap; overflow-wrap: anywhere; }
</style>
