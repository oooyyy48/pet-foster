<script setup>
import { computed, nextTick, onScopeDispose, ref, shallowRef, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '@/shared/api/api-error'
import { useSessionStore } from '@/features/auth/session.store'
import { requestId } from '@/shared/lib/submission'
import { useRead, useWrite } from '@/shared/composables/request'
import ReadState from '@/shared/ui/ReadState.vue'
import WriteState from '@/shared/ui/WriteState.vue'
import { closeSession, getRun, getSession, messages, sendChat } from './api'
import { mergeMessages, runStatuses } from './labels'
import { useAssistantPending } from './pending'
import MessageList from './MessageList.vue'
import OrderPicker from './OrderPicker.vue'

const props = defineProps({ id: { type: String, required: true } })
const saved = useAssistantPending()
const identity = useSessionStore()
const route = useRoute()
const router = useRouter()
const task = computed(() => saved.turns[props.id])
const session = useRead(() => props.id, getSession, { keepDataOnReload: true })
const first = useRead(() => props.id, (id, signal) => messages(id, 1, signal), { keepDataOnReload: true })
const history = shallowRef([])
const nextPage = ref(2)
const more = computed(() => history.value.length < (first.data.value?.total || 0) && nextPage.value <= 100000)
const run = shallowRef(null)
const runId = ref(task.value?.runId)
const question = ref(task.value?.body.message || '')
const orderId = ref(task.value?.body.orderId || queryOrderId(route.query.orderId))
const pickerRunId = ref('')
const questionField = ref(null)
const closeConfirm = ref(false)
const action = useWrite()
const paging = useWrite()
const pollingError = shallowRef(null)
const active = computed(() => session.data.value?.status === 'ACTIVE')
const status = computed(() => run.value?.run.status || session.data.value?.latestRunStatus)
const live = computed(() => active.value && status.value === 'RUNNING')
const visibleMessages = computed(() => {
  const current = run.value
  if (!current?.answer || history.value.some((item) => item.runId === current.run.id && item.role === 'ASSISTANT')) {
    return history.value
  }
  return [...history.value, { runId: current.run.id, role: 'ASSISTANT', content: current.answer,
    createdAt: current.run.finishedAt, action: current.action, feedback: current.feedback }]
})
const missingRun = computed(() => live.value && !runId.value)
let pollTimer
let controller
const querying = ref(false)
let pollsRemaining = 30

function queryOrderId(value) {
  return typeof value === 'string' && /^[1-9]\d{0,18}$/.test(value) && BigInt(value) <= 9223372036854775807n ? value : ''
}

function bindOrder(id) {
  orderId.value = id
  const query = { ...route.query }
  if (id) query.orderId = id
  else delete query.orderId
  void router.replace({ query })
}

function showOrders(id) {
  if (!active.value || task.value || live.value) return
  pickerRunId.value = id
}

async function selectOrder(order) {
  const original = history.value.find((item) => item.runId === pickerRunId.value && item.role === 'USER')?.content
  const withoutNumbers = original?.replace(/PF-[\da-f]{8}(?:-[\da-f]{4}){3}-[\da-f]{12}/gi, '').trim()
  question.value = withoutNumbers && /[\p{L}\p{N}]/u.test(withoutNumbers) ? withoutNumbers : '查询这笔订单状态'
  bindOrder(order.id)
  pickerRunId.value = ''
  await nextTick()
  questionField.value?.focus()
}

watch(() => [active.value, visibleMessages.value.at(-1)?.runId, visibleMessages.value.at(-1)?.action?.type],
  ([enabled, id, type], [, previousId, previousType]) => {
    if (!enabled || type !== 'CHOOSE_ORDER') pickerRunId.value = ''
    else if (id !== previousId || type !== previousType) showOrders(id)
  })

function refresh() {
  session.reload()
  first.reload()
}

watch(first.data, (page) => {
  if (!page) return
  history.value = mergeMessages(history.value, page.items)
  const latest = page.items[0]?.runId
  if (!task.value && !action.pending.value && latest && latest !== runId.value) {
    stopPolling()
    runId.value = latest
    run.value = null
    pollsRemaining = 30
    queryRun()
  }
})

function display(result) {
  run.value = result
  runId.value = result.run.id
  if (task.value?.body.requestId === result.run.requestId) task.value.runId = result.run.id
  if (result.run.status === 'RUNNING') schedule()
  else {
    if (task.value?.body.requestId === result.run.requestId) {
      delete saved.turns[props.id]
      question.value = ''
    }
    refresh()
  }
}

function schedule() {
  clearTimeout(pollTimer)
  if (!active.value) return
  if (pollsRemaining-- > 0) pollTimer = setTimeout(queryRun, 2000)
  else pollingError.value = new ApiError('RUN_STILL_PENDING', '客服仍在处理。你可以稍后查询本轮结果。')
}

async function queryRun() {
  if (!runId.value || controller) return
  clearTimeout(pollTimer)
  pollingError.value = null
  const request = new AbortController()
  const requestRunId = runId.value
  const sessionSignal = identity.current().signal
  controller = request
  querying.value = true
  try {
    const result = await getRun(props.id, requestRunId, request.signal)
    if (!request.signal.aborted && !sessionSignal.aborted && requestRunId === runId.value) display(result)
  } catch (error) {
    if (!request.signal.aborted && !sessionSignal.aborted) pollingError.value = error
  } finally {
    if (controller === request) {
      controller = undefined
      querying.value = false
    }
  }
}

function stopPolling() {
  clearTimeout(pollTimer)
  controller?.abort()
  controller = undefined
  querying.value = false
}

function retryRun() {
  pollsRemaining = 30
  return queryRun()
}

watch(() => session.data.value?.status, (value) => {
  if (value === 'CLOSED') stopPolling()
  else if (value === 'ACTIVE' && runId.value && (!run.value || live.value)) queryRun()
})
onScopeDispose(stopPolling)

function send() {
  return action.run(async (signal) => {
    const sessionSignal = identity.current().signal
    if (!question.value.trim()) throw new ApiError('MESSAGE_REQUIRED', '请输入要咨询的问题。')
    const body = task.value?.body || { conversationId: props.id, message: question.value.trim(),
      orderId: orderId.value.trim() || undefined, requestId: requestId() }
    saved.turns[props.id] = { body }
    stopPolling()
    pollsRemaining = 30
    runId.value = undefined
    run.value = null
    pollingError.value = null
    try {
      const result = await sendChat(body, signal)
      if (!signal.aborted && !sessionSignal.aborted) display(result)
    } catch (error) {
      if (!sessionSignal.aborted && error.status && error.status < 500) {
        delete saved.turns[props.id]
        if (error.code === 'ASSISTANT_BUSY' || error.code === 'STATE_CONFLICT') {
          refresh()
        }
      }
      throw error
    }
  })
}

function loadMore() {
  return paging.run(async (signal) => {
    const page = await messages(props.id, nextPage.value, signal)
    if (signal.aborted) return
    history.value = mergeMessages(history.value, page.items)
    nextPage.value++
    if (!page.items.length || page.page * page.pageSize >= page.total) nextPage.value = 100001
  })
}

function close() {
  return action.run(async (signal) => {
    try {
      const closed = await closeSession(props.id, signal)
      if (!signal.aborted) {
        session.data.value = closed
        closeConfirm.value = false
      }
    } catch (error) {
      if (error.status === 409) {
        closeConfirm.value = false
        refresh()
      }
      throw error
    }
  }, '会话已关闭。')
}

const lastMessage = ref()
watch(() => {
  const latest = visibleMessages.value.at(-1)
  return latest ? `${latest.runId}-${latest.role}` : null
}, async (id, previous) => {
  if (!id || !previous || !action.pending.value) return
  await nextTick()
  lastMessage.value?.scrollIntoView({ block: 'nearest' })
})
</script>
<template>
  <RouterLink :to="{ name: 'customer-assistant' }">返回客服会话</RouterLink>
  <header class="page-heading" data-page-enter="shell"><h1>AI 客服 · 会话 {{ id }}</h1>
    <div class="actions">
      <button type="button" class="button button-quiet" :disabled="session.pending.value || first.pending.value" @click="refresh">刷新对话</button>
      <button v-if="active && !closeConfirm" type="button" class="button button-quiet" :disabled="action.pending.value || live || !!task" @click="closeConfirm = true">关闭会话</button>
    </div>
  </header>
  <span hidden :data-page-enter-state="session.error.value || first.error.value ? 'settled'
    : session.pending.value || first.pending.value ? 'pending' : 'ready'" />
  <ReadState :pending="session.pending.value && !session.data.value" :error="session.error.value" private-resource @retry="refresh">
    <template v-if="session.data.value">
      <div v-if="closeConfirm && active" class="notice actions">
        <span>关闭后仍可查看对话记录。</span>
        <button class="button button-primary" type="button" :disabled="action.pending.value" @click="close">确认关闭</button>
        <button class="button button-quiet" type="button" @click="closeConfirm = false">返回</button>
      </div>
      <section class="work-section">
        <h2>对话记录</h2>
        <ReadState :pending="first.pending.value && !first.data.value" :error="first.error.value" @retry="first.reload">
          <button v-if="more" class="button button-quiet" type="button" :disabled="paging.pending.value" @click="loadMore">加载更早消息</button>
          <WriteState :error="paging.error.value" />
          <p v-if="!visibleMessages.length">暂无消息。</p>
          <MessageList v-else :items="visibleMessages" :conversation-id="id" page-entrance
            :can-choose="active && !live && !task" @choose-order="showOrders" />
        </ReadState>
        <div ref="lastMessage"></div>
        <p v-if="action.pending.value && !closeConfirm" role="status">正在提交咨询…</p>
        <p v-else-if="status" role="status" class="order-status">{{ runStatuses[status] }}</p>
        <p v-if="status === 'FAILED'">本轮处理失败。你可以重新询问，或通过预约详情办理相关事项。</p>
        <WriteState :error="pollingError" />
        <button v-if="pollingError" class="button button-quiet" type="button" :disabled="querying" @click="retryRun">查询本轮结果</button>
        <button v-if="missingRun" class="button button-quiet" type="button" @click="refresh">刷新运行状态</button>
        <WriteState :error="action.error.value" :notice="action.notice.value" />
      </section>
      <OrderPicker v-if="pickerRunId && active" :key="pickerRunId" @select="selectOrder" @dismiss="pickerRunId = ''" />
      <form v-if="active" class="work-section work-form" @submit.prevent="send">
        <fieldset class="form-reset" :disabled="action.pending.value || live || !!task">
          <div v-if="orderId" class="actions notice">
            <RouterLink :to="{ name: 'customer-order', params: { id: orderId } }">查看已关联的订单</RouterLink>
            <button type="button" class="button button-quiet" @click="bindOrder('')">清除关联</button>
          </div>
          <label class="form-field assistant-field">咨询内容<textarea ref="questionField" v-model="question" required maxlength="1000" rows="3" placeholder="例如：第一次送猫咪寄养，入住前要准备什么？" /></label>
          <button type="submit" class="button button-primary">发送</button>
        </fieldset>
        <button v-if="task && !task.runId && !action.pending.value" type="button" class="button button-primary" @click="send">复查本轮咨询</button>
        <RouterLink class="button button-quiet work-form" :to="{ name: 'customer-orders' }">查看我的预约</RouterLink>
      </form>
      <p v-else class="notice" role="status">该会话已关闭。你仍可查看对话记录。</p>
    </template>
  </ReadState>
</template>
