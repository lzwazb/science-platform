/**
 * 全站状态字典
 * --------------------------------------------------------------------------
 * 同一个状态在不同页面必须显示同样的文字和同样的颜色。
 * 之前每个页面各写一份 statusMeta，已经出现了分歧
 * （「已下架」在文章页是 warning、在作品页是 info），
 * 所以统一收到这里，页面只引用、不再自己定义。
 *
 * 颜色语义约定：
 *   success  —— 正常、通过、公开
 *   warning  —— 需要关注（待审核、待处理、已下架）
 *   danger   —— 失败、被拒、异常（已驳回、已禁用）
 *   primary  —— 进行中（处理中、已评审）
 *   info     —— 中性、归档（草稿、撤回、已取消）
 */

/** 内容类状态（文章 / 作品 / 贡献 / 活动 / 课题等） */
export const CONTENT_STATUS = {
  DRAFT: { text: '草稿', type: 'info' },
  PENDING: { text: '待审核', type: 'warning' },
  PUBLISHED: { text: '已发布', type: 'success' },
  APPROVED: { text: '已通过', type: 'success' },
  REJECTED: { text: '已驳回', type: 'danger' },
  WITHDRAWN: { text: '已撤回', type: 'info' },
  OFFLINE: { text: '已下架', type: 'warning' },
  CLOSED: { text: '已结束', type: 'warning' },
  CANCELLED: { text: '已取消', type: 'info' },
  VISIBLE: { text: '可见', type: 'success' },
  HIDDEN: { text: '已隐藏', type: 'warning' },
  DELETED: { text: '已删除', type: 'info' },
}

/** 活动投稿状态 */
export const SUBMISSION_STATUS = {
  SUBMITTED: { text: '待评审', type: 'info' },
  UNDER_REVIEW: { text: '评审中', type: 'primary' },
  REVIEWED: { text: '已评审', type: 'primary' },
  SELECTED: { text: '已获奖', type: 'danger' },
  NOT_SELECTED: { text: '未获奖', type: 'info' },
  WITHDRAWN: { text: '已撤回', type: 'info' },
}

/** 内容反馈状态（与内容审核区分：PENDING 在这里叫「待处理」） */
export const FEEDBACK_STATUS = {
  PENDING: { text: '待处理', type: 'warning' },
  PROCESSING: { text: '处理中', type: 'primary' },
  RESOLVED: { text: '已处理', type: 'success' },
  REJECTED: { text: '已驳回', type: 'info' },
}

/** 账号状态 */
export const ACCOUNT_STATUS = {
  ACTIVE: { text: '正常', type: 'success' },
  DISABLED: { text: '已禁用', type: 'danger' },
}

/** 活动时间状态（按当前时间实时计算，不落库） */
export const TIME_STATUS = {
  ONGOING: { text: '进行中', type: 'success' },
  NOT_STARTED: { text: '未开始', type: 'info' },
  ENDED: { text: '已结束', type: 'warning' },
  UNPUBLISHED: { text: '未发布', type: 'info' },
}

/**
 * 合并后的内容状态字典。
 * 页面直接用它即可——查不到的 key 传进来会走 {@link statusOf} 的兜底。
 */
export const STATUS_META = {
  ...CONTENT_STATUS,
  ...SUBMISSION_STATUS,
  ...ACCOUNT_STATUS,
}

/** 知识贡献类型 */
export const CONTRIBUTION_TYPE_LABELS = {
  SUPPLEMENT: '补充内容',
  CORRECTION: '纠正错误',
  MODIFICATION: '修改建议',
  REWRITE: '重写段落',
}

/** 内容反馈类型（文章正文纠错归属「提交纠错/补充」流程） */
export const FEEDBACK_TYPE_LABELS = {
  COPYRIGHT: '版权问题',
  SPAM: '垃圾信息',
  SUGGESTION: '改进建议',
  OTHER: '其他',
}

/** 活动获奖等级 */
export const AWARD_LEVELS = {
  FIRST: { text: '一等奖', type: 'danger' },
  SECOND: { text: '二等奖', type: 'warning' },
  THIRD: { text: '三等奖', type: 'primary' },
  EXCELLENT: { text: '优秀奖', type: 'success' },
}

/** 内容目标类型 */
export const TARGET_TYPE_LABELS = {
  ARTICLE: '文章',
  WORK: '作品',
}

/**
 * 安全取状态元信息：未知状态原样显示，不会渲染成空白。
 *
 * @param {string} status 状态编码
 * @param {Record<string, {text: string, type: string}>} [dict] 字典，默认内容状态
 * @returns {{text: string, type: string}}
 */
export function statusOf(status, dict = STATUS_META) {
  return dict[status] || { text: status || '—', type: 'info' }
}

/**
 * 学科主题色
 * --------------------------------------------------------------------------
 * 全站只有一种品牌蓝时，天文、生物、医学、物理的内容看起来一模一样，
 * 用户扫不出差别。给每个学科一个色相，用在：
 *   - 列表卡片的分类标签
 *   - 封面上的一层极淡叠色（让同类内容的卡片成组）
 *   - 详情页的分类指示线
 *
 * 色相取自各学科最常见的视觉联想，饱和度统一压到中等，
 * 保证六色并排时不打架、也能和品牌蓝共处。
 */
export const CATEGORY_THEME = {
  天文学: { key: 'astronomy', color: '#3b4d9b', soft: 'rgba(59, 77, 155, 0.10)' },
  天文宇宙: { key: 'astronomy', color: '#3b4d9b', soft: 'rgba(59, 77, 155, 0.10)' },
  生命科学: { key: 'life', color: '#1b7a64', soft: 'rgba(27, 122, 100, 0.10)' },
  健康医学: { key: 'medical', color: '#b44842', soft: 'rgba(180, 72, 66, 0.10)' },
  地球与环境: { key: 'earth', color: '#3e7744', soft: 'rgba(62, 119, 68, 0.10)' },
  信息技术: { key: 'tech', color: '#5f499c', soft: 'rgba(95, 73, 156, 0.10)' },
  物理化学: { key: 'physics', color: '#b0711c', soft: 'rgba(176, 113, 28, 0.10)' },
}

/** 兜底：未匹配到学科时用品牌松石深青 */
const FALLBACK_THEME = { key: 'default', color: '#14595c', soft: 'rgba(20, 89, 92, 0.10)' }

/**
 * 按分类名取主题色。
 * 后端只给分类名，没有稳定的 code，所以按名称匹配；
 * 匹配不到时回落到品牌色，不会出现空白。
 */
export function themeOf(categoryName) {
  if (!categoryName) return FALLBACK_THEME
  return CATEGORY_THEME[categoryName] || FALLBACK_THEME
}