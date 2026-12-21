/**
 * 轻量级纯 JS 按行差异对比（基于 LCS），用于文章历史版本与当前正式版的对比展示。
 * 输出结构化行数组，交由 Vue 模板安全渲染（不使用 v-html）。
 */

function toLines(text) {
  if (!text) return []
  return String(text).replace(/\r\n/g, '\n').split('\n')
}

/**
 * 计算 oldText 到 newText 的行级 Diff。
 *
 * @param {string} oldText 历史版本正文
 * @param {string} newText 当前版本正文
 * @returns {Array<{type: 'same'|'add'|'remove', text: string, oldLine: number|null, newLine: number|null}>}
 */
export function diffLines(oldText, newText) {
  const a = toLines(oldText)
  const b = toLines(newText)
  const m = a.length
  const n = b.length

  if (m === 0 && n === 0) return []

  // 先剥离公共前后缀，大幅缩小 DP 规模
  let start = 0
  while (start < m && start < n && a[start] === b[start]) {
    start++
  }

  let endA = m - 1
  let endB = n - 1
  while (endA >= start && endB >= start && a[endA] === b[endB]) {
    endA--
    endB--
  }

  const rows = []
  for (let i = 0; i < start; i++) {
    rows.push({ type: 'same', text: a[i], oldLine: i + 1, newLine: i + 1 })
  }

  const midA = a.slice(start, endA + 1)
  const midB = b.slice(start, endB + 1)
  const lenA = midA.length
  const lenB = midB.length

  if (lenA === 0) {
    for (let j = 0; j < lenB; j++) {
      rows.push({ type: 'add', text: midB[j], oldLine: null, newLine: start + j + 1 })
    }
  } else if (lenB === 0) {
    for (let i = 0; i < lenA; i++) {
      rows.push({ type: 'remove', text: midA[i], oldLine: start + i + 1, newLine: null })
    }
  } else if (lenA * lenB > 250000) {
    // 极端超长文本兜底：避免 O(mn) 内存过大，退化为块级删除+新增
    for (let i = 0; i < lenA; i++) {
      rows.push({ type: 'remove', text: midA[i], oldLine: start + i + 1, newLine: null })
    }
    for (let j = 0; j < lenB; j++) {
      rows.push({ type: 'add', text: midB[j], oldLine: null, newLine: start + j + 1 })
    }
  } else {
    // 标准 LCS 动态规划
    const dp = Array.from({ length: lenA + 1 }, () => new Uint32Array(lenB + 1))
    for (let i = lenA - 1; i >= 0; i--) {
      for (let j = lenB - 1; j >= 0; j--) {
        if (midA[i] === midB[j]) {
          dp[i][j] = dp[i + 1][j + 1] + 1
        } else {
          dp[i][j] = dp[i + 1][j] >= dp[i][j + 1] ? dp[i + 1][j] : dp[i][j + 1]
        }
      }
    }

    let i = 0
    let j = 0
    while (i < lenA && j < lenB) {
      if (midA[i] === midB[j]) {
        rows.push({
          type: 'same',
          text: midA[i],
          oldLine: start + i + 1,
          newLine: start + j + 1,
        })
        i++
        j++
      } else if (dp[i + 1][j] >= dp[i][j + 1]) {
        rows.push({ type: 'remove', text: midA[i], oldLine: start + i + 1, newLine: null })
        i++
      } else {
        rows.push({ type: 'add', text: midB[j], oldLine: null, newLine: start + j + 1 })
        j++
      }
    }
    while (i < lenA) {
      rows.push({ type: 'remove', text: midA[i], oldLine: start + i + 1, newLine: null })
      i++
    }
    while (j < lenB) {
      rows.push({ type: 'add', text: midB[j], oldLine: null, newLine: start + j + 1 })
      j++
    }
  }

  for (let offset = 0; endA + 1 + offset < m; offset++) {
    const idxA = endA + 1 + offset
    const idxB = endB + 1 + offset
    rows.push({ type: 'same', text: a[idxA], oldLine: idxA + 1, newLine: idxB + 1 })
  }

  return rows
}

/**
 * 统计差异行数。
 */
export function summarizeDiff(rows) {
  let added = 0
  let removed = 0
  let unchanged = 0
  for (const row of rows) {
    if (row.type === 'add') added++
    else if (row.type === 'remove') removed++
    else unchanged++
  }
  return { added, removed, unchanged }
}
