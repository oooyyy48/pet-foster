const DAY_MS = 86400000

export function parseDate(value) {
  return new Date(value + 'T00:00:00Z')
}

export function toDateString(date) {
  return date.toISOString().slice(0, 10)
}

export function addDays(value, amount) {
  const date = parseDate(value)
  date.setUTCDate(date.getUTCDate() + amount)
  return toDateString(date)
}

export function addMonths(value, amount) {
  const date = parseDate(value)
  date.setUTCMonth(date.getUTCMonth() + amount)
  return toDateString(date)
}

export function startOfMonth(value) {
  return value.slice(0, 7) + '-01'
}

export function monthKey(value) {
  return value.slice(0, 7)
}

export function monthLabel(key) {
  const [year, month] = key.split('-').map(Number)
  return `${year}年${month}月`
}

export function monthShortLabel(key) {
  return `${Number(key.slice(5, 7))}月`
}

export function daysBetween(from, to) {
  return Math.round((parseDate(to) - parseDate(from)) / DAY_MS)
}

export function monthCells(key) {
  const first = key + '-01'
  const date = parseDate(first)
  const lead = (date.getUTCDay() + 6) % 7
  const days = new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth() + 1, 0)).getUTCDate()
  const cells = Array.from({ length: lead }, () => null)
  for (let day = 1; day <= days; day += 1) {
    cells.push(`${key}-${String(day).padStart(2, '0')}`)
  }
  while (cells.length % 7 !== 0) cells.push(null)
  return cells
}

export function formatDay(value) {
  const date = parseDate(value)
  return `${date.getUTCMonth() + 1}/${date.getUTCDate()}`
}

export function formatDayLong(value) {
  const date = parseDate(value)
  return `${date.getUTCMonth() + 1}月${date.getUTCDate()}日`
}

export function formatRange(start, endExclusive) {
  if (!start || !endExclusive) return ''
  const first = formatDayLong(start)
  const last = formatDayLong(addDays(endExclusive, -1))
  return first === last ? first : `${first} – ${last}`
}

export function buildWindowDays(rows, from, to, today) {
  const byDate = new Map((rows || []).map((row) => [row.stayDate, row]))
  const days = []
  for (let date = from; date < to; date = addDays(date, 1)) {
    const row = byDate.get(date)
    const open = Boolean(row?.open)
    const capacity = row?.capacity ?? 0
    const reserved = row?.reserved ?? 0
    const available = row?.available ?? 0
    const state = date < today
      ? 'past'
      : !open
        ? 'unopened'
        : capacity <= 0
          ? 'closed'
          : available > 0
            ? 'open'
            : 'full'
    days.push({ date, state, open, capacity, reserved, available })
  }
  return days
}

export function groupIntervals(days) {
  const intervals = []
  for (const day of days) {
    const previous = intervals.at(-1)
    if (previous && previous.state === day.state) {
      previous.end = addDays(day.date, 1)
      previous.nights += 1
      previous.capacityMin = Math.min(previous.capacityMin, day.capacity)
      previous.capacityMax = Math.max(previous.capacityMax, day.capacity)
      previous.availableMin = Math.min(previous.availableMin, day.available)
      previous.availableMax = Math.max(previous.availableMax, day.available)
      previous.reservedMax = Math.max(previous.reservedMax, day.reserved)
    } else {
      intervals.push({
        start: day.date,
        end: addDays(day.date, 1),
        nights: 1,
        state: day.state,
        capacityMin: day.capacity,
        capacityMax: day.capacity,
        availableMin: day.available,
        availableMax: day.available,
        reservedMax: day.reserved,
      })
    }
  }
  return intervals
}

export function summarize(days) {
  const counts = { open: 0, full: 0, closed: 0, unopened: 0, past: 0 }
  for (const day of days) counts[day.state] += 1
  const total = days.length
  const configured = counts.open + counts.full + counts.closed
  return { ...counts, total, configured, coverage: total ? configured / total : 0 }
}

export function nextGap(days, maxDays = 366) {
  const future = days.filter((day) => day.state !== 'past')
  const startIndex = future.findIndex((day) => day.state === 'unopened')
  if (startIndex < 0) return null
  const start = future[startIndex].date
  let end = addDays(start, 1)
  for (let index = startIndex + 1; index < future.length; index += 1) {
    const day = future[index]
    if (day.state !== 'unopened' || daysBetween(start, day.date) >= maxDays) break
    end = addDays(day.date, 1)
  }
  return { start, end }
}

export function selectionSummary(days, selection) {
  if (!selection) return summarize([])
  return summarize(days.filter((day) => day.date >= selection.start && day.date < selection.end))
}

export function clampRange(start, nights, windowStart, windowEnd) {
  const from = start < windowStart ? windowStart : start
  const to = addDays(from, nights)
  return { start: from, end: to > windowEnd ? windowEnd : to }
}
