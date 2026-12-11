import { dateInZone, formatTime } from '@/shared/lib/fields'

/** Segment keys accepted by `GET /institution/customers?segment=`. */
export const segments = {
  ALL: '全部客户',
  FOLLOW_UP: '待确认',
  ACTIVE: '进行中',
  RETURNING: '回头客',
}

export const activeStatuses = ['PENDING_CONFIRMATION', 'AWAITING_PAYMENT', 'CONFIRMED', 'CHECKED_IN', 'REFUND_PENDING']

const statusTones = {
  PENDING_CONFIRMATION: 'warn',
  AWAITING_PAYMENT: 'warn',
  CONFIRMED: 'care',
  CHECKED_IN: 'care',
  COMPLETED: 'done',
  REFUND_PENDING: 'refund',
  REFUNDED: 'refund',
  REJECTED: 'muted',
  CANCELLED: 'muted',
}
export const statusTone = status => statusTones[status] || 'muted'

export function displayName(customer) {
  return customer?.nickname?.trim() || '宠物主人'
}

export function initialOf(name) {
  return Array.from((name || '').trim() || '客')[0]
}

/** Stable, low-contrast avatar tint so neighbouring rows are easy to tell apart. */
export function avatarHue(id) {
  const digits = String(id ?? '')
  let sum = 0
  for (const digit of digits) sum += digit.charCodeAt(0)
  return sum % 5
}

/** Short status flags for one customer, ordered by how soon the institution must act. */
export function customerFlags(customer) {
  const flags = []
  if (customer.pendingOrders > 0) flags.push({ key: 'pending', tone: 'warn', label: `${customer.pendingOrders} 笔待确认` })
  if (customer.inCareOrders > 0) flags.push({ key: 'care', tone: 'care', label: `${customer.inCareOrders} 只在店` })
  const otherActive = (customer.activeOrders || 0) - (customer.pendingOrders || 0) - (customer.inCareOrders || 0)
  if (otherActive > 0) flags.push({ key: 'active', tone: 'active', label: `${otherActive} 笔进行中` })
  if (customer.orders > 1) flags.push({ key: 'loyal', tone: 'loyal', label: '回头客' })
  return flags
}

const dayMs = 86_400_000
const dayNumber = date => Date.parse(date + 'T00:00:00Z') / dayMs

/** "今天" / "昨天" / "3 天前" / "11月2日" / "2025年11月2日", measured in the institution's time zone. */
export function relativeDay(value, timeZone, now = new Date()) {
  if (!value) return ''
  const then = new Date(value)
  const gap = dayNumber(dateInZone(timeZone, now)) - dayNumber(dateInZone(timeZone, then))
  if (gap <= 0) return '今天'
  if (gap === 1) return '昨天'
  if (gap < 7) return `${gap} 天前`
  const sameYear = dateInZone(timeZone, now).slice(0, 4) === dateInZone(timeZone, then).slice(0, 4)
  return new Intl.DateTimeFormat('zh-CN', {
    timeZone, month: 'long', day: 'numeric', ...(sameYear ? {} : { year: 'numeric' }),
  }).format(then)
}

export const absoluteTime = (value, timeZone) => formatTime(value, timeZone)

/** Splits a stay date for the timeline's date column. */
export function stayDate(date) {
  const [year, month, day] = (date || '').split('-')
  return year ? { year, label: `${Number(month)}月${Number(day)}日` } : { year: '', label: '' }
}

const followUpOrder = ['PENDING_CONFIRMATION', 'CHECKED_IN', 'CONFIRMED', 'REFUND_PENDING', 'AWAITING_PAYMENT']

/** Orders from one history page that are still under way, most urgent first. */
export function followUps(orders) {
  return orders.filter(order => activeStatuses.includes(order.status))
    .sort((a, b) => followUpOrder.indexOf(a.status) - followUpOrder.indexOf(b.status)
      || String(a.checkIn).localeCompare(String(b.checkIn)))
}

/** One line of context explaining why an under-way order matters now. */
export function followUpContext(order, timeZone) {
  const zone = order.timeZone || timeZone
  switch (order.status) {
    case 'PENDING_CONFIRMATION':
      return order.confirmationDeadlineAt ? `请在 ${formatTime(order.confirmationDeadlineAt, zone)} 前接单` : '等待你确认接单'
    case 'AWAITING_PAYMENT':
      return order.payDeadlineAt ? `等待客户付款，${formatTime(order.payDeadlineAt, zone)} 截止` : '等待客户付款'
    case 'CONFIRMED':
      return order.checkIn === dateInZone(zone) ? '今天入住' : `${order.checkIn} 入住`
    case 'CHECKED_IN':
      return order.checkOut <= dateInZone(zone) ? '今天离店' : `在店中，${order.checkOut} 离店`
    case 'REFUND_PENDING':
      return '退款申请审核中'
    default:
      return ''
  }
}
