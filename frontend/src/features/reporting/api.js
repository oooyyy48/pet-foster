import { downloadHttp, http } from '@/shared/api/http'

const institutionReport = '/institution/reports/orders'
export const getReport = (params, signal) => http.get(institutionReport, { params, signal })
export const getInstitutionFulfillment = (params, signal) => http.get('/institution/dashboard/fulfillment', { params, signal })
export const getPlatformSnapshot = signal => http.get('/admin/dashboard/overview', { signal })
export const getBookingReconciliation = signal => http.get('/admin/dashboard/reconciliation', { signal })
export const getPlatformReport = (params, signal) => http.get('/admin/dashboard/report', { params, signal })
export const getReportInstitutions = (keyword, signal) => http.get('/admin/dashboard/report/institutions', { params: { keyword }, signal })
export const getReportEvents = (params, signal) => http.get('/admin/dashboard/report/events', { params, signal })
export const exportPlatformReport = (params, signal) => downloadHttp.get('/admin/dashboard/report/export', { params, signal })
export const exportOrders = (params, signal) => downloadHttp.get(institutionReport + '/export', { params, signal })
export const customers = (path, params, signal) => http.get('/institution/customers' + path, { params, signal })
export const customerSummary = signal => http.get('/institution/customers/summary', { signal })
