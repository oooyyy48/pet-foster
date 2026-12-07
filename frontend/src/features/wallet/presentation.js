import { ArrowDownLeft, ArrowUpRight, Building2, CircleDollarSign, Clock3, CreditCard, MessageCircle, Smartphone, Wallet } from 'lucide-vue-next'

export const icons = { Building2, Clock3, Wallet }
export const topupMethods = [
  { value: 'WECHAT', label: '模拟微信', hint: '扫码快捷支付', icon: MessageCircle },
  { value: 'ALIPAY', label: '模拟支付宝', hint: '账户余额 / 花呗', icon: Smartphone },
  { value: 'BANK_CARD', label: '模拟银行卡', hint: '储蓄卡 / 信用卡', icon: CreditCard },
]
export const transactionTypes = {
  DEMO_TOPUP: { label: '模拟充值', icon: ArrowDownLeft },
  ORDER_PAYMENT: { label: '订单支付', icon: ArrowUpRight },
  ORDER_REFUND: { label: '订单退款', icon: ArrowDownLeft },
  ORDER_SETTLEMENT: { label: '订单结算', icon: ArrowDownLeft },
  PLATFORM_COMMISSION: { label: '平台抽成', icon: CircleDollarSign },
  WITHDRAWAL_REQUESTED: { label: '申请提现', icon: ArrowUpRight },
  WITHDRAWAL_APPROVED: { label: '模拟提现到账', icon: ArrowUpRight },
  WITHDRAWAL_REJECTED: { label: '提现解冻', icon: ArrowDownLeft },
}
export const statuses = {
  COMPLETED: '已入账', PENDING: '待审核', APPROVED: '已模拟到账', REJECTED: '已驳回',
}

export function moneyTone(direction) {
  return direction === 'CREDIT' ? 'in' : direction === 'DEBIT' || direction === 'OUT' ? 'out' : 'neutral'
}
