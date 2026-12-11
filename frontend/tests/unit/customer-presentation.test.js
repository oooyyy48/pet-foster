import { describe, expect, it } from 'vitest'
import { customerFlags, followUps, relativeDay, stayDate } from '@/features/reporting/customers/presentation'

describe('institution customer presentation', () => {
  const now = new Date('2026-12-11T02:00:00Z') // 10:00 in Shanghai

  it('describes the last booking relative to the institution day', () => {
    expect(relativeDay('2026-12-10T17:00:00Z', 'Asia/Shanghai', now)).toBe('今天')
    expect(relativeDay('2026-12-10T15:00:00Z', 'Asia/Shanghai', now)).toBe('昨天')
    expect(relativeDay('2026-12-07T02:00:00Z', 'Asia/Shanghai', now)).toBe('4 天前')
    expect(relativeDay('2026-11-01T02:00:00Z', 'Asia/Shanghai', now)).toBe('11月1日')
    expect(relativeDay('2025-11-01T02:00:00Z', 'Asia/Shanghai', now)).toBe('2025年11月1日')
  })

  it('orders flags by how soon the institution must act', () => {
    expect(customerFlags({ orders: 5, activeOrders: 4, pendingOrders: 1, inCareOrders: 2 }).map(flag => flag.label))
      .toEqual(['1 笔待确认', '2 只在店', '1 笔进行中', '回头客'])
    expect(customerFlags({ orders: 1, activeOrders: 0, pendingOrders: 0, inCareOrders: 0 })).toEqual([])
  })

  it('keeps only under-way orders, most urgent first', () => {
    const orders = [
      { id: 'a', status: 'COMPLETED', checkIn: '2026-12-01' },
      { id: 'b', status: 'CONFIRMED', checkIn: '2026-12-20' },
      { id: 'c', status: 'CONFIRMED', checkIn: '2026-12-12' },
      { id: 'd', status: 'PENDING_CONFIRMATION', checkIn: '2026-12-30' },
      { id: 'e', status: 'CHECKED_IN', checkIn: '2026-12-09' },
    ]
    expect(followUps(orders).map(order => order.id)).toEqual(['d', 'e', 'c', 'b'])
  })

  it('splits a stay date for the timeline column', () => {
    expect(stayDate('2026-03-07')).toEqual({ year: '2026', label: '3月7日' })
    expect(stayDate('')).toEqual({ year: '', label: '' })
  })
})
