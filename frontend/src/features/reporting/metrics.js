import { cents, formatMoney } from '@/shared/lib/money'

export const reportMetrics = [
  ['createdOrders', '新建订单'], ['completedOrders', '完成订单'], ['payments', '支付笔数'], ['refunds', '退款笔数'],
  ['paidAmount', '支付额', true], ['refundedAmount', '退款额', true], ['netAmount', '净额', true], ['topupAmount', '充值额', true],
]

export function reportFilename(disposition, from, to) {
  return disposition?.match(/filename="?([\w.-]+\.csv)"?(?:;|$)/i)?.[1] || 'orders-' + from + '-' + to + '.csv'
}

export function formatQueueAge(seconds) {
  const minutes = Math.floor(seconds / 60)
  if (minutes < 1) return '不足 1 分钟'
  const hours = Math.floor(minutes / 60)
  if (hours < 1) return `${minutes} 分钟`
  const days = Math.floor(hours / 24)
  if (days < 1) return `${hours} 小时${minutes % 60 ? ` ${minutes % 60} 分钟` : ''}`
  return `${days} 天${hours % 24 ? ` ${hours % 24} 小时` : ''}`
}

export const reportEventTypes = {
  CREATED: '新建订单',
  COMPLETED: '完成订单',
  PAYMENT: '模拟支付',
  REFUND: '模拟退款',
}

export const eventsByMetric = {
  createdOrders: 'CREATED', completedOrders: 'COMPLETED', paidAmount: 'PAYMENT', refundedAmount: 'REFUND',
}

export function comparisonChange(current, prior, monetary) {
  const asInteger = value => {
    if (!monetary) return BigInt(value)
    const raw = String(value)
    return raw.startsWith('-') ? -cents(raw.slice(1)) : cents(raw)
  }
  const baseline = asInteger(prior)
  const delta = asInteger(current) - baseline
  const magnitude = delta < 0n ? -delta : delta
  const sign = delta < 0n ? '−' : delta > 0n ? '+' : ''
  const difference = monetary
    ? sign + formatMoney(`${magnitude / 100n}.${String(magnitude % 100n).padStart(2, '0')}`)
    : sign + magnitude.toLocaleString('zh-CN')
  const tenths = baseline > 0n ? (magnitude * 1000n + baseline / 2n) / baseline : null
  const percent = tenths === null ? null : `${tenths === 0n ? '' : sign}${tenths / 10n}.${tenths % 10n}%`
  return { difference, percent }
}
