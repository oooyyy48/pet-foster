import { days } from './fields'
import { ApiError } from '@/shared/api/api-error'
import { GCJ02, pointOf } from '@/shared/maps/amap'

export function locationKey({ cityCode, address, longitude, latitude }) {
  return JSON.stringify([cityCode, address, String(longitude), String(latitude)])
}

export function validLocation(form) {
  return /^\d{6}$/.test(form.cityCode) && Boolean(form.address)
    && /^-?\d{1,3}(\.\d{1,6})?$/.test(String(form.longitude))
    && /^-?\d{1,2}(\.\d{1,6})?$/.test(String(form.latitude))
    && Boolean(pointOf([form.longitude, form.latitude]))
}

export function locationForm(location, readonly = false) {
  const trusted = location?.coordinateSystem === GCJ02
  const form = {
    cityCode: location?.cityCode || '', address: location?.address || '',
    longitude: trusted || readonly ? (location?.longitude ?? '') : '',
    latitude: trusted || readonly ? (location?.latitude ?? '') : '',
    coordinateSystem: readonly ? (location?.coordinateSystem || 'LEGACY_UNVERIFIED') : GCJ02,
  }
  return { ...form, locationConfirmation: trusted && validLocation(form) ? locationKey(form) : '' }
}

export function locationPayload(form) {
  if (!validLocation(form) || form.locationConfirmation !== locationKey(form)) {
    throw new ApiError('LOCATION_NOT_CONFIRMED', '请核对地址和点位，再确认机构位置。')
  }
  return { cityCode: form.cityCode, address: form.address, longitude: String(form.longitude),
    latitude: String(form.latitude), coordinateSystem: GCJ02 }
}

export function profileForm(profile, options = {}) {
  return {
    ...locationForm(profile, options.readonly),
    name: profile?.name || '', timeZone: profile?.timeZone || 'Asia/Shanghai',
    contactName: profile?.contactName || '', contactPhone: profile?.contactPhone || '', description: profile?.description || '',
    hours: Object.fromEntries(days.map(([day]) => {
      const value = profile?.openingHours?.[day] || 'CLOSED'
      const [from, to] = value === 'CLOSED' ? ['09:00', '18:00'] : value.split('-')
      return [day, { open: value !== 'CLOSED', from, to }]
    })),
  }
}

export function profilePayload(form, { readonly = false } = {}) {
  const { hours, name, description, timeZone, contactName, contactPhone } = form
  const location = readonly ? {
    cityCode: form.cityCode, address: form.address, coordinateSystem: form.coordinateSystem,
    longitude: String(form.longitude), latitude: String(form.latitude),
  } : locationPayload(form)
  const openingHours = Object.fromEntries(days.map(([day, label]) => {
    const { open, from, to } = hours[day]
    if (open && from >= to) throw new ApiError('INVALID_HOURS', label + '的结束营业时间须晚于开始时间。')
    return [day, open ? from + '-' + to : 'CLOSED']
  }))
  return { name, description, timeZone, contactName, contactPhone, ...location, openingHours }
}
