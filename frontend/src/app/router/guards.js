import { useSessionStore } from '@/features/auth/session.store'
import { useInstitutionProfile } from '@/features/institution/profile.store'
import { loginTarget, resolveRedirect, roleHome } from './access'
import { canUseInstitutionRoute, isInstitutionStaff, staffAccountRoute } from './institution-access'

export function installGuards(router, pinia) {
  const session = useSessionStore(pinia)
  const institution = useInstitutionProfile(pinia)

  router.beforeEach(async (to) => {
    if (!to.meta.requiresAuth && !to.meta.guestOnly && !session.account?.mustChangePassword) return
    try {
      await session.restore()
      const account = session.account
      if (account?.mustChangePassword && to.name !== staffAccountRoute) return { name: staffAccountRoute, replace: true }
      if (to.meta.guestOnly) {
        if (account) return resolveRedirect(router, to.query.redirect, account.role) || roleHome[account.role]
        return
      }
      if (!account) return loginTarget(to.fullPath, session.expired ? 'expired' : undefined)
      if (!to.meta.roles.includes(account.role)) {
        return { name: 'forbidden', query: { role: to.meta.roles[0] }, replace: true }
      }
      if (to.meta.siteOwner && !account.siteOwner) return { name: 'forbidden', replace: true }
      if (account.role === 'INSTITUTION') {
        if (!canUseInstitutionRoute(account, to.name)) return { name: 'forbidden', replace: true }
        if (isInstitutionStaff(account)) return
        if (to.name === 'institution-review-history' && to.query.reviewId && to.query.reviewId !== router.currentRoute.value.query.reviewId) institution.reset()
        const profile = await institution.load()
        if (session.account !== account) return loginTarget(to.fullPath, session.expired ? 'expired' : undefined)
        const approved = profile?.status === 'APPROVED'
        if (!approved && to.name !== 'institution-onboarding' && !to.meta.beforeApproval) return { name: 'institution-onboarding' }
        if (approved && to.name === 'institution-onboarding') return { name: 'institution-dashboard' }
      }
    } catch (error) {
      if (!session.current().token) {
        if (to.meta.requiresAuth) return loginTarget(to.fullPath, session.expired ? 'expired' : undefined)
        return
      }
      if (error.status === 403) return { name: 'forbidden', replace: true }
      // Leave the login form reachable when a saved session cannot be checked.
      if (!to.meta.guestOnly) {
        return { name: 'session-unavailable', query: { redirect: to.fullPath }, replace: true }
      }
    }
  })
}
