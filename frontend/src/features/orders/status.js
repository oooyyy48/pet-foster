export const orderStatuses = {
  PENDING_CONFIRMATION: '待机构确认',
  AWAITING_PAYMENT: '待支付',
  CONFIRMED: '已确认',
  CHECKED_IN: '已入住',
  COMPLETED: '已完成',
  REJECTED: '已拒单',
  CANCELLED: '已取消',
  REFUND_PENDING: '退款审核中',
  REFUNDED: '已退款',
}

export function operationalPaymentStatus(order) {
  if (order.status === 'REFUNDED') return '已退款'
  if (order.paidAt) return '已支付'
  return order.status === 'AWAITING_PAYMENT' ? '待支付' : '未支付'
}

export const timelineReasons = {
  CONFIRMATION_TIMEOUT: '机构确认超时',
  PAYMENT_TIMEOUT: '支付超时关闭',
  CUSTOMER_CANCELLED: '用户取消',
  PAID: '模拟钱包支付',
  CHECKED_IN: '登记入住',
  ADMIN_LATE_CHECK_IN: '平台补办迟到入住',
  CHECKED_OUT: '登记离店',
  ADMIN_CHECKED_OUT_OVERDUE: '管理员登记逾期离店',
  ADMIN_CANCELLED_OVERDUE: '管理员关闭逾期订单',
  ADMIN_REFUND_REQUESTED_OVERDUE: '管理员发起逾期退款审核',
  REFUND_REQUESTED: '提交退款申请',
  REFUND_REJECTED: '退款申请驳回',
  REFUND_APPROVED: '退款已入账',
}
