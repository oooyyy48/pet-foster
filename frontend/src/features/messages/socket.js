import { Client, ReconnectionTimeMode } from '@stomp/stompjs'
import { apiBase } from '@/shared/api/http'

export function connectMessages(session, receive, status) {
  const url = new URL(apiBase.replace(/\/$/, '') + '/ws', location.href)
  url.protocol = url.protocol === 'https:' ? 'wss:' : 'ws:'
  const client = new Client({
    brokerURL: url.href,
    connectHeaders: { Authorization: 'Bearer ' + session.token },
    reconnectDelay: 1000, maxReconnectDelay: 30000, reconnectTimeMode: ReconnectionTimeMode.EXPONENTIAL,
    heartbeatIncoming: 10000, heartbeatOutgoing: 10000, connectionTimeout: 8000,
    onConnect() {
      client.subscribe('/user/queue/messages', frame => {
        if (!session.signal.aborted) receive(JSON.parse(frame.body))
      })
      status(true)
    },
    onWebSocketClose() { if (!session.signal.aborted) status(false) },
  })
  client.activate()
  session.signal.addEventListener('abort', () => client.deactivate({ force: true }), { once: true })
  return data => {
    if (!client.connected || session.signal.aborted) return false
    try {
      client.publish({ destination: '/app/messages', headers: { 'content-type': 'application/json' }, body: JSON.stringify(data) })
      return true
    } catch { return false }
  }
}
