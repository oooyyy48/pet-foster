export const roleSegments = { CUSTOMER: 'customer', INSTITUTION: 'institution', ADMIN: 'admin' }

export function notificationTarget(role, entry) {
  const prefix = roleSegments[role]
  const id = entry.resourceId
  if (!prefix || typeof id !== 'string' || !/^[1-9]\d*$/.test(id)) return null
  switch (entry.resourceType) {
    case 'ORDER':
      return { name: prefix + '-order', params: { id },
        hash: entry.category === 'ORDER_MESSAGE' ? '#order-conversation'
          : entry.category === 'REVIEW_REPLY' ? '#order-review'
            : entry.category === 'HEALTH_ABNORMAL' && role === 'CUSTOMER' ? '#health-records' : undefined }
    case 'COMPLAINT':
      return { name: prefix + '-complaint', params: { id } }
    case 'INSTITUTION_REVIEW':
      if (role === 'ADMIN') return { name: 'admin-institution-review', params: { id } }
      if (role === 'INSTITUTION') return { name: 'institution-review-history', query: { reviewId: id } }
      return null
    case 'REVIEW':
      if (role === 'INSTITUTION') return { name: 'institution-reviews' }
      if (role === 'ADMIN') {
        return { name: 'admin-reviews', query: entry.category === 'REVIEW_REPORT' ? { reported: 'true' } : {} }
      }
      return null
    case 'SERVICE_PACKAGE':
      return role === 'INSTITUTION' ? { name: 'institution-capacity', params: { id } } : null
    default:
      return null
  }
}
