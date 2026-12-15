import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia, disposePinia, setActivePinia } from 'pinia'
import { useSessionStore } from '@/features/auth/session.store'
import { useMessages } from '@/features/messages/message.store'
import { connectMessages } from '@/features/messages/socket'
import { http } from '@/shared/api/http'

vi.mock('@/features/messages/socket', () => ({ connectMessages: vi.fn() }))
vi.mock('@/shared/api/http', () => ({ http: { get: vi.fn(), post: vi.fn(), patch: vi.fn() } }))

let pinia, session, messages, publish, receive, status
beforeEach(() => {
  vi.useFakeTimers()
  vi.stubGlobal('window', new EventTarget())
  vi.stubGlobal('document', new EventTarget())
  pinia = createPinia()
  setActivePinia(pinia)
  publish = vi.fn(() => true)
  connectMessages.mockImplementation((_, onMessage, online) => {
    receive = onMessage
    status = online
    return publish
  })
  http.get.mockImplementation(async path => {
    if (path.endsWith('/unread-count')) return { count: 1, notifications: 0, chat: 1 }
    if (path.endsWith('/channels')) return [{ id: '21' }, { id: '22', unread: 1 }]
    return [{ id: '1' }, { id: '2', unread: 1 }]
  })
  session = useSessionStore()
  session.account = { id: '10', role: 'CUSTOMER' }
  messages = useMessages()
  status(true)
})
afterEach(() => {
  session.clear()
  disposePinia(pinia)
  vi.clearAllTimers()
  vi.useRealTimers()
  vi.unstubAllGlobals()
  vi.resetAllMocks()
})

it('prefers an explicit channel over unread and ignores late responses after switching', async () => {
  await messages.show()
  expect([messages.peer, messages.channel]).toEqual(['2', '22'])
  const stale = Promise.withResolvers()
  http.get.mockImplementationOnce(async () => ({ count: 0 })).mockImplementationOnce(() => stale.promise)
  const first = messages.show({ conversationId: '1' })
  await messages.show({ conversationId: '2', channelId: '21' })
  stale.resolve([{ id: '1' }])
  await first
  expect([messages.peer, messages.channel]).toEqual(['2', '21'])
})

it('keeps drafts on close and discards them and delayed sends on logout', async () => {
  await messages.show()
  messages.drafts['22'] = '草稿'
  messages.send('稍后发送')
  messages.close()
  expect(messages.drafts['22']).toBe('草稿')
  session.clear()
  await vi.advanceTimersByTimeAsync(5000)
  expect(messages.queue).toEqual([])
  expect(messages.drafts).toEqual({})
  expect(publish).not.toHaveBeenCalled()
  expect(http.post).not.toHaveBeenCalled()
})

it('reuses the original request id on a missing ACK, with no HTTP resend after a timely ACK', async () => {
  await messages.show()
  messages.send('已确认')
  await vi.advanceTimersByTimeAsync(1)
  receive({ type: 'CHAT_ACK', requestId: publish.mock.calls[0][0].requestId })
  messages.send('确认丢失')
  await vi.advanceTimersByTimeAsync(3600)
  expect(http.post).toHaveBeenCalledTimes(1)
  expect(http.post).toHaveBeenCalledWith('/chat/channels/22/messages', expect.objectContaining({
    requestId: publish.mock.calls[1][0].requestId, content: '确认丢失',
  }))
})

it('polls only while disconnected and never submits background reads', async () => {
  await messages.show()
  await vi.advanceTimersByTimeAsync(200)
  http.get.mockClear()
  await vi.advanceTimersByTimeAsync(35000)
  expect(http.get).not.toHaveBeenCalled()
  status(false)
  await vi.advanceTimersByTimeAsync(100)
  http.get.mockClear()
  await vi.advanceTimersByTimeAsync(5000)
  expect(http.get).toHaveBeenCalledWith('/chat/conversations')
  status(true)
  document.hidden = true
  await messages.markVisible('22', ['101'])
  expect(publish).not.toHaveBeenCalled()
  document.hidden = false
  await vi.advanceTimersByTimeAsync(100)
  http.get.mockClear()
  await vi.advanceTimersByTimeAsync(35000)
  expect(http.get).not.toHaveBeenCalled()
})

it('switches only within the current conversation and retains the draft without reloading the contact list', async () => {
  await messages.show({ conversationId: '2', channelId: '22', messageId: '90' })
  messages.drafts['22'] = '记录照护习惯'
  receive({ type: 'TYPING', channelId: '22' })
  http.get.mockClear()
  messages.switchChannel('999')
  expect([messages.channel, messages.target, messages.typing]).toEqual(['22', '90', '22'])
  messages.switchChannel('21')
  expect([messages.channel, messages.target, messages.typing]).toEqual(['21', null, null])
  messages.switchChannel('22')
  expect(messages.drafts[messages.channel]).toBe('记录照护习惯')
  expect(http.get).not.toHaveBeenCalled()
})
