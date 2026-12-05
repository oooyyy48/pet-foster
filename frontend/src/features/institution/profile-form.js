import { days } from './fields'
import { ApiError } from '@/shared/api/api-error'

export function profileForm(profile) {
  return {
    name: profile?.name || '', cityCode: profile?.cityCode || '', address: profile?.address || '',
    longitude: profile?.longitude ?? '', latitude: profile?.latitude ?? '', timeZone: profile?.timeZone || 'Asia/Shanghai',
    contactName: profile?.contactName || '', contactPhone: profile?.contactPhone || '', description: profile?.description || '',
    hours: Object.fromEntries(days.map(([day]) => {
      const value = profile?.openingHours?.[day] || 'CLOSED'
      const [from, to] = value === 'CLOSED' ? ['09:00', '18:00'] : value.split('-')
      return [day, { open: value !== 'CLOSED', from, to }]
    })),
  }
}

export function profilePayload(form) {
  const { hours, longitude, latitude, ...details } = form
  const openingHours = Object.fromEntries(days.map(([day, label]) => {
    const { open, from, to } = hours[day]
    if (open && from >= to) throw new ApiError('INVALID_HOURS', label + '的结束营业时间须晚于开始时间。')
    return [day, open ? from + '-' + to : 'CLOSED']
  }))
  return { ...details, longitude: String(longitude), latitude: String(latitude), openingHours }
}
