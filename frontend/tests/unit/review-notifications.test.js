import { describe, expect, it } from 'vitest'
import { notificationTarget } from '@/features/notifications/targets'

describe('review notification targets', () => {
  it('routes a new review to the institution review page', () => {
    expect(notificationTarget('INSTITUTION', { resourceType: 'REVIEW', resourceId: '7', category: 'REVIEW' }))
      .toEqual({ name: 'institution-reviews' })
  })

  it('routes a review report to the filtered admin governance page', () => {
    expect(notificationTarget('ADMIN', { resourceType: 'REVIEW', resourceId: '7', category: 'REVIEW_REPORT' }))
      .toEqual({ name: 'admin-reviews', query: { reported: 'true' } })
  })

  it('routes a review reply to the order review anchor', () => {
    expect(notificationTarget('CUSTOMER', { resourceType: 'ORDER', resourceId: '9', category: 'REVIEW_REPLY' }))
      .toEqual({ name: 'customer-order', params: { id: '9' }, hash: '#order-review' })
  })
})
