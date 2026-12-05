export const complaintStatuses = { OPEN: '待处理', IN_PROGRESS: '处理中', RESOLVED: '已解决', REJECTED: '已驳回' }
export const complaintCategories = { SERVICE: '寄养服务', HEALTH: '宠物照护', PAYMENT: '费用与退款', OTHER: '其他' }
export const complaintClosed = (status) => status === 'RESOLVED' || status === 'REJECTED'
