export function cents(value) {
  if (!/^\d+(?:\.\d{1,2})?$/.test(value)) return null
  const [whole, decimals = ''] = value.toString().split('.')
  return BigInt(whole) * 100n + BigInt(decimals.padEnd(2, '0'))
}

export function formatMoney(value, sign = 'neutral') {
  if (value == null) return '—'
  const [integer, fraction = ''] = String(value).split('.')
  const negative = integer.startsWith('-')
  const grouped = integer.replace(/^-/, '').replace(/\B(?=(\d{3})+(?!\d))/g, ',')
  const prefix = negative || sign === 'out' ? '−' : sign === 'in' ? '+' : ''
  return prefix + '¥' + grouped + '.' + fraction.padEnd(2, '0')
}
