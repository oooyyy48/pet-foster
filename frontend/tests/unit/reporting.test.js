import { expect, it } from 'vitest'
import { comparisonChange, formatQueueAge } from '@/features/reporting/metrics'

it('formats queue ages at minute, hour and day boundaries without rounding up', () => {
  expect(formatQueueAge(59)).toBe('不足 1 分钟')
  expect(formatQueueAge(60)).toBe('1 分钟')
  expect(formatQueueAge(3599)).toBe('59 分钟')
  expect(formatQueueAge(3660)).toBe('1 小时 1 分钟')
  expect(formatQueueAge(86400)).toBe('1 天')
  expect(formatQueueAge(180000)).toBe('2 天 2 小时')
})

it('calculates signed comparison changes without inventing percentages for a non-positive prior value', () => {
  expect(comparisonChange(7, 6, false)).toEqual({ difference: '+1', percent: '+16.7%' })
  expect(comparisonChange(3, 0, false)).toEqual({ difference: '+3', percent: null })
  expect(comparisonChange('0.01', '-0.02', true)).toEqual({ difference: '+¥0.03', percent: null })
  expect(comparisonChange('0.03', '0.04', true)).toEqual({ difference: '−¥0.01', percent: '−25.0%' })
})
