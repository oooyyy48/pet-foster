import { dateInZone } from '@/shared/lib/fields'

export const exceptions = {
  PAYMENT_OVERDUE: '支付逾期',
  CHECK_IN_OVERDUE: '逾期未入住',
  CHECK_OUT_OVERDUE: '逾期未离店',
}

export function orderExceptions(order, now) {
  const today = dateInZone(order.timeZone, new Date(now))
  const values = []
  if (order.status === 'AWAITING_PAYMENT' && order.payDeadlineAt && Date.parse(order.payDeadlineAt) <= now) values.push('PAYMENT_OVERDUE')
  if (['PENDING_CONFIRMATION', 'AWAITING_PAYMENT', 'CONFIRMED'].includes(order.status) && !order.checkedInAt && order.checkIn < today) values.push('CHECK_IN_OVERDUE')
  if (order.status === 'CHECKED_IN' && !order.checkedOutAt && order.checkOut < today) values.push('CHECK_OUT_OVERDUE')
  return values
}
