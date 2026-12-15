export const staffAccountRoute = 'institution-staff-account'
export const isInstitutionStaff = account => account?.institutionRole === 'STAFF'

const fulfillmentRoutes = new Set(['institution-dashboard', 'institution-notifications', 'institution-orders', 'institution-order'])

export function canUseInstitutionRoute(account, routeName) {
  if (account?.role !== 'INSTITUTION') return false
  if (account.mustChangePassword) return isInstitutionStaff(account) && routeName === staffAccountRoute
  if (routeName === staffAccountRoute) return isInstitutionStaff(account)
  const permission = fulfillmentRoutes.has(routeName) ? 'FULFILLMENT'
    : routeName === 'institution-staff' ? 'MANAGE_STAFF' : 'MANAGE_INSTITUTION'
  // Earlier identity responses only represented the owning account.
  return account.permissions?.includes(permission) ?? !isInstitutionStaff(account)
}
