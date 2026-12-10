<script setup>
import { nextTick, onScopeDispose, ref } from 'vue'
import { ChevronDown, LoaderCircle, MessageCircle, Send } from 'lucide-vue-next'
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
  <details id="order-conversation" class="conversation-card" :open="highlighted || open" @toggle="toggle">
    <summary class="conversation-summary">
      <span class="conversation-icon" aria-hidden="true"><MessageCircle :size="17" /></span>
      <span class="conversation-head-copy">
        <strong>预约沟通</strong>
        <small>{{ open ? '与对方同步寄养细节与接送安排' : '展开查看消息记录或发送留言' }}</small>
      </span>
      <ChevronDown class="conversation-chevron" :size="18" aria-hidden="true" />
    </summary>

    <div class="conversation-body">
      <WriteState :error="error" />
      <div v-if="busy && !loaded" class="conversation-loading" role="status">
        <LoaderCircle class="spin" :size="16" aria-hidden="true" />
        <span>正在读取消息…</span>
      </div>
      <button v-if="more" class="button button-quiet load-older-btn" type="button" :disabled="busy" @click="load(true)">
        {{ busy ? '正在加载…' : '加载较早消息' }}
      </button>
      <p v-if="loaded && !history.length" class="conversation-empty">暂无消息，可直接发送第一条留言。</p>
      <ol v-if="history.length" ref="log" class="order-messages plain-list" aria-label="预约消息" aria-live="polite">
        <li v-for="message in history" :key="message.id" :class="{ own: message.own }">
          <small>{{ message.own ? '我' : '对方' }} · {{ formatTime(message.createdAt, timeZone) }}</small>
          <p>{{ message.content }}</p>
        </li>
      </ol>
      <form class="conversation-compose" @submit.prevent="send">
        <label class="form-field">
          <span class="compose-label">
            <span>消息</span>
            <span class="compose-counter tabular" aria-hidden="true">{{ content.length }} / 1000</span>
          </span>
          <textarea v-model="content" rows="2" maxlength="1000" :disabled="sending" required
            placeholder="输入想确认的寄养细节或到店时间…" />
        </label>
        <WriteState :error="sendError" />
        <div class="compose-actions">
          <button class="button button-primary send-btn" type="submit" :disabled="sending || !content.trim()">
            <Send :size="15" aria-hidden="true" />
            <span>{{ sending ? '正在发送…' : '发送消息' }}</span>
          </button>
        </div>
      </form>
    </div>
  </details>
</template>

<style scoped>
.tabular { font-variant-numeric: tabular-nums; }

.conversation-card {
  padding: clamp(1.05rem, 2.2vw, 1.45rem);
  border-radius: 16px;
  background: var(--surface);
  box-shadow: inset 0 0 0 1px rgb(217 207 193 / .82);
}
.conversation-summary {
  display: flex;
  align-items: center;
  gap: .75rem;
  list-style: none;
  cursor: pointer;
}
.conversation-summary::-webkit-details-marker { display: none; }
.conversation-icon {
  display: grid;
  place-items: center;
  flex: none;
  width: 2.15rem;
  height: 2.15rem;
  border-radius: 10px;
  background: var(--accent-soft);
  color: var(--accent);
}
.conversation-head-copy {
  display: grid;
  flex: 1;
  min-width: 0;
}
.conversation-head-copy strong { font-size: 1.08rem; }
.conversation-head-copy small { margin-top: .1rem; font-size: .84rem; color: var(--muted); }
.conversation-chevron {
  flex: none;
  color: var(--muted);
  transition: transform .26s cubic-bezier(.22, 1, .36, 1), color .15s ease;
}
.conversation-summary:hover .conversation-chevron { color: var(--accent); }
.conversation-card[open] .conversation-chevron { transform: rotate(180deg); }

.conversation-body {
  display: grid;
  gap: .75rem;
  margin-top: .95rem;
  padding-top: .95rem;
  border-top: 1px solid rgb(217 207 193 / .68);
  animation: conv-in .2s ease-out both;
}
.conversation-loading {
  display: inline-flex;
  align-items: center;
  gap: .45rem;
  font-size: .88rem;
  color: var(--muted);
}
.load-older-btn { justify-self: start; min-height: 36px; font-size: .86rem; }
.conversation-empty {
  padding: .9rem 1rem;
  border-radius: 12px;
  background: var(--paper);
  font-size: .88rem;
  color: var(--muted);
}

.order-messages {
  display: grid;
  gap: .65rem;
  max-height: 22rem;
  overflow: auto;
  padding: .65rem .75rem;
  border-radius: 12px;
  background: var(--paper);
  border: 1px solid rgb(217 207 193 / .68);
}
.order-messages li {
  max-width: 85%;
  justify-self: start;
  background: var(--surface);
  border: 1px solid var(--line);
  padding: .55rem .8rem;
  border-radius: 12px;
}
.order-messages li small {
  display: block;
  margin-bottom: .15rem;
  font-size: .76rem;
  color: var(--muted);
}
.order-messages .own {
  justify-self: end;
  background: var(--accent-soft);
  border-color: rgb(56 81 57 / .25);
}
.order-messages p {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  color: var(--ink);
  font-size: .92rem;
}

.conversation-compose { display: grid; gap: .6rem; }
.compose-label {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
}
.compose-counter { font-size: .78rem; font-weight: 400; color: var(--muted); }
.compose-actions { display: flex; justify-content: flex-end; }
.send-btn { gap: .4rem; min-height: 40px; }

.spin { animation: spin .9s linear infinite; }
@keyframes spin { to { rotate: 360deg; } }
@keyframes conv-in { from { opacity: 0; transform: translateY(-4px); } }
@media (prefers-reduced-motion: reduce) {
  .conversation-chevron { transition: none; }
  .conversation-body, .spin { animation: none; }
}
</style>
