import request from './request'

/**
 * 上传本地图片。
 * 对应接口：POST /api/v1/files/upload
 *
 * @param {File} file 图片文件（jpg/png/webp/gif，≤ 5MB）
 * @param {'avatar'|'cover'|'content'|'general'} [scene='general'] 业务场景
 * @returns {Promise<{url: string, filename?: string, size?: number, contentType?: string}>}
 */
export function uploadImage(file, scene = 'general') {
  const formData = new FormData()
  formData.append('file', file)
  formData.append('scene', scene)
  return request.post('/files/upload', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 30000,
  })
}
