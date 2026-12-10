import { describe, expect, it } from 'vitest'
import {
  addDays,
  addMonths,
  buildWindowDays,
  clampRange,
  formatRange,
  groupIntervals,
  monthCells,
  nextGap,
  selectionSummary,
  summarize,
} from '@/features/institution/capacity-model'

const day = (date, state, capacity = 0, reserved = 0) => ({
  date,
  state,
  open: state !== 'unopened',
  capacity,
  reserved,
  available: Math.max(0, capacity - reserved),
})

describe('capacity window model', () => {
  it('aligns month cells to a Monday-first calendar', () => {
    const cells = monthCells('2026-12')
    expect(cells).toHaveLength(35)
    expect(cells[0]).toBeNull()
    expect(cells[1]).toBe('2026-12-01')
    expect(cells[31]).toBe('2026-12-31')
    expect(cells[32]).toBeNull()
    expect(addDays('2026-12-31', 1)).toBe('2027-01-01')
    expect(addMonths('2026-12-01', 2)).toBe('2027-02-01')
  })

  it('builds a window with past, open, full, closed and unopened days', () => {
    const rows = [
      { stayDate: '2026-12-09', open: true, capacity: 10, reserved: 2, available: 8 },
      { stayDate: '2026-12-10', open: true, capacity: 10, reserved: 0, available: 10 },
      { stayDate: '2026-12-11', open: true, capacity: 10, reserved: 10, available: 0 },
      { stayDate: '2026-12-12', open: true, capacity: 0, reserved: 0, available: 0 },
    ]
    const days = buildWindowDays(rows, '2026-12-09', '2026-12-14', '2026-12-10')
    expect(days.map((item) => item.state)).toEqual(['past', 'open', 'full', 'closed', 'unopened'])
    expect(days[0].available).toBe(8)
    expect(days[4].capacity).toBe(0)
  })

  it('merges contiguous days into intervals', () => {
    const intervals = groupIntervals([
      day('2026-12-10', 'open', 10, 2),
      day('2026-12-11', 'open', 6, 1),
      day('2026-12-12', 'unopened'),
      day('2026-12-13', 'unopened'),
    ])
    expect(intervals).toHaveLength(2)
    expect(intervals[0]).toMatchObject({ start: '2026-12-10', end: '2026-12-12', nights: 2, state: 'open', capacityMin: 6, capacityMax: 10, availableMin: 5, availableMax: 8 })
    expect(intervals[1]).toMatchObject({ start: '2026-12-12', end: '2026-12-14', nights: 2, state: 'unopened' })
  })

  it('summarizes configured and unopened days for the current view', () => {
    const summary = summarize([
      day('2026-12-10', 'open', 10),
      day('2026-12-11', 'full', 2, 2),
      day('2026-12-12', 'closed'),
      day('2026-12-13', 'unopened'),
      day('2026-12-14', 'unopened'),
    ])
    expect(summary).toMatchObject({ open: 1, full: 1, closed: 1, unopened: 2, total: 5, configured: 3 })
    expect(summary.coverage).toBe(0.6)
  })

  it('finds the next gap and caps the default selection', () => {
    const days = [
      day('2026-12-10', 'open', 10),
      day('2026-12-11', 'unopened'),
      day('2026-12-12', 'unopened'),
      day('2026-12-13', 'unopened'),
      day('2026-12-14', 'unopened'),
    ]
    expect(nextGap(days, 2)).toEqual({ start: '2026-12-11', end: '2026-12-13' })
    expect(nextGap(days.map((item) => ({ ...item, state: 'open' })))).toBeNull()
  })

  it('describes selections and clamps presets to the visible window', () => {
    const days = [
      day('2026-12-10', 'open', 10),
      day('2026-12-11', 'unopened'),
      day('2026-12-12', 'unopened'),
    ]
    expect(selectionSummary(days, { start: '2026-12-11', end: '2026-12-13' })).toMatchObject({ unopened: 2, total: 2 })
    expect(formatRange('2026-12-30', '2027-01-02')).toBe('12月30日 – 1月1日')
    expect(clampRange('2026-12-25', 30, '2026-12-01', '2026-12-31')).toEqual({ start: '2026-12-25', end: '2026-12-31' })
  })
})
