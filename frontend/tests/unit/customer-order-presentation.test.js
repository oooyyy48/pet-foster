import { describe, expect, it } from 'vitest'
import {
  customerOrderAction,
  customerOrderTone,
  formatStayRange,
  groupCustomerOrders,
} from '@/features/orders/customer-order-presentation'

const order = (id, status, checkIn = '2026-12-06') => ({
  id: String(id),
  status,
  checkIn,
  checkOut: '2026-12-09',
  timeZone: 'Asia/Shanghai',
})

describe('customer order presentation', () => {
  it('groups orders by the next customer task', () => {
    const groups = groupCustomerOrders([
      order(1, 'COMPLETED'),
      order(2, 'CONFIRMED'),
      order(3, 'AWAITING_PAYMENT'),
      order(4, 'CHECKED_IN'),
      order(5, 'REFUND_PENDING'),
    ])

    expect(groups.tasks.map(item => item.id)).toEqual(['3', '5'])
    expect(groups.care.map(item => item.id)).toEqual(['4'])
    expect(groups.upcoming.map(item => item.id)).toEqual(['2'])
    expect(groups.history.map(item => item.id)).toEqual(['1'])
  })

  it('maps status to the customer next action and semantic tone', () => {
    expect(customerOrderAction(order(1, 'AWAITING_PAYMENT'))).toEqual({ label: '去支付', kind: 'detail' })
    expect(customerOrderAction(order(2, 'CHECKED_IN'))).toEqual({ label: '查看照护', kind: 'health' })
    expect(customerOrderAction(order(3, 'CANCELLED'))).toEqual({ label: '重新找机构', kind: 'search' })
    expect(customerOrderTone('AWAITING_PAYMENT')).toBe('attention')
    expect(customerOrderTone('CHECKED_IN')).toBe('live')
  })

  it('formats a stay without exposing the raw ISO date range', () => {
    expect(formatStayRange(order(1, 'CONFIRMED'))).toBe('12月6日—9日')
  })
})
