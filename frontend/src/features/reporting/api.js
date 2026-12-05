import { downloadHttp, http } from '@/shared/api/http'

export const reportPaths = {
  institution: '/institution/reports/orders',
  institutionDashboard: '/institution/dashboard',
}
export const getReport = (mode, params, signal) => http.get(reportPaths[mode], { params, signal })
export const getPlatformSnapshot = signal => http.get('/admin/dashboard/overview', { signal })
export const getPlatformReport = (params, signal) => http.get('/admin/dashboard/report', { params, signal })
export const getReportInstitutions = (keyword, signal) => http.get('/admin/dashboard/report/institutions', { params: { keyword }, signal })
export const getReportEvents = (params, signal) => http.get('/admin/dashboard/report/events', { params, signal })
export const exportPlatformReport = (params, signal) => downloadHttp.get('/admin/dashboard/report/export', { params, signal })
export const exportOrders = (params, signal) => downloadHttp.get(reportPaths.institution + '/export', { params, signal })
export const customers = (path, params, signal) => http.get('/institution/customers' + path, { params, signal })
