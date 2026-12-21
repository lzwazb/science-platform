/**
 * 纯 JS 安全 Markdown 解析器：将文本解析为结构化块/行内 Token，
 * 交由 Vue 模板 v-for 文本插值渲染，全程不使用 v-html（防 XSS）。
 *
 * 100% 向下兼容现有纯文本文章与作品（自然分段保留）。
 */

/**
 * 图片地址白名单校验：仅放行 /uploads/、/images/、https://、http://，
 * 阻断 javascript:、data:、vbscript:、协议相对 // 及路径穿越 ..。
 */
export function isSafeImageUrl(rawUrl) {
  if (!rawUrl || typeof rawUrl !== 'string') return false
  const url = rawUrl.trim()
  if (!url || /[\s<>"'`]/.test(url)) return false
  if (url.startsWith('/uploads/') || url.startsWith('/images/')) {
    return !url.includes('..')
  }
  return /^https?:\/\/[^\s]+$/i.test(url)
}

/**
 * 链接地址白名单校验：仅放行 https://、http:// 与站内根路径 /（排除 //）。
 */
export function isSafeLinkUrl(rawUrl) {
  if (!rawUrl || typeof rawUrl !== 'string') return false
  const url = rawUrl.trim()
  if (!url || /[\s<>"'`]/.test(url)) return false
  if (url.startsWith('/') && !url.startsWith('//')) {
    return !url.includes('..')
  }
  return /^https?:\/\/[^\s]+$/i.test(url)
}

/**
 * 解析行内 Markdown：行内代码、图片、链接、粗体、斜体。
 *
 * @param {string} text
 * @returns {Array<{type: string, text?: string, alt?: string, url?: string}>}
 */
export function parseInline(text) {
  if (!text) return []
  const tokens = []
  const pattern =
    /(`[^`\n]+`)|(!\[([^\]]*)\]\(([^)\s]+)\))|(\[([^\]]+)\]\(([^)\s]+)\))|(\*\*([^*\n]+)\*\*)|(\*([^*\n]+)\*)/g

  let lastIndex = 0
  let match

  while ((match = pattern.exec(text)) !== null) {
    if (match.index > lastIndex) {
      tokens.push({ type: 'text', text: text.slice(lastIndex, match.index) })
    }

    if (match[1]) {
      tokens.push({ type: 'code', text: match[1].slice(1, -1) })
    } else if (match[2]) {
      const alt = match[3] || ''
      const url = match[4] || ''
      if (isSafeImageUrl(url)) {
        tokens.push({ type: 'image', alt, url: url.trim() })
      } else {
        tokens.push({ type: 'text', text: alt || match[2] })
      }
    } else if (match[5]) {
      const label = match[6]
      const url = match[7] || ''
      if (isSafeLinkUrl(url)) {
        tokens.push({ type: 'link', text: label, url: url.trim() })
      } else {
        tokens.push({ type: 'text', text: label })
      }
    } else if (match[8]) {
      tokens.push({ type: 'strong', text: match[9] })
    } else if (match[10]) {
      tokens.push({ type: 'em', text: match[11] })
    }

    lastIndex = pattern.lastIndex
  }

  if (lastIndex < text.length) {
    tokens.push({ type: 'text', text: text.slice(lastIndex) })
  }

  return tokens
}

/**
 * 解析块级 Markdown。
 *
 * @param {string} source
 * @returns {Array<object>}
 */
export function parseMarkdown(source) {
  if (!source) return []
  const lines = String(source).replace(/\r\n/g, '\n').split('\n')
  const blocks = []
  let i = 0

  while (i < lines.length) {
    const raw = lines[i]
    const trimmed = raw.trim()

    if (!trimmed) {
      i++
      continue
    }

    // 1. 围栏代码块 ```lang
    const fenceMatch = trimmed.match(/^```([\w-]*)\s*$/)
    if (fenceMatch) {
      const lang = fenceMatch[1] || ''
      const codeLines = []
      i++
      while (i < lines.length && !lines[i].trim().startsWith('```')) {
        codeLines.push(lines[i])
        i++
      }
      if (i < lines.length) i++ // 跳过闭合 ```
      blocks.push({ type: 'code', lang, content: codeLines.join('\n') })
      continue
    }

    // 2. 分割线 --- / *** / ___
    if (/^(-{3,}|\*{3,}|_{3,})$/.test(trimmed)) {
      blocks.push({ type: 'hr' })
      i++
      continue
    }

    // 3. 标题 # / ## / ###
    const headingMatch = trimmed.match(/^(#{1,3})\s+(.+)$/)
    if (headingMatch) {
      blocks.push({
        type: 'heading',
        level: headingMatch[1].length,
        inlines: parseInline(headingMatch[2].trim()),
      })
      i++
      continue
    }

    // 4. 独立图片块 ![alt](url)
    const imgMatch = trimmed.match(/^!\[([^\]]*)\]\(([^)\s]+)\)$/)
    if (imgMatch) {
      const alt = imgMatch[1] || ''
      const url = imgMatch[2] || ''
      if (isSafeImageUrl(url)) {
        blocks.push({ type: 'image', alt, url: url.trim() })
      } else {
        blocks.push({ type: 'paragraph', inlines: [{ type: 'text', text: alt || trimmed }] })
      }
      i++
      continue
    }

    // 5. 引用块 > ...
    if (/^>\s?/.test(trimmed)) {
      const quoteLines = []
      while (i < lines.length && /^>\s?/.test(lines[i].trim())) {
        quoteLines.push(parseInline(lines[i].trim().replace(/^>\s?/, '')))
        i++
      }
      blocks.push({ type: 'blockquote', lines: quoteLines })
      continue
    }

    // 6. 无序列表 - / *
    if (/^[-*]\s+/.test(trimmed)) {
      const items = []
      while (i < lines.length && /^[-*]\s+/.test(lines[i].trim())) {
        items.push(parseInline(lines[i].trim().replace(/^[-*]\s+/, '')))
        i++
      }
      blocks.push({ type: 'ul', items })
      continue
    }

    // 7. 有序列表 1.
    if (/^\d+\.\s+/.test(trimmed)) {
      const items = []
      while (i < lines.length && /^\d+\.\s+/.test(lines[i].trim())) {
        items.push(parseInline(lines[i].trim().replace(/^\d+\.\s+/, '')))
        i++
      }
      blocks.push({ type: 'ol', items })
      continue
    }

    // 8. 普通段落：每行独立成段，100% 兼容原有按单换行分段的纯文本文章与作品
    blocks.push({
      type: 'paragraph',
      inlines: parseInline(raw),
    })
    i++
  }

  return blocks
}
