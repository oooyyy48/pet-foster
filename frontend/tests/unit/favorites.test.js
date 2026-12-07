import { describe, expect, it } from 'vitest'
import {
  averageRating,
  bandFor,
  filterFavorites,
  isBookable,
  pageSlice,
  ratingValue,
  sortFavorites,
  summarizeBands,
} from '@/features/community/favorites-presentation'

const favorite = (id, { ratingAvg = 0, ratingCount = 0, minNightlyPrice = null, favoritedAt = '2026-12-01T00:00:00Z' } = {}) => ({
  institutionId: String(id),
  name: `机构 ${id}`,
  ratingAvg,
  ratingCount,
  minNightlyPrice,
  favoritedAt,
})

describe('favorite presentation', () => {
  it('treats zero-count ratings as unrated and only counts real prices as bookable', () => {
    expect(ratingValue(favorite(1))).toBeNull()
    expect(ratingValue(favorite(2, { ratingAvg: 4.26, ratingCount: 3 }))).toBe(4.26)
    expect(isBookable(favorite(3, { minNightlyPrice: 128 }))).toBe(true)
    expect(isBookable(favorite(4, { minNightlyPrice: null }))).toBe(false)
    expect(isBookable(favorite(5, { minNightlyPrice: '0' }))).toBe(true)
  })

  it('assigns ratings to bands at the boundaries', () => {
    expect(bandFor(null)).toBe('none')
    expect(bandFor(5)).toBe('top')
    expect(bandFor(4.5)).toBe('top')
    expect(bandFor(4.49)).toBe('good')
    expect(bandFor(4)).toBe('good')
    expect(bandFor(3.99)).toBe('fair')
    expect(bandFor(3.5)).toBe('fair')
    expect(bandFor(3.49)).toBe('low')
  })

  it('summarizes bands and averages only rated institutions', () => {
    const items = [
      favorite(1, { ratingAvg: 4.8, ratingCount: 4 }),
      favorite(2, { ratingAvg: 4.1, ratingCount: 2 }),
      favorite(3, { ratingAvg: 3.6, ratingCount: 1 }),
      favorite(4, { ratingAvg: 3.2, ratingCount: 8 }),
      favorite(5),
    ]
    expect(summarizeBands(items).map((band) => band.count)).toEqual([1, 1, 1, 1, 1])
    expect(averageRating(items)).toBe(3.9)
    expect(averageRating([favorite(6)])).toBeNull()
  })

  it('filters bookable and unrated favorites', () => {
    const items = [favorite(1, { minNightlyPrice: 99, ratingAvg: 4.2, ratingCount: 1 }), favorite(2, { minNightlyPrice: null })]
    expect(filterFavorites(items, 'all')).toHaveLength(2)
    expect(filterFavorites(items, 'bookable').map((item) => item.institutionId)).toEqual(['1'])
    expect(filterFavorites(items, 'unrated').map((item) => item.institutionId)).toEqual(['2'])
  })

  it('sorts by recency, rating and price with missing values last', () => {
    const items = [
      favorite(1, { ratingAvg: 4.0, ratingCount: 2, minNightlyPrice: 150, favoritedAt: '2026-12-01T00:00:00Z' }),
      favorite(2, { ratingAvg: 4.8, ratingCount: 2, minNightlyPrice: null, favoritedAt: '2026-12-03T00:00:00Z' }),
      favorite(3, { minNightlyPrice: 88, favoritedAt: '2026-12-02T00:00:00Z' }),
    ]
    expect(sortFavorites(items, 'recent').map((item) => item.institutionId)).toEqual(['2', '3', '1'])
    expect(sortFavorites(items, 'rating').map((item) => item.institutionId)).toEqual(['2', '1', '3'])
    expect(sortFavorites(items, 'price').map((item) => item.institutionId)).toEqual(['3', '1', '2'])
    expect(items.map((item) => item.institutionId)).toEqual(['1', '2', '3'])
  })

  it('pages items and clamps out-of-range pages', () => {
    const items = Array.from({ length: 10 }, (_, index) => favorite(index + 1))
    const first = pageSlice(items, 1, 9)
    expect(first.items).toHaveLength(9)
    expect(first.lastPage).toBe(2)
    expect(pageSlice(items, 9, 9)).toMatchObject({ page: 2, total: 10 })
    expect(pageSlice(items, 2, 9).items.map((item) => item.institutionId)).toEqual(['10'])
    expect(pageSlice([], 3, 9)).toMatchObject({ total: 0, page: 1, lastPage: 1, items: [] })
  })
})
