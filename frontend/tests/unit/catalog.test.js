import { describe, expect, it } from 'vitest'
import { activeFilters, emptyFilters } from '@/features/catalog/stay-query'
import { publicImage } from '@/features/catalog/api'
import { apiBase } from '@/shared/api/http'

describe('catalog filter chips', () => {
  it('lists applied filters with the keys each chip clears', () => {
    const chips = activeFilters({
      ...emptyFilters, keyword: '猫舍', petSpecies: 'CAT', checkIn: '2026-12-10', checkOut: '2026-12-12',
      minPrice: '50', maxPrice: '120', minRating: '4', sort: 'PRICE',
    })
    expect(chips.map((chip) => chip.label)).toEqual(['“猫舍”', '猫', '2026-12-10 至 2026-12-12', '¥50–120 / 晚', '4 分以上'])
    expect(chips.find((chip) => chip.key === 'checkIn').keys).toEqual(['checkIn', 'checkOut'])
  })

  it('describes one-sided price ranges and ignores the default sort', () => {
    expect(activeFilters({ ...emptyFilters, maxPrice: '80' }).map((chip) => chip.label)).toEqual(['¥80 以内 / 晚'])
    expect(activeFilters(emptyFilters)).toEqual([])
  })
})

describe('catalog image addresses', () => {
  const prefix = apiBase.replace(/\/$/, '')
  it('resolves institution and package media paths against the API base', () => {
    expect(publicImage('/api/v1/institutions/73/media/8')).toBe(prefix + '/institutions/73/media/8')
    expect(publicImage('/api/v1/services/9/media/11')).toBe(prefix + '/services/9/media/11')
  })

  it('rejects private media and paths outside the two supported patterns', () => {
    expect(publicImage('/api/v1/media/11')).toBeUndefined()
    expect(publicImage('/api/v1/services/9/media/11/extra')).toBeUndefined()
    expect(publicImage('/api/v1/services/../../media/11')).toBeUndefined()
    expect(publicImage('https://example.com/api/v1/services/9/media/11')).toBeUndefined()
  })
})
