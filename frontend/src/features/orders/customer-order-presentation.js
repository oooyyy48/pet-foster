import { formatTime } from '@/shared/lib/fields'

const taskStatuses = new Set(['PENDING_CONFIRMATION', 'AWAITING_PAYMENT', 'REFUND_PENDING'])
const careStatuses = new Set(['CHECKED_IN'])
const upcomingStatuses = new Set(['CONFIRMED'])
const taskPriority = { AWAITING_PAYMENT: 0, PENDING_CONFIRMATION: 1, REFUND_PENDING: 2 }

const byCheckIn = (direction = 1) => (a, b) =>
  direction * (Date.parse(a.checkIn) - Date.parse(b.checkIn) || Number(a.id) - Number(b.id))

export function groupCustomerOrders(items = []) {
  const groups = {
    tasks: [],
    care: [],
    upcoming: [],
    history: [],
  }

  for (const order of items) {
    if (taskStatuses.has(order.status)) groups.tasks.push(order)
    else if (careStatuses.has(order.status)) groups.care.push(order)
    else if (upcomingStatuses.has(order.status)) groups.upcoming.push(order)
    else groups.history.push(order)
  }

  groups.tasks.sort((a, b) =>
    (taskPriority[a.status] - taskPriority[b.status]) || byCheckIn()(a, b))
  groups.care.sort(byCheckIn())
  groups.upcoming.sort(byCheckIn())
  groups.history.sort(byCheckIn(-1))
  return groups
}

export function customerOrderAction(order) {
  switch (order.status) {
    case 'AWAITING_PAYMENT':
      return { label: '去支付', kind: 'detail' }
    case 'PENDING_CONFIRMATION':
      return { label: '查看进度', kind: 'detail' }
    case 'REFUND_PENDING':
      return { label: '查看退款', kind: 'detail' }
    case 'CHECKED_IN':
      return { label: '查看照护', kind: 'health' }
    case 'COMPLETED':
      return { label: '查看记录', kind: 'detail' }
    case 'REJECTED':
    case 'CANCELLED':
    case 'REFUNDED':
      return { label: '重新找机构', kind: 'search' }
    default:
      return { label: '查看详情', kind: 'detail' }
  }
}

export function customerOrderTone(status) {
  if (status === 'AWAITING_PAYMENT' || status === 'REFUND_PENDING') return 'attention'
  if (status === 'PENDING_CONFIRMATION') return 'waiting'
  if (status === 'CONFIRMED' || status === 'CHECKED_IN') return 'live'
  if (status === 'REJECTED') return 'danger'
  return 'neutral'
}

export function customerOrderHint(order) {
  if (order.status === 'AWAITING_PAYMENT' && order.payDeadlineAt) {
    return `请在 ${formatTime(order.payDeadlineAt, order.timeZone)} 前完成支付`
  }
  if (order.status === 'PENDING_CONFIRMATION') return '机构确认后即可继续支付'
  if (order.status === 'REFUND_PENDING') return '退款申请正在审核，进度会通过通知更新'
  if (order.status === 'CHECKED_IN') return '照护记录会在这里持续更新'
  if (order.status === 'CONFIRMED') return '预约已确认，按时送宠物到店即可'
  return ''
}

export function formatStayRange(order) {
  const start = dateParts(order.checkIn)
  const end = dateParts(order.checkOut)
  if (!start || !end) return `${order.checkIn} 至 ${order.checkOut}`
  if (start.month === end.month) return `${start.month}月${start.day}日—${end.day}日`
  return `${start.month}月${start.day}日—${end.month}月${end.day}日`
}

export function petInitial(name) {
  return String(name || '宠').trim().slice(0, 1) || '宠'
}

function dateParts(value) {
  const date = new Date(value + 'T00:00:00Z')
  if (Number.isNaN(date.valueOf())) return null
  return {
    month: new Intl.DateTimeFormat('zh-CN', { month: 'numeric', timeZone: 'UTC' }).format(date).replace(/月$/, ''),
    day: new Intl.DateTimeFormat('zh-CN', { day: 'numeric', timeZone: 'UTC' }).format(date).replace(/日$/, ''),
  }
}
