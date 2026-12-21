import request from './request'

/**
 * 后台用户列表（仅超级管理员）。
 */
export function listAdminUsers(params) {
  return request.get('/admin/users', { params })
}

/**
 * 重新分配用户角色。
 */
export function updateUserRoles(id, roleCodes, reason) {
  return request.put(`/admin/users/${id}/roles`, { roleCodes, reason })
}

/**
 * 启用 / 禁用账号。
 */
export function updateUserStatus(id, status, reason) {
  return request.put(`/admin/users/${id}/status`, { status, reason })
}

/**
 * 超管重置指定用户密码。
 * 对应接口：POST /api/v1/admin/users/{id}/reset-password
 */
export function resetUserPassword(id, payload = {}) {
  return request.post(`/admin/users/${id}/reset-password`, payload)
}
