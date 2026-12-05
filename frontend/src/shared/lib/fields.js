export const species = [
  { value: 'CAT', label: '猫' },
  { value: 'DOG', label: '狗' },
  { value: 'OTHER', label: '其他' },
]

export function speciesName(value) {
  return species.find((item) => item.value === value)?.label || value
}

export function pageNumber(value) {
  const page = Number(value)
  return Number.isInteger(page) && page >= 1 && page <= 100000 ? page : 1
}

export function dateInZone(timeZone, date = new Date()) {
  const parts = new Intl.DateTimeFormat('en', {
    timeZone, year: 'numeric', month: '2-digit', day: '2-digit',
  }).formatToParts(date)
  const value = (type) => parts.find((part) => part.type === type).value
  return [value('year'), value('month'), value('day')].join('-')
}

export function nextDate(date) {
  const day = new Date(date + 'T00:00:00Z')
  if (Number.isNaN(day.valueOf())) return ''
  day.setUTCDate(day.getUTCDate() + 1)
  return day.toISOString().slice(0, 10)
}

export function dateRangeError(checkIn, checkOut) {
  if (!checkIn && !checkOut) return ''
  const days = (Date.parse(checkOut) - Date.parse(checkIn)) / 86400000
  if (!Number.isFinite(days)) return '请选择入住和离店日期。'
  if (days <= 0 || days > 366) return '离店须晚于入住，最多可选 366 晚。'
  return ''
}

export function formatTime(value, timeZone) {
  if (!value) return ''
  return new Intl.DateTimeFormat('zh-CN', {
    dateStyle: 'medium', timeStyle: 'short', timeZone,
  }).format(new Date(value))
}
