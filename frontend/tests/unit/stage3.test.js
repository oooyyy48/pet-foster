import { describe, expect, it } from 'vitest'
import { cents } from '@/shared/lib/money'
import { submission } from '@/shared/lib/submission'
import { offsetDateTimes } from '@/shared/lib/zoned-time'

describe('booking and wallet contracts', () => {
  it('retains an uncertain submission ID only for the unchanged attempt', () => {
    const attempt = submission()
    const body = { serviceId: '9223372036854775807', petId: '3', checkIn: '2026-12-03', checkOut: '2026-12-04' }
    const first = attempt.for(body)
    expect(attempt.for({ ...body })).toEqual(first)
    expect(attempt.for({ ...body, petId: '4' }).requestId).not.toBe(first.requestId)
    attempt.clear()
    expect(attempt.for(body).requestId).not.toBe(first.requestId)
  })

  it('compares decimal values exactly and rejects imprecise input', () => {
    expect(cents('9007199254740993.02')).toBe(900719925474099302n)
    expect(cents('0.10') + cents('0.2')).toBe(cents('0.30'))
    expect(cents('1.001')).toBeNull()
  })

  it('uses order-local offset and preserves ambiguous local times for review', () => {
    expect(offsetDateTimes('2026-12-02T10:30', 'Asia/Shanghai')).toEqual(['2026-12-02T10:30:00+08:00'])
    expect(offsetDateTimes('2026-12-02T10:30:17', 'Asia/Shanghai')).toEqual(['2026-12-02T10:30:17+08:00'])
    expect(offsetDateTimes('2026-03-08T02:15', 'America/New_York')).toEqual([])
    expect(offsetDateTimes('2026-11-01T01:30', 'America/New_York')).toEqual([
      '2026-11-01T01:30:00-04:00', '2026-11-01T01:30:00-05:00',
    ])
  })
})
