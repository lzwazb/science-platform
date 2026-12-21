import request from './request'

/**
 * 操作审计日志分页查询。
 * 对应接口：GET /api/v1/admin/operation-logs
 *
 * @param {{page?: number, size?: number, module?: string, action?: string, keyword?: string}} params
 */
export function listOperationLogs(params) {
  return request.get('/admin/operation-logs', { params })
}

/**
 * 后台仪表盘可视化统计数据。
 * 对应接口：GET /api/v1/admin/dashboard/charts
 */
export function getAdminDashboardCharts() {
  return request.get('/admin/dashboard/charts')
}
