import { describe, expect, it } from 'vitest'
import { canUseInstitutionRoute, staffAccountRoute } from '../../src/app/router/institution-access'
import { operationalPaymentStatus } from '../../src/features/orders/status'

describe('institution staff access', () => {
  const staff = { role: 'INSTITUTION', institutionRole: 'STAFF', permissions: ['FULFILLMENT'] }

  it('keeps fulfillment and own security accessible but excludes manager routes', () => {
    for (const route of ['institution-dashboard', 'institution-orders', 'institution-order', 'institution-notifications', staffAccountRoute]) {
      expect(canUseInstitutionRoute(staff, route)).toBe(true)
      expect(canUseInstitutionRoute({ ...staff, mustChangePassword: true }, route)).toBe(route === staffAccountRoute)
    }
    for (const route of ['institution-wallet', 'institution-staff', 'institution-profile', 'future-route']) {
      expect(canUseInstitutionRoute(staff, route)).toBe(false)
    }
    expect(canUseInstitutionRoute({ ...staff, permissions: [] }, 'institution-orders')).toBe(false)
    expect(canUseInstitutionRoute({ role: 'INSTITUTION' }, 'institution-staff')).toBe(true)
  })

  it('describes payment state without needing price fields', () => {
    expect(operationalPaymentStatus({ status: 'AWAITING_PAYMENT' })).toBe('待支付')
    expect(operationalPaymentStatus({ status: 'CHECKED_IN', paidAt: '2026-12-10T10:00:00Z' })).toBe('已支付')
    expect(operationalPaymentStatus({ status: 'REFUNDED', paidAt: '2026-12-10T10:00:00Z' })).toBe('已退款')
  })
})
