import { describe, expect, it } from 'vitest'
import { activeFilters, emptyFilters } from '@/features/catalog/stay-query'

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
