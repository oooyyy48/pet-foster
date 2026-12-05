export function offsetDateTimes(local, zone) {
  if (!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(?::\d{2})?$/.test(local)) return []
  const timestamp = local.length === 16 ? local + ':00' : local
  const wallTime = Date.parse(timestamp + 'Z')
  if (!Number.isFinite(wallTime)) return []
  const formatter = new Intl.DateTimeFormat('sv-SE', {
    timeZone: zone, year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23',
  })
  const wallLabel = (time) => formatter.format(time).replace(' ', 'T')
  const offsets = [-1, 0, 1].map((day) => {
    const sample = wallTime + day * 86400000
    return (Date.parse(wallLabel(sample) + 'Z') - sample) / 60000
  })
  return [...new Set(offsets)].filter((offset) => wallLabel(wallTime - offset * 60000) === timestamp).map((offset) => {
    const absolute = Math.abs(offset)
    const hours = String(Math.floor(absolute / 60)).padStart(2, '0')
    const minutes = String(absolute % 60).padStart(2, '0')
    return timestamp + (offset < 0 ? '-' : '+') + hours + ':' + minutes
  })
}
