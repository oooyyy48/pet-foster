import { dateInZone } from '@/shared/lib/fields'

/** The next step an institution takes on an order: [action label, detail-page anchor]. */
export function institutionTask(order) {
  if (order.status === 'PENDING_CONFIRMATION') return ['处理接单', '#order-actions']
  if (order.status === 'CONFIRMED' && order.checkIn === dateInZone(order.timeZone)) return ['登记入住', '#order-actions']
  if (order.status === 'CHECKED_IN') return order.checkOut <= dateInZone(order.timeZone)
    ? ['登记离店', '#order-actions'] : ['填写日报', '#health-records']
  if (order.status === 'REFUND_PENDING' && order.checkedInAt && !order.checkedOutAt) return ['填写日报', '#health-records']
  return ['查看详情', '']
}
