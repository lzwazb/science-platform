import request from './request'

// ---------------- 点赞 ----------------

/** 点赞（幂等） */
export function like(targetType, targetId) {
  return request.post('/interactions/likes', { targetType, targetId })
}

/** 取消点赞（幂等） */
export function unlike(targetType, targetId) {
  return request.delete('/interactions/likes', { data: { targetType, targetId } })
}

// ---------------- 收藏 ----------------

/** 收藏（幂等） */
export function favorite(targetType, targetId) {
  return request.post('/interactions/favorites', { targetType, targetId })
}

/** 取消收藏（幂等） */
export function unfavorite(targetType, targetId) {
  return request.delete('/interactions/favorites', { data: { targetType, targetId } })
}

/**
 * 记录一次分享传播（游客与登录用户均可触发）。
 */
export function recordShare(targetType, targetId) {
  return request.post('/interactions/share', { targetType, targetId })
}

/**
 * 查询某目标的互动状态与计数（游客可访问）。
 */
export function getInteractionStatus(targetType, targetId) {
  return request.get('/interactions/status', { params: { targetType, targetId } })
}

/**
 * 我的收藏。
 */
export function listMyFavorites(params) {
  return request.get('/interactions/favorites/mine', { params })
}

// ---------------- 评论 ----------------

/**
 * 按目标查询评论。
 */
export function listComments(params) {
  return request.get('/comments', { params })
}

/**
 * 发表评论或回复。
 */
export function createComment(payload) {
  return request.post('/comments', payload)
}

/**
 * 删除评论（本人或管理员）。
 */
export function deleteComment(id) {
  return request.delete(`/comments/${id}`)
}

// ---------------- 内容反馈 ----------------

/**
 * 提交内容反馈。
 */
export function submitFeedback(payload) {
  return request.post('/feedback', payload)
}

/**
 * 我的反馈记录。
 */
export function listMyFeedback(params) {
  return request.get('/feedback/mine', { params })
}

// ---------------- 后台反馈 ----------------

/**
 * 后台反馈列表。
 */
export function listAdminFeedback(params) {
  return request.get('/admin/feedback', { params })
}

/**
 * 处理反馈。
 */
export function handleFeedback(id, payload) {
  return request.post(`/admin/feedback/${id}/handle`, payload)
}

// ---------------- 后台评论管理 ----------------

/**
 * 后台评论列表：跨内容检索，可按目标类型、状态、关键词筛选，含已删除评论。
 */
export function listAdminComments(params) {
  return request.get('/admin/comments', { params })
}

/**
 * 后台隐藏评论（前台不可见，可恢复）。
 */
export function hideAdminComment(id) {
  return request.post(`/admin/comments/${id}/hide`)
}

/**
 * 后台恢复显示已隐藏评论。
 */
export function restoreAdminComment(id) {
  return request.post(`/admin/comments/${id}/restore`)
}

/**
 * 后台批量隐藏正常状态评论。
 */
export function batchHideAdminComments(ids) {
  return request.post('/admin/comments/batch-hide', { ids })
}

/**
 * 后台批量逻辑删除评论。
 */
export function batchDeleteAdminComments(ids) {
  return request.post('/admin/comments/batch-delete', { ids })
}

/**
 * 后台删除评论（逻辑删除，保留楼层结构）。
 */
export function deleteAdminComment(id) {
  return request.delete(`/admin/comments/${id}`)
}
