import { createRouter, createWebHistory } from 'vue-router'
import { installGuards } from './guards'
import { installPageEntrance } from './page-entrance'
import { homeScroll, headerOffset, scrollHome } from '@/features/landing/home-scroll'

const routes = [
  {
    path: '/',
    component: () => import('@/app/layouts/PublicLayout.vue'),
    children: [
      { path: '', name: 'home', component: () => import('@/features/landing/HomePage.vue') },
      { path: 'features', name: 'platform-features', meta: { title: '三端特色功能' }, component: () => import('@/features/landing/PlatformFeatures.vue') },
      { path: 'institutions', name: 'institutions', meta: { title: '查找寄养机构' }, component: () => import('@/features/catalog/SearchPage.vue') },
      { path: 'institutions/:id', name: 'institution-detail', meta: { title: '机构详情' }, component: () => import('@/features/catalog/InstitutionDetailPage.vue') },
      { path: 'login', name: 'login', meta: { guestOnly: true, title: '登录' }, component: () => import('@/features/auth/AuthPage.vue') },
      { path: 'register', name: 'register', meta: { guestOnly: true, title: '注册' }, component: () => import('@/features/auth/AuthPage.vue') },
      { path: '403', name: 'forbidden', meta: { system: true, title: '访问受限' }, component: () => import('@/app/pages/RouteStatusPage.vue') },
      { path: '404', name: 'resource-not-found', meta: { system: true, title: '资源不存在或无法访问' }, component: () => import('@/app/pages/RouteStatusPage.vue') },
      { path: 'session-unavailable', name: 'session-unavailable', meta: { system: true, title: '连接失败' }, component: () => import('@/app/pages/RouteStatusPage.vue') },
      { path: ':pathMatch(.*)*', name: 'not-found', meta: { system: true, title: '页面不存在' }, component: () => import('@/app/pages/RouteStatusPage.vue') },
    ],
  },
  {
    path: '/account',
    component: () => import('@/app/layouts/CustomerLayout.vue'),
    meta: { requiresAuth: true, roles: ['CUSTOMER'] },
    children: [
      { path: '', name: 'customer-home', meta: { title: '我的寄养' }, component: () => import('@/features/customer-home/CustomerHomePage.vue') },
      { path: 'orders', name: 'customer-orders', meta: { title: '我的预约', orderRole: 'customer' }, component: () => import('@/features/orders/OrderListPage.vue') },
      { path: 'orders/:id', name: 'customer-order', meta: { title: '预约详情', orderRole: 'customer' }, component: () => import('@/features/orders/OrderDetailPage.vue') },
      { path: 'wallet', name: 'customer-wallet', meta: { title: '模拟钱包' }, component: () => import('@/features/wallet/WalletPage.vue') },
      { path: 'reviews', name: 'customer-reviews', meta: { title: '寄养评价' }, component: () => import('@/features/community/CustomerReviewsPage.vue') },
      { path: 'favorites', name: 'customer-favorites', meta: { title: '我的收藏' }, component: () => import('@/features/community/FavoritesPage.vue') },
      { path: 'complaints/:id', name: 'customer-complaint', meta: { title: '投诉详情', complaintRole: 'customer' }, component: () => import('@/features/community/ComplaintDetailPage.vue') },
      { path: 'notifications', name: 'customer-notifications', meta: { title: '站内通知' }, component: () => import('@/features/notifications/InboxPage.vue') },
      { path: 'profile', name: 'customer-profile', meta: { title: '个人资料' }, component: () => import('@/features/customer-profile/CustomerProfilePage.vue') },
      { path: 'pets', name: 'customer-pets', meta: { title: '我的宠物' }, component: () => import('@/features/customer-profile/PetsPage.vue') },
      { path: 'assistant', name: 'customer-assistant', meta: { title: 'AI 客服' }, component: () => import('@/features/assistant/SessionListPage.vue') },
      { path: 'assistant/:id', name: 'customer-assistant-chat', meta: { title: '客服会话' }, component: () => import('@/features/assistant/ConversationPage.vue') },
      { path: 'booking/:serviceId', name: 'customer-booking', meta: { title: '预约准备' }, component: () => import('@/features/orders/BookingPage.vue') },
    ],
  },
  {
    path: '/institution',
    component: () => import('@/app/layouts/InstitutionLayout.vue'),
    meta: { requiresAuth: true, roles: ['INSTITUTION'] },
    children: [
      { path: '', redirect: { name: 'institution-dashboard' } },
      { path: 'dashboard', name: 'institution-dashboard', meta: { title: '机构工作台' }, component: () => import('@/features/reporting/InstitutionFulfillmentPage.vue') },
      { path: 'wallet', name: 'institution-wallet', meta: { title: '机构钱包' }, component: () => import('@/features/wallet/InstitutionWalletPage.vue') },
      { path: 'reports', name: 'institution-reports', meta: { title: '订单报表' }, component: () => import('@/features/reporting/ReportsPage.vue') },
      { path: 'customers', name: 'institution-customers', meta: { title: '机构客户' }, component: () => import('@/features/reporting/customers/CustomerListPage.vue') },
      { path: 'customers/:id', name: 'institution-customer', meta: { title: '客户档案' }, component: () => import('@/features/reporting/customers/CustomerProfilePage.vue') },
      { path: 'orders', name: 'institution-orders', meta: { title: '寄养预约', orderRole: 'institution' }, component: () => import('@/features/orders/OrderListPage.vue') },
      { path: 'orders/:id', name: 'institution-order', meta: { title: '预约详情', orderRole: 'institution' }, component: () => import('@/features/orders/OrderDetailPage.vue') },
      { path: 'reviews', name: 'institution-reviews', meta: { title: '评价管理' }, component: () => import('@/features/community/ReviewWorkspace.vue') },
      { path: 'complaints', name: 'institution-complaints', meta: { title: '投诉管理', complaintRole: 'institution' }, component: () => import('@/features/community/ComplaintListPage.vue') },
      { path: 'complaints/:id', name: 'institution-complaint', meta: { title: '投诉详情', complaintRole: 'institution' }, component: () => import('@/features/community/ComplaintDetailPage.vue') },
      { path: 'notifications', name: 'institution-notifications', meta: { title: '站内通知', beforeApproval: true }, component: () => import('@/features/notifications/InboxPage.vue') },
      { path: 'onboarding', name: 'institution-onboarding', meta: { title: '机构入驻' }, component: () => import('@/features/institution/OnboardingPage.vue') },
      { path: 'profile', name: 'institution-profile', meta: { title: '机构资料' }, component: () => import('@/features/institution/InstitutionProfilePage.vue') },
      { path: 'staff', name: 'institution-staff', meta: { title: '员工管理' }, component: () => import('@/features/institution/staff/StaffPage.vue') },
      { path: 'my-account', name: 'institution-staff-account', meta: { title: '账号安全' }, component: () => import('@/features/institution/staff/StaffAccountPage.vue') },
      { path: 'review-history', name: 'institution-review-history', meta: { title: '审核历史', beforeApproval: true }, component: () => import('@/features/institution/OnboardingPage.vue') },
      { path: 'services', name: 'institution-services', meta: { title: '寄养套餐' }, component: () => import('@/features/institution/ServicesPage.vue') },
      { path: 'services/new', name: 'institution-service-new', meta: { title: '新建套餐' }, component: () => import('@/features/institution/ServiceEditPage.vue') },
      { path: 'services/:id/edit', name: 'institution-service-edit', meta: { title: '编辑套餐' }, component: () => import('@/features/institution/ServiceEditPage.vue') },
      { path: 'services/:id/capacity', name: 'institution-capacity', meta: { title: '日容量' }, component: () => import('@/features/institution/CapacityPage.vue') },
    ],
  },
  {
    path: '/admin',
    component: () => import('@/app/layouts/AdminLayout.vue'),
    meta: { requiresAuth: true, roles: ['ADMIN'] },
    children: [
      { path: '', redirect: { name: 'admin-dashboard' } },
      { path: 'dashboard', name: 'admin-dashboard', meta: { title: '管理看板' }, component: () => import('@/features/reporting/AdminDashboard.vue') },
      { path: 'finance', name: 'admin-finance', meta: { title: '平台收益', siteOwner: true }, component: () => import('@/features/wallet/AdminFinancePage.vue') },
      { path: 'finance/withdrawals', name: 'admin-finance-withdrawals', meta: { title: '机构提现审核', siteOwner: true }, props: { withdrawals: true }, component: () => import('@/features/wallet/AdminFinancePage.vue') },
      { path: 'accounts', name: 'admin-accounts', meta: { title: '账号管理' }, component: () => import('@/features/administration/AccountsPage.vue') },
      { path: 'security', name: 'admin-security', meta: { title: '账号安全' }, props: { pageEntrance: true }, component: () => import('@/features/auth/RecoveryCodeSettings.vue') },
      { path: 'settings', name: 'admin-settings', meta: { title: '平台参数' }, component: () => import('@/features/administration/SettingsPage.vue') },
      {
        path: 'assistant',
        component: () => import('@/features/assistant/AdminAssistantLayout.vue'),
        children: [
          { path: '', redirect: { name: 'admin-assistant-knowledge' } },
          { path: 'knowledge', name: 'admin-assistant-knowledge', meta: { title: '客服知识库', assistantList: 'knowledge' }, component: () => import('@/features/assistant/AdminAssistantList.vue') },
          { path: 'knowledge/new', name: 'admin-assistant-knowledge-new', meta: { title: '新建客服知识' }, component: () => import('@/features/assistant/KnowledgePage.vue') },
          { path: 'knowledge/:id', name: 'admin-assistant-knowledge-edit', meta: { title: '编辑客服知识' }, component: () => import('@/features/assistant/KnowledgePage.vue') },
          { path: 'conversations', name: 'admin-assistant-conversations', meta: { title: '客服会话摘要', assistantList: 'conversations' }, component: () => import('@/features/assistant/AdminAssistantList.vue') },
          { path: 'conversations/:id', name: 'admin-assistant-conversation', meta: { title: '客服会话详情' }, component: () => import('@/features/assistant/AdminConversationPage.vue') },
          { path: 'runs', name: 'admin-assistant-runs', meta: { title: '客服运行记录', assistantList: 'runs' }, component: () => import('@/features/assistant/AdminAssistantList.vue') },
          { path: 'runs/:id', name: 'admin-assistant-run', meta: { title: '客服运行详情' }, component: () => import('@/features/assistant/AdminRunPage.vue') },
          { path: 'health', name: 'admin-assistant-health', meta: { title: '客服健康状态' }, component: () => import('@/features/assistant/AssistantHealthPage.vue') },
        ],
      },
      { path: 'orders', name: 'admin-orders', meta: { title: '平台订单', orderRole: 'admin' }, component: () => import('@/features/orders/OrderListPage.vue') },
      { path: 'institution-reviews', name: 'admin-institution-reviews', meta: { title: '机构审核' }, component: () => import('@/features/institution/ReviewQueuePage.vue') },
      { path: 'institution-reviews/:id', name: 'admin-institution-review', meta: { title: '审核详情' }, component: () => import('@/features/institution/ReviewDetailPage.vue') },
      { path: 'refunds', name: 'admin-refunds', meta: { title: '退款审核' }, component: () => import('@/features/refunds/RefundQueuePage.vue') },
      { path: 'refunds/:id', name: 'admin-refund', meta: { title: '退款详情' }, component: () => import('@/features/refunds/RefundDetailPage.vue') },
      { path: 'orders/:id', name: 'admin-order', meta: { title: '预约详情', orderRole: 'admin' }, component: () => import('@/features/orders/OrderDetailPage.vue') },
      { path: 'complaints', name: 'admin-complaints', meta: { title: '投诉管理', complaintRole: 'admin' }, component: () => import('@/features/community/ComplaintListPage.vue') },
      { path: 'complaints/:id', name: 'admin-complaint', meta: { title: '投诉详情', complaintRole: 'admin' }, component: () => import('@/features/community/ComplaintDetailPage.vue') },
      { path: 'reviews', name: 'admin-reviews', meta: { title: '评价治理' }, component: () => import('@/features/community/AdminReviewListPage.vue') },
      { path: 'notifications', name: 'admin-notifications', meta: { title: '站内通知' }, component: () => import('@/features/notifications/InboxPage.vue') },
    ],
  },
]

export function makeRouter(pinia) {
  const router = createRouter({
    history: createWebHistory(import.meta.env.BASE_URL),
    routes,
    scrollBehavior(to, from, savedPosition) {
      const target = to.hash && document.getElementById(to.hash.slice(1))
      if (to.name === 'home') {
        if (target) (target.querySelector('h2[tabindex]') || target).focus({ preventScroll: true })
        if (savedPosition) {
          if (!homeScroll.lenis) return savedPosition
          homeScroll.lenis.scrollTo(savedPosition.top, { immediate: true, force: true })
        } else if (target) {
          scrollHome(target, from.name === 'home')
        } else {
          scrollHome()
          homeScroll.resetFlow?.()
        }
        return
      }
      if (target) {
        (target.querySelector('h2[tabindex]') || target).focus({ preventScroll: true })
        const margin = to.meta.requiresAuth ? 16 : headerOffset() + 14
        return { el: target, top: margin }
      }
      if (savedPosition) return savedPosition
      if (to.path !== from.path || from.hash) return { top: 0 }
    },
  })
  installGuards(router, pinia)
  installPageEntrance(router)
  router.afterEach((to, from, failure) => {
    if (!failure) document.title = to.meta.title ? to.meta.title + ' · 爪爪邻居' : '爪爪邻居 · 宠物寄养'
  })
  return router
}
