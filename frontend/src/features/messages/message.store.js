import { computed, reactive, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { useSessionStore } from '@/features/auth/session.store'
import { useUnreadStore } from '@/features/notifications/unread.store'
import { http } from '@/shared/api/http'
import { requestId } from '@/shared/lib/submission'
import { privateObjectUrl, releasePrivateObjectUrl } from '@/shared/media/download'
import { connectMessages } from './socket'

export const useMessages = defineStore('messages', () => {
  const session = useSessionStore()
  const unread = useUnreadStore()
  const open = ref(false), connected = ref(false), detail = ref(false), loading = ref(false)
  const peers = ref([]), topics = ref([]), peer = ref(null), channel = ref(null)
  const drafts = ref({}), queue = ref([]), error = ref(''), typing = ref(null)
  const change = ref(0), notices = ref(0), target = ref(null)
  const contact = computed(() => peers.value.find(p => p.id === peer.value))
  const topic = computed(() => topics.value.find(t => t.id === channel.value))
  const canChat = computed(() => session.account && session.account.role !== 'ADMIN')
  let publish, fallback, typingTimer, refreshTimer, sequence = 0, syncVersion = 0, lastTyping = 0
  let resync = false
  const acks = new Map()
  const channels = id => http.get('/chat/conversations/' + id + '/channels')
  const list = () => canChat.value ? http.get('/chat/conversations') : []
  function report(reason) { error.value = reason?.message || '同步失败，请重试。' }

  async function sync() {
    if (document.hidden || !session.account || session.account.mustChangePassword) return
    unread.refresh()
    if (!open.value) return
    const version = ++syncVersion
    if (loading.value) { resync = true; return }
    change.value++
    notices.value++
    if (!canChat.value) return
    try {
      const [people, threads] = await Promise.all([list(), peer.value ? channels(peer.value) : []])
      if (version === syncVersion) {
        peers.value = people
        topics.value = threads
      }
    } catch (e) { if (version === syncVersion) report(e) }
  }

  function refresh() {
    if (refreshTimer) return
    refreshTimer = setTimeout(() => {
      refreshTimer = null
      sync()
    }, 35)
  }

  function receive(e) {
    if (e.type === 'TYPING') {
      if (channel.value !== e.channelId) return
      typing.value = e.channelId
      clearTimeout(typingTimer)
      typingTimer = setTimeout(() => { typing.value = null }, 3000)
      return
    }
    if (e.type === 'CHAT_MESSAGE' && typing.value === e.channelId) typing.value = null
    if (e.type === 'ERROR' || e.type === 'CHAT_ACK') {
      const done = acks.get(e.requestId)
      if (done) done(e)
      else if (e.type === 'ERROR') report(e)
    }
    refresh()
  }

  function status(online) {
    connected.value = online
    clearInterval(fallback)
    if (online) error.value = ''
    if (!online) fallback = setInterval(sync, 5000)
    refresh()
  }

  watch(() => session.account && !session.account.mustChangePassword ? session.account.id : null, id => {
    clearInterval(fallback)
    clearTimeout(refreshTimer)
    refreshTimer = null
    resync = false
    clearTimeout(typingTimer)
    sequence++
    syncVersion++
    for (const done of acks.values()) done({ type: 'ERROR', message: '登录已结束' })
    acks.clear()
    open.value = connected.value = detail.value = loading.value = false
    drafts.value = {}
    queue.value = []
    peers.value = []
    topics.value = []
    peer.value = channel.value = target.value = typing.value = null
    error.value = ''
    publish = null
    if (!id) return
    status(false)
    publish = connectMessages(session.current(), receive, status)
  }, { immediate: true, flush: 'sync' })
  document.addEventListener('visibilitychange', sync)
  window.addEventListener('online', sync)
  window.addEventListener('focus', () => {
    session.revalidateStaff()
    if (!connected.value) sync()
  })

  function close() {
    open.value = false
    for (const item of queue.value) if (item.sent) discard(item)
    sequence++
    syncVersion++
    loading.value = false
    error.value = ''
  }

  async function show(options = {}) {
    if (!session.account || session.account.mustChangePassword) return
    const ticket = ++sequence
    syncVersion++
    open.value = true
    loading.value = true
    detail.value = Boolean(options.notifications || options.institutionId || options.orderId || options.conversationId || !canChat.value)
    error.value = ''
    typing.value = null
    target.value = options.messageId || null
    unread.refresh()
    try {
      const direct = options.institutionId || options.orderId ? await http.post('/chat/conversations', options) : options
      if (ticket !== sequence) return
      const people = await list()
      if (ticket !== sequence) return
      peers.value = people
      const next = options.notifications ? null : direct.conversationId || people.find(p => p.unread)?.id ||
        people.find(p => p.id === peer.value)?.id || (unread.notifications ? null : people[0]?.id)
      const threads = next ? await channels(next) : []
      if (ticket !== sequence) return
      const selected = direct.channelId || threads.find(t => t.unread)?.id ||
        threads.find(t => t.id === channel.value)?.id || threads[0]?.id
      topics.value = threads
      peer.value = next
      channel.value = selected || null
      if (next && !selected) error.value = '暂时无法打开这个会话。'
      change.value++
    } catch (e) { if (ticket === sequence) { peer.value = channel.value = null; report(e) } }
    finally {
      if (ticket === sequence) {
        loading.value = false
        if (resync) refresh()
        resync = false
      }
    }
  }

  // The current conversation already contains all its authorized channels.
  // Keep the header mounted while ChatWindow loads history for the new one.
  function switchChannel(id) {
    if (!open.value || loading.value || id === channel.value || !topics.value.some(t => t.id === id)) return
    target.value = typing.value = null
    error.value = ''
    channel.value = id
  }

  function sendTyping() {
    if (Date.now() - lastTyping < 1200) return
    lastTyping = Date.now()
    publish?.({ type: 'TYPING', channelId: channel.value })
  }

  async function markVisible(channelId, messageIds) {
    if (!open.value || document.hidden || channelId !== channel.value) return
    if (!publish?.({ type: 'CHAT_READ', channelId, messageIds })) {
      await http.patch('/chat/channels/' + channelId + '/read', { messageIds })
      refresh()
    }
  }

  async function deliver(item) {
    const { signal } = session.current()
    const { channelId, requestId, content } = item
    item.failed = ''
    try {
      if (item.file && !item.fileId) {
        const data = new FormData()
        data.append('file', item.file)
        data.append('purpose', 'CHAT_IMAGE')
        const result = await http.post('/media', data, { onUploadProgress: e => { item.progress = Math.round((e.progress || 0) * 100) } })
        item.fileId = result.id
      }
      if (signal.aborted) return
      const body = { requestId, content, fileId: item.fileId }
      const ack = await new Promise(resolve => {
        const timer = setTimeout(() => finish(null), 3500)
        function finish(value) {
          clearTimeout(timer)
          acks.delete(requestId)
          resolve(value)
        }
        acks.set(requestId, finish)
        if (!publish?.({ ...body, type: 'CHAT_SEND', channelId })) finish(null)
      })
      if (signal.aborted) return
      if (ack?.type === 'ERROR') throw new Error(ack.message)
      if (!ack) await http.post('/chat/channels/' + channelId + '/messages', body)
      if (signal.aborted) return
      item.sent = true
      if (!open.value || channel.value !== channelId) discard(item)
      refresh()
    } catch (e) { item.failed = e.message || '发送失败' }
  }

  function discard(item) {
    releasePrivateObjectUrl(item.preview)
    queue.value = queue.value.filter(entry => entry.requestId !== item.requestId)
  }

  let chain = Promise.resolve()
  function send(content, file) {
    const item = reactive({ content, file, preview: file && privateObjectUrl(file), channelId: channel.value, requestId: requestId() })
    queue.value.push(item)
    const { signal } = session.current()
    chain = chain.then(() => !signal.aborted && deliver(item))
  }
  return { open, connected, detail, loading, peers, topics, peer, channel, contact, topic, canChat, drafts, queue,
    error, typing, change, notices, target, close, show, switchChannel, sync, refresh, sendTyping, markVisible, send, deliver, discard, report }
})
