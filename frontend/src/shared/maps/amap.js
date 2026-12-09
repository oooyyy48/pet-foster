export const GCJ02 = 'GCJ02'
export const DEFAULT_CENTER = [105, 34]
export const ZOOM_RANGE = [2, 20]
const apiKey = import.meta.env.VITE_AMAP_KEY?.trim()
const timeout = 8000
let sdk
let loadAttempt = 0

export function clampZoom(value) {
  const level = Number(value)
  if (!Number.isFinite(level)) return ZOOM_RANGE[0]
  return Math.min(ZOOM_RANGE[1], Math.max(ZOOM_RANGE[0], Math.round(level)))
}

export function nextZoomLevel(current, step) {
  const level = Number(current)
  return clampZoom((Number.isFinite(level) ? level : ZOOM_RANGE[0]) + (Number(step) || 0))
}

export function loadAmap() {
  if (!apiKey) return Promise.reject(new Error('未配置地图服务'))
  if (sdk) return sdk
  sdk = new Promise((resolve, reject) => {
    window._AMapSecurityConfig = { serviceHost: window.location.origin + '/_AMapService' }
    const script = document.createElement('script')
    const callback = '__pawNeighborsAmapReady' + ++loadAttempt
    const timer = setTimeout(fail, timeout)
    function clean() {
      clearTimeout(timer)
      delete window[callback]
    }
    function fail() {
      clean()
      script.remove()
      reject(new Error('地图服务加载失败'))
    }
    window[callback] = () => {
      if (!window.AMap?.Map) return fail()
      clean()
      resolve(window.AMap)
    }
    script.src = 'https://webapi.amap.com/maps?' + new URLSearchParams({ v: '2.0', key: apiKey, callback })
    script.async = true
    script.onerror = fail
    document.head.append(script)
  }).catch((error) => {
    sdk = undefined
    throw error
  })
  return sdk
}

export function pointOf(value) {
  if (!value) return null
  if (typeof value === 'string') {
    const parts = value.split(',')
    return parts.length === 2 ? pointOf(parts.map((part) => part.trim())) : null
  }
  const lng = value.getLng?.() ?? value.lng ?? value[0]
  const lat = value.getLat?.() ?? value.lat ?? value[1]
  if (lng == null || lat == null || lng === '' || lat === '') return null
  const point = [Number(lng), Number(lat)]
  return Number.isFinite(point[0]) && Number.isFinite(point[1])
    && Math.abs(point[0]) <= 180 && Math.abs(point[1]) <= 90 ? point : null
}

export function locationPoint(location) {
  return location?.coordinateSystem === GCJ02 ? pointOf([location.longitude, location.latitude]) : null
}

function withTimeout(execute) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error('地图服务响应超时')), timeout)
    const finish = (callback) => (value) => { clearTimeout(timer); callback(value) }
    try { execute(finish(resolve), finish(reject)) }
    catch (error) { finish(reject)(error) }
  })
}

function request(call) {
  return withTimeout((resolve, reject) => {
    call((status, result) => {
      if (status === 'complete') resolve(result)
      else if (status === 'no_data') resolve(null)
      else reject(new Error('地图服务暂不可用'))
    })
  })
}

async function plugin(name) {
  const AMap = await loadAmap()
  if (!AMap[name]) await withTimeout((resolve) => AMap.plugin('AMap.' + name, resolve))
  return AMap[name]
}

export async function suggestPlaces(keyword) {
  const AutoComplete = await plugin('AutoComplete')
  const result = await request((done) => new AutoComplete().search(keyword, done))
  return (result?.tips || []).filter((tip) => tip.name).slice(0, 6).map((tip) => ({
    name: tip.name,
    address: [tip.district, tip.address].filter((part) => typeof part === 'string').join(''),
    code: /^\d{6}$/.test(tip.adcode) ? tip.adcode : '',
    point: pointOf(tip.location),
  }))
}

export async function resolvePlace(place) {
  if (place.point) return place.point
  const Geocoder = await plugin('Geocoder')
  const result = await request((done) => new Geocoder({ city: place.code || '全国' })
    .getLocation([place.address, place.name].filter(Boolean).join(' '), done))
  return pointOf(result?.geocodes?.[0]?.location)
}

export async function addressAt(point) {
  const Geocoder = await plugin('Geocoder')
  const result = await request((done) => new Geocoder().getAddress(point, done))
  const { formattedAddress, addressComponent } = result?.regeocode || {}
  const cityCode = String(addressComponent?.adcode || '')
  if (typeof formattedAddress !== 'string' || !formattedAddress || !/^\d{6}$/.test(cityCode)) return null
  return { address: formattedAddress, cityCode }
}

export async function convertGps(point) {
  const AMap = await loadAmap()
  const result = await request((done) => AMap.convertFrom(point, 'gps', done))
  const converted = result?.info === 'ok' && pointOf(result?.locations?.[0])
  if (!converted) throw new Error('无法转换定位坐标')
  return converted
}
