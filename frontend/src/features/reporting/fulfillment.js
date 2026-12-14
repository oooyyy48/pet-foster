import { pageNumber } from '@/shared/lib/fields'

export const fulfillmentQueues = [
  { key: 'ACCEPT', count: 'awaitingConfirmation', label: '待接单', action: '处理接单', hash: '#order-actions',
    description: '按接单截止时间排序。', empty: '没有待接单的预约。' },
  { key: 'CHECK_IN', count: 'checkIns', label: '待入住', action: '登记入住', hash: '#order-actions',
    description: '今日计划入住，已付款、未登记。', empty: '今天没有待登记入住的订单。' },
  { key: 'DAILY_RECORD', count: 'dailyRecords', label: '待填日报', action: '填写日报', hash: '#health-records',
    description: '已入住且尚未填写今日健康日报的宠物。', empty: '今天没有待填写的健康日报。' },
  { key: 'CHECK_OUT', count: 'checkOuts', label: '待离店', action: '登记离店', hash: '#order-actions',
    description: '今日应离店及已逾期的订单，逾期优先。', empty: '没有到期未登记离店的订单。' },
]

export function fulfillmentQuery(query) {
  const queue = fulfillmentQueues.find((item) => item.key === query.queue)?.key || 'CHECK_IN'
  return { queue, page: typeof query.page === 'string' && /^\d{1,6}$/.test(query.page) ? pageNumber(query.page) : 1 }
}

export function fulfillmentLocation(queue, page = 1) {
  return { name: 'institution-dashboard', query: { queue, page: page > 1 ? page : undefined } }
}
