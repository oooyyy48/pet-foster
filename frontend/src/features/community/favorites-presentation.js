export const favoriteFilters = [
  { value: 'all', label: '全部收藏' },
  { value: 'bookable', label: '可预约' },
  { value: 'unrated', label: '暂无评分' },
]

export const favoriteSorts = [
  { value: 'recent', label: '最近收藏' },
  { value: 'rating', label: '评分最高' },
  { value: 'price', label: '价格从低到高' },
]

export const ratingBands = [
  { key: 'top', label: '4.5 分以上', color: '#385139' },
  { key: 'good', label: '4.0 – 4.4 分', color: '#5f7d55' },
  { key: 'fair', label: '3.5 – 3.9 分', color: '#a97b45' },
  { key: 'low', label: '3.5 分以下', color: '#c49a6c' },
  { key: 'none', label: '暂无评分', color: '#c9bfb0' },
]

export function isBookable(item) {
  return item.minNightlyPrice !== null && item.minNightlyPrice !== undefined && item.minNightlyPrice !== ''
}

export function ratingValue(item) {
  const value = Number(item.ratingAvg)
  return item.ratingCount > 0 && Number.isFinite(value) ? value : null
}

export function bandFor(rating) {
  if (rating === null || rating === undefined) return 'none'
  if (rating >= 4.5) return 'top'
  if (rating >= 4) return 'good'
  if (rating >= 3.5) return 'fair'
  return 'low'
}

export function summarizeBands(items) {
  return ratingBands.map((band) => ({
    ...band,
    count: items.filter((item) => bandFor(ratingValue(item)) === band.key).length,
  }))
}

export function averageRating(items) {
  const rated = items.map(ratingValue).filter((value) => value !== null)
  if (!rated.length) return null
  return Math.round((rated.reduce((sum, value) => sum + value, 0) / rated.length) * 10) / 10
}

export function filterFavorites(items, filter) {
  if (filter === 'bookable') return items.filter(isBookable)
  if (filter === 'unrated') return items.filter((item) => ratingValue(item) === null)
  return items
}

function priceValue(item) {
  const value = Number(item.minNightlyPrice)
  return isBookable(item) && Number.isFinite(value) ? value : null
}

export function sortFavorites(items, sort) {
  const recent = (a, b) => String(b.favoritedAt || '').localeCompare(String(a.favoritedAt || ''))
  const list = [...items]
  if (sort === 'rating') {
    return list.sort((a, b) => {
      const left = ratingValue(a)
      const right = ratingValue(b)
      if (left === null && right === null) return recent(a, b)
      if (left === null) return 1
      if (right === null) return -1
      return right - left || recent(a, b)
    })
  }
  if (sort === 'price') {
    return list.sort((a, b) => {
      const left = priceValue(a)
      const right = priceValue(b)
      if (left === null && right === null) return recent(a, b)
      if (left === null) return 1
      if (right === null) return -1
      return left - right || recent(a, b)
    })
  }
  return list.sort(recent)
}

export function pageSlice(items, page, pageSize) {
  const total = items.length
  const lastPage = Math.max(1, Math.ceil(total / pageSize))
  const current = Math.min(Math.max(1, page), lastPage)
  return {
    items: items.slice((current - 1) * pageSize, current * pageSize),
    total,
    page: current,
    pageSize,
    lastPage,
  }
}
