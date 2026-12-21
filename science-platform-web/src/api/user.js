import request from './request'

/**
 * 更新本人资料。
 * 对应接口：PUT /api/v1/users/me
 */
export function updateMyProfile(payload) {
  return request.put('/users/me', payload)
}

/**
 * 修改本人密码。
 * 对应接口：PUT /api/v1/users/me/password
 */
export function changeMyPassword(payload) {
  return request.put('/users/me/password', payload)
}
