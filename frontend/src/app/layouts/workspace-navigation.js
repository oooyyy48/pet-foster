import {
  Activity, BookOpen, Building2, CalendarDays, ChartNoAxesColumnIncreasing, ClipboardList,
  ClipboardCheck, Headset, History, LayoutDashboard, LifeBuoy, ListChecks, MessageSquare,
  MessagesSquare, Package, ReceiptText, RotateCcw, Settings, ShieldCheck, SlidersHorizontal,
  Star, Users, Wallet,
} from 'lucide-vue-next'
import { canUseInstitutionRoute, isInstitutionStaff, staffAccountRoute } from '@/app/router/institution-access'

const link = (name, label, icon, detailRoutes = []) => ({ id: name, to: { name }, label, icon, detailRoutes })
const group = (id, label, icon, children) => ({ id, label, icon, children })

const finance = group('admin-money', '财务管理', Wallet, [
  link('admin-finance', '平台收益', ChartNoAxesColumnIncreasing),
  link('admin-finance-withdrawals', '提现审核', ReceiptText),
])

export function adminNavigation(siteOwner) {
  return [
    link('admin-dashboard', '管理看板', LayoutDashboard),
    group('admin-access', '账号与机构', Users, [
      link('admin-accounts', '账号管理', Users),
      link('admin-institution-reviews', '机构审核', ClipboardCheck, ['admin-institution-review']),
    ]),
    group('admin-operations', '订单管理', ClipboardList, [
      link('admin-orders', '平台订单', CalendarDays, ['admin-order']),
      link('admin-refunds', '退款审核', RotateCcw, ['admin-refund']),
    ]),
    ...(siteOwner ? [finance] : []),
    group('admin-support', '客服与投诉', LifeBuoy, [
      link('admin-complaints', '投诉管理', MessageSquare, ['admin-complaint']),
      link('admin-reviews', '评价治理', Star),
      group('admin-assistant', 'AI 客服管理', Headset, [
        link('admin-assistant-knowledge', '知识库', BookOpen, ['admin-assistant-knowledge-new', 'admin-assistant-knowledge-edit']),
        link('admin-assistant-conversations', '会话摘要', MessagesSquare, ['admin-assistant-conversation']),
        link('admin-assistant-runs', '运行记录', ListChecks, ['admin-assistant-run']),
        link('admin-assistant-health', '健康状态', Activity),
      ]),
    ]),
    group('admin-system', '系统设置', Settings, [
      link('admin-settings', '平台参数', SlidersHorizontal),
      link('admin-security', '账号安全', ShieldCheck),
    ]),
  ]
}

const auditHistory = link('institution-review-history', '审核历史', History)
const onboarding = link('institution-onboarding', '机构入驻', Building2)
const institutionMenu = [
  link('institution-dashboard', '机构工作台', LayoutDashboard),
  group('institution-operations', '寄养运营', ClipboardList, [
    link('institution-orders', '寄养预约', CalendarDays, ['institution-order']),
    link('institution-services', '寄养套餐', Package, ['institution-service-new', 'institution-service-edit', 'institution-capacity']),
    link('institution-customers', '机构客户', Users, ['institution-customer']),
  ]),
  group('institution-feedback', '客户反馈', MessagesSquare, [
    link('institution-reviews', '评价管理', Star),
    link('institution-complaints', '投诉管理', MessageSquare, ['institution-complaint']),
  ]),
  group('institution-money', '报表与财务', Wallet, [
    link('institution-reports', '订单报表', ChartNoAxesColumnIncreasing),
    link('institution-wallet', '机构钱包', Wallet),
  ]),
  group('institution-management', '机构管理', Building2, [
    link('institution-profile', '机构资料', Building2),
    link('institution-staff', '员工管理', Users),
    auditHistory,
  ]),
]

export function institutionNavigation(profile, routeName, account) {
  if (isInstitutionStaff(account)) {
    const items = [institutionMenu[0], institutionMenu[1].children[0], link(staffAccountRoute, '账号安全', ShieldCheck)]
    return items.filter(item => canUseInstitutionRoute(account, item.id))
  }
  if (profile?.status === 'APPROVED') {
    if (!account) return institutionMenu
    return institutionMenu.map(item => item.children
      ? { ...item, children: item.children.filter(child => canUseInstitutionRoute(account, child.id)) }
      : item).filter(item => item.children ? item.children.length : canUseInstitutionRoute(account, item.id))
  }
  return profile || routeName === auditHistory.id ? [onboarding, auditHistory] : [onboarding]
}

export function currentMenuPath(items, routeName) {
  for (const item of items) {
    if (item.children) {
      const path = currentMenuPath(item.children, routeName)
      if (path.length) return [item, ...path]
    } else if (item.to.name === routeName || item.detailRoutes.includes(routeName)) {
      return [item]
    }
  }
  return []
}
