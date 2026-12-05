import { dateRangeError } from '@/shared/lib/fields'

export const emptyFilters = {
  keyword: '', cityCode: '', petSpecies: '', checkIn: '', checkOut: '', minPrice: '', maxPrice: '',
  minRating: '', sort: 'RATING', longitude: '', latitude: '', radiusKm: '',
}

export function filtersFrom(query) {
  return Object.fromEntries(Object.entries(emptyFilters).map(([key, fallback]) => [
    key, typeof query[key] === 'string' ? query[key] : fallback,
  ]))
}

export function filterError(filters) {
  const { checkIn, checkOut, longitude, latitude, radiusKm, sort, minPrice, maxPrice } = filters
  const hasLongitude = longitude !== ''
  const hasLatitude = latitude !== ''
  if (hasLongitude !== hasLatitude || ((sort === 'DISTANCE' || radiusKm) && !hasLongitude)) {
    return '距离排序和半径筛选需要同时填写经度与纬度。'
  }
  if (minPrice && maxPrice && Math.round(Number(minPrice) * 100) > Math.round(Number(maxPrice) * 100)) {
    return '最低价格不能超过最高价格。'
  }
  return dateRangeError(checkIn, checkOut)
}

export function setCoordinates(draft, position) {
  draft.longitude = position.coords.longitude.toFixed(6)
  draft.latitude = position.coords.latitude.toFixed(6)
}
