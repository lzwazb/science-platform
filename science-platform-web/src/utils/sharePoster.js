import { themeOf } from '@/constants/dict'

/**
 * 纯前端 Canvas 生成「现代科学期刊 · 暖纸墨韵」科普分享卡片（900×1240 PNG）。
 * 零外部依赖，适合本科毕设科普知识与创意作品的一键分享传播。
 */

function loadImage(src) {
  return new Promise((resolve, reject) => {
    if (!src) {
      reject(new Error('no-src'))
      return
    }
    const img = new Image()
    img.crossOrigin = 'anonymous'
    img.onload = () => resolve(img)
    img.onerror = () => reject(new Error('img-load-error'))
    img.src = src
  })
}

function drawRoundedRect(ctx, x, y, w, h, r) {
  const radius = Math.min(r, w / 2, h / 2)
  ctx.beginPath()
  ctx.moveTo(x + radius, y)
  ctx.arcTo(x + w, y, x + w, y + h, radius)
  ctx.arcTo(x + w, y + h, x, y + h, radius)
  ctx.arcTo(x, y + h, x, y, radius)
  ctx.arcTo(x, y, x + w, y, radius)
  ctx.closePath()
}

function wrapText(ctx, text, maxWidth, maxLines) {
  const clean = (text || '').replace(/\s+/g, ' ').trim()
  if (!clean) return []
  const lines = []
  let current = ''
  for (const ch of clean) {
    const test = current + ch
    if (ctx.measureText(test).width > maxWidth && current) {
      lines.push(current)
      current = ch
      if (lines.length >= maxLines) {
        break
      }
    } else {
      current = test
    }
  }
  if (lines.length < maxLines && current) {
    lines.push(current)
  } else if (lines.length === maxLines && current) {
    let last = lines[maxLines - 1]
    while (last.length > 1 && ctx.measureText(`${last}…`).width > maxWidth) {
      last = last.slice(0, -1)
    }
    lines[maxLines - 1] = `${last}…`
  }
  return lines
}

function drawCoverImage(ctx, img, x, y, w, h, radius) {
  ctx.save()
  drawRoundedRect(ctx, x, y, w, h, radius)
  ctx.clip()

  const imgRatio = img.width / img.height
  const boxRatio = w / h
  let drawW = w
  let drawH = h
  let offsetX = x
  let offsetY = y

  if (imgRatio > boxRatio) {
    drawH = h
    drawW = h * imgRatio
    offsetX = x - (drawW - w) / 2
  } else {
    drawW = w
    drawH = w / imgRatio
    offsetY = y - (drawH - h) / 2
  }

  ctx.drawImage(img, offsetX, offsetY, drawW, drawH)
  ctx.restore()
}

export async function renderSharePoster({
  title = '科普知识分享',
  summary = '',
  coverUrl = '',
  category = '科普',
  author = '',
  badgeText = '科普读卡',
  url = '',
  shareCount = 0,
}) {
  const W = 900
  const H = 1220
  const canvas = document.createElement('canvas')
  canvas.width = W
  canvas.height = H
  const ctx = canvas.getContext('2d')

  const accent = themeOf(category).color || '#14595c'
  const sans = '"PingFang SC", "Microsoft YaHei", "Noto Sans SC", sans-serif'
  const mono = '"JetBrains Mono", Consolas, monospace'

  // 1. 暖纸背景
  ctx.fillStyle = '#f6f3ec'
  ctx.fillRect(0, 0, W, H)

  // 柔和纸纹框线
  ctx.strokeStyle = '#e5ded0'
  ctx.lineWidth = 2
  ctx.strokeRect(24, 24, W - 48, H - 48)

  // 2. 白色期刊主卡片
  const cardX = 52
  const cardY = 52
  const cardW = W - 104
  const cardH = H - 104

  ctx.save()
  ctx.shadowColor = 'rgba(26, 36, 33, 0.08)'
  ctx.shadowBlur = 28
  ctx.shadowOffsetY = 12
  drawRoundedRect(ctx, cardX, cardY, cardW, cardH, 16)
  ctx.fillStyle = '#ffffff'
  ctx.fill()
  ctx.restore()

  drawRoundedRect(ctx, cardX, cardY, cardW, cardH, 16)
  ctx.strokeStyle = '#e6e0d4'
  ctx.lineWidth = 1.5
  ctx.stroke()

  // 顶部学科色条
  ctx.save()
  drawRoundedRect(ctx, cardX, cardY, cardW, cardH, 16)
  ctx.clip()
  ctx.fillStyle = accent
  ctx.fillRect(cardX, cardY, cardW, 10)
  ctx.restore()

  // 3. 报头栏
  const padX = cardX + 48
  const innerW = cardW - 96

  ctx.fillStyle = '#14595c'
  ctx.font = `700 22px ${sans}`
  ctx.fillText('科普知识共创与创意传播平台', padX, cardY + 58)

  ctx.fillStyle = '#8b8375'
  ctx.font = `500 18px ${sans}`
  const rightHead = badgeText || '科普读卡'
  const rightHeadW = ctx.measureText(rightHead).width
  ctx.fillText(rightHead, padX + innerW - rightHeadW, cardY + 58)

  ctx.strokeStyle = '#ece6da'
  ctx.lineWidth = 1
  ctx.beginPath()
  ctx.moveTo(padX, cardY + 78)
  ctx.lineTo(padX + innerW, cardY + 78)
  ctx.stroke()

  // 4. 封面图区（16:9 居中裁切，缺失时回落暖纸渐变插画块）
  const coverY = cardY + 104
  const coverH = 394
  try {
    const img = await loadImage(coverUrl)
    drawCoverImage(ctx, img, padX, coverY, innerW, coverH, 12)
  } catch {
    ctx.save()
    drawRoundedRect(ctx, padX, coverY, innerW, coverH, 12)
    const grad = ctx.createLinearGradient(padX, coverY, padX + innerW, coverY + coverH)
    grad.addColorStop(0, '#14595c')
    grad.addColorStop(1, '#264653')
    ctx.fillStyle = grad
    ctx.fill()
    ctx.fillStyle = 'rgba(255, 255, 255, 0.16)'
    ctx.font = `700 148px ${sans}`
    const ch = (title || '科').charAt(0)
    const chW = ctx.measureText(ch).width
    ctx.fillText(ch, padX + (innerW - chW) / 2, coverY + coverH / 2 + 52)
    ctx.restore()
  }

  // 5. 学科标签与元信息
  let cursorY = coverY + coverH + 46
  const catLabel = category || '科普推荐'
  ctx.font = `600 19px ${sans}`
  const catW = ctx.measureText(catLabel).width + 32
  drawRoundedRect(ctx, padX, cursorY - 24, catW, 34, 17)
  ctx.fillStyle = '#eef5f4'
  ctx.fill()

  ctx.fillStyle = accent
  ctx.beginPath()
  ctx.arc(padX + 14, cursorY - 7, 4, 0, Math.PI * 2)
  ctx.fill()
  ctx.fillText(catLabel, padX + 26, cursorY)

  if (author) {
    ctx.fillStyle = '#6f6a60'
    ctx.font = `500 19px ${sans}`
    ctx.fillText(`作者：${author}`, padX + catW + 18, cursorY)
  }

  // 6. 标题（最多 3 行）
  cursorY += 58
  ctx.fillStyle = '#1b2220'
  ctx.font = `700 38px ${sans}`
  const titleLines = wrapText(ctx, title, innerW, 3)
  for (const line of titleLines) {
    ctx.fillText(line, padX, cursorY)
    cursorY += 54
  }

  // 7. 导语摘要框（暖纸浅底 + 琥珀色左竖条）
  if (summary) {
    cursorY += 10
    ctx.font = `400 23px ${sans}`
    const summaryLines = wrapText(ctx, summary, innerW - 44, 4)
    const boxH = Math.max(88, summaryLines.length * 36 + 34)

    drawRoundedRect(ctx, padX, cursorY, innerW, boxH, 10)
    ctx.fillStyle = '#faf8f3'
    ctx.fill()

    ctx.fillStyle = '#b56527'
    ctx.fillRect(padX, cursorY, 5, boxH)

    ctx.fillStyle = '#48453e'
    let sy = cursorY + 40
    for (const line of summaryLines) {
      ctx.fillText(line, padX + 24, sy)
      sy += 36
    }
    cursorY += boxH + 24
  }

  // 8. 底部传播落款栏
  const footY = cardY + cardH - 118
  ctx.strokeStyle = '#ece6da'
  ctx.lineWidth = 1
  ctx.beginPath()
  ctx.moveTo(padX, footY)
  ctx.lineTo(padX + innerW, footY)
  ctx.stroke()

  ctx.fillStyle = '#14595c'
  ctx.font = `600 20px ${sans}`
  ctx.fillText('低门槛全民共创 · 严审核把关 · 让科学更好懂', padX, footY + 42)

  ctx.fillStyle = '#8b8375'
  ctx.font = `400 17px ${mono}`
  const displayUrl = (url || '').replace(/^https?:\/\//, '')
  const trimmedUrl = displayUrl.length > 52 ? `${displayUrl.slice(0, 52)}…` : displayUrl
  ctx.fillText(trimmedUrl || 'science-platform', padX, footY + 76)

  const countText = `已累计传播 ${Math.max(1, Number(shareCount) || 0)} 次`
  ctx.fillStyle = '#b56527'
  ctx.font = `600 19px ${sans}`
  const countW = ctx.measureText(countText).width
  drawRoundedRect(ctx, padX + innerW - countW - 28, footY + 22, countW + 28, 38, 19)
  ctx.fillStyle = '#fbf1e7'
  ctx.fill()
  ctx.fillStyle = '#99511b'
  ctx.fillText(countText, padX + innerW - countW - 14, footY + 47)

  return canvas.toDataURL('image/png')
}
