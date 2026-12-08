import { dateRangeError } from '@/shared/lib/fields'
import { GCJ02 } from '@/shared/maps/amap'

export const areaKeys = ['west', 'south', 'east', 'north']
export const nearbyKeys = ['longitude', 'latitude', 'radiusKm']

export const emptyFilters = {
  keyword: '', cityCode: '', petSpecies: '', checkIn: '', checkOut: '', minPrice: '', maxPrice: '',
  minRating: '', sort: 'RATING', longitude: '', latitude: '', radiusKm: '', coordinateSystem: '',
  west: '', south: '', east: '', north: '',
}

export const hasLegacyCoordinates = (query) =>
  Boolean(query.longitude || query.latitude) && query.coordinateSystem !== GCJ02

export function filtersFrom(query) {
  const filters = Object.fromEntries(Object.entries(emptyFilters).map(([key, fallback]) => [
    key, typeof query[key] === 'string' ? query[key] : fallback,
  ]))
  if (hasLegacyCoordinates(query)) clearGeo(filters, nearbyKeys)
  return filters
}

export function clearGeo(filters, keys) {
  for (const key of keys) filters[key] = ''
  if (!filters.longitude && filters.sort === 'DISTANCE') filters.sort = 'RATING'
  if (!filters.longitude && !areaKeys.some((key) => filters[key])) filters.coordinateSystem = ''
}

export function mapBounds(filters) {
  if (filters.coordinateSystem !== GCJ02 || !areaKeys.every((key) => /^-?\d{1,3}(\.\d{1,6})?$/.test(filters[key]))) return null
  const { west, south, east, north } = filters
  return Number(west) >= -180 && Number(east) <= 180 && Number(south) >= -90 && Number(north) <= 90
    && Number(west) < Number(east) && Number(south) < Number(north) ? { west, south, east, north } : null
}

export function filterError(filters) {
  const { checkIn, checkOut, longitude, latitude, radiusKm, sort, minPrice, maxPrice } = filters
  const hasLongitude = longitude !== ''
  const hasLatitude = latitude !== ''
  if (hasLongitude !== hasLatitude || ((sort === 'DISTANCE' || radiusKm) && !hasLongitude)) {
    return '距离排序和半径筛选需要同时填写经度与纬度。'
  }
  if (areaKeys.some((key) => filters[key]) && (!mapBounds(filters) || hasLongitude)) {
    return '地图区域无效。请清除区域后重新选择。'
  }
  if (minPrice && maxPrice && Math.round(Number(minPrice) * 100) > Math.round(Number(maxPrice) * 100)) {
    return '最低价格不能超过最高价格。'
  }
  return dateRangeError(checkIn, checkOut)
}

export const sortOptions = [
  { value: 'RATING', label: '评分优先' },
  { value: 'PRICE', label: '价格优先' },
  { value: 'DISTANCE', label: '距离优先' },
]

export const ratingOptions = [
  { value: '', label: '不限' },
  { value: '3', label: '3 分以上' },
  { value: '4', label: '4 分以上' },
  { value: '4.5', label: '4.5 分以上' },
]

const speciesLabels = { CAT: '猫', DOG: '狗', OTHER: '其他' }

// Applied filters shown as removable chips above the results; each entry lists the keys it clears.
export function activeFilters(filters) {
  const chips = []
  const add = (label, ...keys) => chips.push({ key: keys[0], label, keys })
  if (filters.keyword) add('“' + filters.keyword + '”', 'keyword')
  if (filters.cityCode) add('城市 ' + filters.cityCode, 'cityCode')
  if (filters.petSpecies) add(speciesLabels[filters.petSpecies] || filters.petSpecies, 'petSpecies')
  if (filters.checkIn || filters.checkOut) add((filters.checkIn || '?') + ' 至 ' + (filters.checkOut || '?'), 'checkIn', 'checkOut')
  if (filters.minPrice && filters.maxPrice) add('¥' + filters.minPrice + '–' + filters.maxPrice + ' / 晚', 'minPrice', 'maxPrice')
  else if (filters.minPrice) add('¥' + filters.minPrice + ' 起 / 晚', 'minPrice')
  else if (filters.maxPrice) add('¥' + filters.maxPrice + ' 以内 / 晚', 'maxPrice')
  if (filters.minRating) add(filters.minRating + ' 分以上', 'minRating')
  if (areaKeys.some((key) => filters[key])) add('地图区域', ...areaKeys)
  if (filters.longitude || filters.latitude) add(filters.radiusKm ? filters.radiusKm + ' 公里内' : '距离起点', ...nearbyKeys)
  return chips
}
