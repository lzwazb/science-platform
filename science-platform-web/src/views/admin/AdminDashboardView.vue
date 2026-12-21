<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { listAdminArticles } from '@/api/article'
import { listReviewContributions } from '@/api/contribution'
import { listEvents } from '@/api/event'
import { listAdminFeedback } from '@/api/interaction'
import { listReviewWorks } from '@/api/work'
import { getAdminDashboardCharts } from '@/api/admin'

const loading = ref(false)
const chartsLoading = ref(false)

const stats = reactive({
  contributions: 0,
  works: 0,
  feedback: 0,
  articles: 0,
  ongoingEvents: 0,
})

const charts = reactive({
  categoryDistribution: [],
  reviewStatusBreakdown: {
    contributions: { pending: 0, approved: 0, rejected: 0, withdrawn: 0 },
    works: { draft: 0, pending: 0, approved: 0, rejected: 0, offline: 0 },
  },
  recentTrends: [],
})

/** 卡片：数字 + 说明 + 去处理；整张卡可点，点击直达对应页面 */
const cards = [
  {
    key: 'contributions',
    label: '待审知识贡献',
    hint: '通过后会更新文章并生成历史版本',
    path: '/admin/reviews/contributions',
    tone: 'primary',
  },
  {
    key: 'works',
    label: '待审作品',
    hint: '通过后才会出现在作品广场',
    path: '/admin/reviews/works',
    tone: 'warning',
  },
  {
    key: 'feedback',
    label: '待处理反馈',
    hint: '用户对文章、作品或评论的举报与建议',
    path: '/admin/feedback',
    tone: 'danger',
  },
  {
    key: 'articles',
    label: '已发布文章',
    hint: '知识库当前对外可见的文章数',
    path: '/admin/articles',
    tone: 'success',
  },
  {
    key: 'ongoingEvents',
    label: '进行中的活动',
    hint: '按起止时间判断，草稿不计入',
    path: '/admin/events',
    tone: 'info',
  },
]

// ---------------- 图表 1：学科分布对比（分组柱状 SVG）----------------

const BAR_SVG_W = 560
const BAR_SVG_H = 230
const BAR_PAD = { top: 22, right: 16, bottom: 42, left: 36 }
const BAR_PLOT_W = BAR_SVG_W - BAR_PAD.left - BAR_PAD.right
const BAR_PLOT_H = BAR_SVG_H - BAR_PAD.top - BAR_PAD.bottom

const categoryMax = computed(() => {
  const vals = charts.categoryDistribution.flatMap((c) => [
    Number(c.articleCount) || 0,
    Number(c.workCount) || 0,
  ])
  return Math.max(4, ...vals)
})

const categoryBars = computed(() => {
  const list = charts.categoryDistribution || []
  const count = list.length
  if (!count) return []
  const slotW = BAR_PLOT_W / count
  const barW = Math.min(20, Math.max(8, slotW * 0.28))
  const maxV = categoryMax.value

  return list.map((item, idx) => {
    const cx = BAR_PAD.left + slotW * (idx + 0.5)
    const aVal = Number(item.articleCount) || 0
    const wVal = Number(item.workCount) || 0
    const aH = (aVal / maxV) * BAR_PLOT_H
    const wH = (wVal / maxV) * BAR_PLOT_H
    return {
      key: item.categoryId ?? idx,
      name: item.categoryName || '未命名',
      articleCount: aVal,
      workCount: wVal,
      cx,
      barW,
      aX: cx - barW - 2,
      aY: BAR_PAD.top + BAR_PLOT_H - aH,
      aH,
      wX: cx + 2,
      wY: BAR_PAD.top + BAR_PLOT_H - wH,
      wH,
    }
  })
})

const barYTicks = computed(() => {
  const maxV = categoryMax.value
  return [0, 0.25, 0.5, 0.75, 1].map((ratio) => ({
    value: Math.round(maxV * ratio),
    y: BAR_PAD.top + BAR_PLOT_H * (1 - ratio),
  }))
})

// ---------------- 图表 2：近 14 天平台活跃趋势（多折线 SVG + Tooltip）----------------

const LINE_SVG_W = 840
const LINE_SVG_H = 240
const LINE_PAD = { top: 20, right: 24, bottom: 36, left: 38 }
const LINE_PLOT_W = LINE_SVG_W - LINE_PAD.left - LINE_PAD.right
const LINE_PLOT_H = LINE_SVG_H - LINE_PAD.top - LINE_PAD.bottom

const hoveredTrendIdx = ref(-1)

const trendMax = computed(() => {
  const vals = (charts.recentTrends || []).flatMap((d) => [
    Number(d.contributions) || 0,
    Number(d.works) || 0,
    Number(d.comments) || 0,
  ])
  return Math.max(4, ...vals)
})

const trendPoints = computed(() => {
  const list = charts.recentTrends || []
  const n = list.length
  if (!n) return []
  const maxV = trendMax.value
  return list.map((item, idx) => {
    const x = n > 1 ? LINE_PAD.left + (LINE_PLOT_W * idx) / (n - 1) : LINE_PAD.left + LINE_PLOT_W / 2
    const cVal = Number(item.contributions) || 0
    const wVal = Number(item.works) || 0
    const mVal = Number(item.comments) || 0
    return {
      idx,
      date: item.date || '',
      contributions: cVal,
      works: wVal,
      comments: mVal,
      x,
      yContributions: LINE_PAD.top + LINE_PLOT_H - (cVal / maxV) * LINE_PLOT_H,
      yWorks: LINE_PAD.top + LINE_PLOT_H - (wVal / maxV) * LINE_PLOT_H,
      yComments: LINE_PAD.top + LINE_PLOT_H - (mVal / maxV) * LINE_PLOT_H,
    }
  })
})

const trendLines = computed(() => {
  const pts = trendPoints.value
  return {
    contributions: pts.map((p) => `${p.x.toFixed(1)},${p.yContributions.toFixed(1)}`).join(' '),
    works: pts.map((p) => `${p.x.toFixed(1)},${p.yWorks.toFixed(1)}`).join(' '),
    comments: pts.map((p) => `${p.x.toFixed(1)},${p.yComments.toFixed(1)}`).join(' '),
  }
})

const trendYTicks = computed(() => {
  const maxV = trendMax.value
  return [0, 0.25, 0.5, 0.75, 1].map((ratio) => ({
    value: Math.round(maxV * ratio),
    y: LINE_PAD.top + LINE_PLOT_H * (1 - ratio),
  }))
})

const hoveredTrend = computed(() => {
  if (hoveredTrendIdx.value < 0 || hoveredTrendIdx.value >= trendPoints.value.length) return null
  return trendPoints.value[hoveredTrendIdx.value]
})

// ---------------- 图表 3：审核状态占比（双环形 SVG Donut）----------------

const DONUT_R = 46
const DONUT_C = 2 * Math.PI * DONUT_R

function buildDonut(entries) {
  const total = entries.reduce((sum, item) => sum + (Number(item.value) || 0), 0)
  let offset = 0
  const segments = entries.map((item) => {
    const val = Number(item.value) || 0
    const ratio = total > 0 ? val / total : 0
    const dash = ratio * DONUT_C
    const seg = {
      ...item,
      value: val,
      percent: total > 0 ? Math.round(ratio * 100) : 0,
      dasharray: `${dash.toFixed(2)} ${(DONUT_C - dash).toFixed(2)}`,
      dashoffset: (-offset).toFixed(2),
    }
    offset += dash
    return seg
  })
  return { total, segments }
}

const contributionDonut = computed(() => {
  const c = charts.reviewStatusBreakdown?.contributions || {}
  return buildDonut([
    { key: 'pending', label: '待审核', value: c.pending || 0, color: '#b56527' },
    { key: 'approved', label: '已采纳', value: c.approved || 0, color: '#14595c' },
    { key: 'rejected', label: '已驳回', value: c.rejected || 0, color: '#b44842' },
    { key: 'withdrawn', label: '已撤回', value: c.withdrawn || 0, color: '#a8a296' },
  ])
})

const workDonut = computed(() => {
  const w = charts.reviewStatusBreakdown?.works || {}
  return buildDonut([
    { key: 'draft', label: '草稿', value: w.draft || 0, color: '#a8a296' },
    { key: 'pending', label: '待审核', value: w.pending || 0, color: '#b56527' },
    { key: 'approved', label: '已发布', value: w.approved || 0, color: '#14595c' },
    { key: 'rejected', label: '已驳回', value: w.rejected || 0, color: '#b44842' },
    { key: 'offline', label: '已下架', value: w.offline || 0, color: '#5f499c' },
  ])
})

// ---------------- 数据加载 ----------------

async function loadCounts() {
  loading.value = true
  try {
    const [contributionPage, workPage, feedbackPage, articlePage, events] = await Promise.all([
      listReviewContributions({ page: 1, size: 1, status: 'PENDING' }),
      listReviewWorks({ page: 1, size: 1, status: 'PENDING' }),
      listAdminFeedback({ page: 1, size: 1, status: 'PENDING' }),
      listAdminArticles({ page: 1, size: 1, status: 'PUBLISHED' }),
      listEvents(),
    ])
    stats.contributions = contributionPage.total || 0
    stats.works = workPage.total || 0
    stats.feedback = feedbackPage.total || 0
    stats.articles = articlePage.total || 0
    stats.ongoingEvents = (events || []).filter((event) => event.timeStatus === 'ONGOING').length
  } catch {
    // 错误已由请求层提示
  } finally {
    loading.value = false
  }
}

async function loadCharts() {
  chartsLoading.value = true
  try {
    const data = await getAdminDashboardCharts()
    charts.categoryDistribution = Array.isArray(data?.categoryDistribution)
      ? data.categoryDistribution
      : []
    charts.reviewStatusBreakdown = {
      contributions: {
        pending: data?.reviewStatusBreakdown?.contributions?.pending || 0,
        approved: data?.reviewStatusBreakdown?.contributions?.approved || 0,
        rejected: data?.reviewStatusBreakdown?.contributions?.rejected || 0,
        withdrawn: data?.reviewStatusBreakdown?.contributions?.withdrawn || 0,
      },
      works: {
        draft: data?.reviewStatusBreakdown?.works?.draft || 0,
        pending: data?.reviewStatusBreakdown?.works?.pending || 0,
        approved: data?.reviewStatusBreakdown?.works?.approved || 0,
        rejected: data?.reviewStatusBreakdown?.works?.rejected || 0,
        offline: data?.reviewStatusBreakdown?.works?.offline || 0,
      },
    }
    charts.recentTrends = Array.isArray(data?.recentTrends) ? data.recentTrends : []
  } catch {
    charts.categoryDistribution = []
    charts.recentTrends = []
  } finally {
    chartsLoading.value = false
  }
}

function refreshAll() {
  loadCounts()
  loadCharts()
}

onMounted(refreshAll)
</script>

<template>
  <div class="admin-page">
    <header class="sp-page-head">
      <div class="sp-page-head__text">
        <h1>概览</h1>
        <p>待处理事项、学科内容分布与近 14 天平台活跃度汇总。数据均实时聚合自数据库。</p>
      </div>
      <el-button size="small" :loading="loading || chartsLoading" @click="refreshAll">刷新</el-button>
    </header>

    <div class="dash-grid" v-loading="loading">
      <RouterLink
        v-for="card in cards"
        :key="card.key"
        :to="card.path"
        class="dash-card"
        :class="`dash-card--${card.tone}`"
      >
        <span class="dash-card__label">{{ card.label }}</span>
        <strong class="dash-card__value">{{ stats[card.key] }}</strong>
        <span class="dash-card__hint">{{ card.hint }}</span>
        <span class="dash-card__go">去处理 →</span>
      </RouterLink>
    </div>

    <!-- 数据可视化图表区 -->
    <section class="dash-charts" v-loading="chartsLoading">
      <!-- ① 近 14 天活跃趋势（通栏） -->
      <article class="chart-card chart-card--wide">
        <div class="chart-card__head">
          <div>
            <h2>近 14 天平台活跃趋势</h2>
            <p>每日新增知识贡献、创意作品与社区评论数（悬停查看明细）</p>
          </div>
          <div class="chart-legend">
            <span class="chart-legend__item"><i style="background: #14595c" />知识贡献</span>
            <span class="chart-legend__item"><i style="background: #3e7744" />创意作品</span>
            <span class="chart-legend__item"><i style="background: #b56527" />社区评论</span>
          </div>
        </div>

        <el-empty v-if="!chartsLoading && trendPoints.length === 0" description="暂无趋势数据" :image-size="64" />

        <div v-else class="chart-wrap">
          <div v-if="hoveredTrend" class="chart-tooltip">
            <strong>{{ hoveredTrend.date }}</strong>
            <span>知识贡献：{{ hoveredTrend.contributions }}</span>
            <span>创意作品：{{ hoveredTrend.works }}</span>
            <span>社区评论：{{ hoveredTrend.comments }}</span>
          </div>

          <svg
            :viewBox="`0 0 ${LINE_SVG_W} ${LINE_SVG_H}`"
            class="chart-svg"
            role="img"
            aria-label="近 14 天平台活跃趋势折线图"
            @mouseleave="hoveredTrendIdx = -1"
          >
            <!-- Y 轴网格线 -->
            <g v-for="tick in trendYTicks" :key="tick.y">
              <line
                :x1="LINE_PAD.left"
                :x2="LINE_SVG_W - LINE_PAD.right"
                :y1="tick.y"
                :y2="tick.y"
                stroke="#ebe6dc"
                stroke-dasharray="3 3"
              />
              <text
                :x="LINE_PAD.left - 8"
                :y="tick.y + 4"
                text-anchor="end"
                font-size="11"
                fill="#969085"
              >
                {{ tick.value }}
              </text>
            </g>

            <!-- 悬停竖线 -->
            <line
              v-if="hoveredTrend"
              :x1="hoveredTrend.x"
              :x2="hoveredTrend.x"
              :y1="LINE_PAD.top"
              :y2="LINE_PAD.top + LINE_PLOT_H"
              stroke="#cfc6b6"
              stroke-width="1.5"
              stroke-dasharray="4 3"
            />

            <!-- 三条折线 -->
            <polyline
              v-if="trendPoints.length > 1"
              :points="trendLines.contributions"
              fill="none"
              stroke="#14595c"
              stroke-width="2.2"
              stroke-linejoin="round"
              stroke-linecap="round"
            />
            <polyline
              v-if="trendPoints.length > 1"
              :points="trendLines.works"
              fill="none"
              stroke="#3e7744"
              stroke-width="2.2"
              stroke-linejoin="round"
              stroke-linecap="round"
            />
            <polyline
              v-if="trendPoints.length > 1"
              :points="trendLines.comments"
              fill="none"
              stroke="#b56527"
              stroke-width="2.2"
              stroke-linejoin="round"
              stroke-linecap="round"
            />

            <!-- 数据点与 X 轴标签 -->
            <g v-for="pt in trendPoints" :key="pt.idx">
              <circle
                :cx="pt.x"
                :cy="pt.yContributions"
                :r="hoveredTrendIdx === pt.idx ? 5 : 3"
                fill="#14595c"
                stroke="#fff"
                stroke-width="1.5"
              />
              <circle
                :cx="pt.x"
                :cy="pt.yWorks"
                :r="hoveredTrendIdx === pt.idx ? 5 : 3"
                fill="#3e7744"
                stroke="#fff"
                stroke-width="1.5"
              />
              <circle
                :cx="pt.x"
                :cy="pt.yComments"
                :r="hoveredTrendIdx === pt.idx ? 5 : 3"
                fill="#b56527"
                stroke="#fff"
                stroke-width="1.5"
              />

              <text
                v-if="pt.idx % 2 === 0 || pt.idx === trendPoints.length - 1"
                :x="pt.x"
                :y="LINE_SVG_H - 10"
                text-anchor="middle"
                font-size="11"
                fill="#69655c"
              >
                {{ pt.date }}
              </text>

              <!-- 透明交互热区（桌面悬停 + 触屏点击切换） -->
              <rect
                :x="pt.x - 24"
                :y="LINE_PAD.top"
                width="48"
                :height="LINE_PLOT_H"
                fill="transparent"
                style="cursor: pointer"
                @mouseenter="hoveredTrendIdx = pt.idx"
                @click="hoveredTrendIdx = hoveredTrendIdx === pt.idx ? -1 : pt.idx"
              />
            </g>
          </svg>
        </div>
      </article>

      <!-- ② 各学科文章与作品对比分布 -->
      <article class="chart-card">
        <div class="chart-card__head">
          <div>
            <h2>各学科科普内容分布</h2>
            <p>已发布科普文章与创意作品数量对比</p>
          </div>
          <div class="chart-legend">
            <span class="chart-legend__item"><i style="background: #14595c" />科普文章</span>
            <span class="chart-legend__item"><i style="background: #b56527" />创意作品</span>
          </div>
        </div>

        <el-empty v-if="!chartsLoading && categoryBars.length === 0" description="暂无分类统计数据" :image-size="64" />

        <svg
          v-else
          :viewBox="`0 0 ${BAR_SVG_W} ${BAR_SVG_H}`"
          class="chart-svg"
          role="img"
          aria-label="各学科科普文章与创意作品对比分布图"
        >
          <g v-for="tick in barYTicks" :key="tick.y">
            <line
              :x1="BAR_PAD.left"
              :x2="BAR_SVG_W - BAR_PAD.right"
              :y1="tick.y"
              :y2="tick.y"
              stroke="#ebe6dc"
              stroke-dasharray="3 3"
            />
            <text
              :x="BAR_PAD.left - 8"
              :y="tick.y + 4"
              text-anchor="end"
              font-size="11"
              fill="#969085"
            >
              {{ tick.value }}
            </text>
          </g>

          <g v-for="bar in categoryBars" :key="bar.key">
            <rect
              :x="bar.aX"
              :y="bar.aY"
              :width="bar.barW"
              :height="Math.max(0, bar.aH)"
              rx="3"
              fill="#14595c"
            >
              <title>{{ bar.name }} · 科普文章 {{ bar.articleCount }} 篇</title>
            </rect>
            <text
              v-if="bar.articleCount > 0"
              :x="bar.aX + bar.barW / 2"
              :y="bar.aY - 5"
              text-anchor="middle"
              font-size="10.5"
              fill="#0d3f42"
            >
              {{ bar.articleCount }}
            </text>

            <rect
              :x="bar.wX"
              :y="bar.wY"
              :width="bar.barW"
              :height="Math.max(0, bar.wH)"
              rx="3"
              fill="#b56527"
            >
              <title>{{ bar.name }} · 创意作品 {{ bar.workCount }} 件</title>
            </rect>
            <text
              v-if="bar.workCount > 0"
              :x="bar.wX + bar.barW / 2"
              :y="bar.wY - 5"
              text-anchor="middle"
              font-size="10.5"
              fill="#8e4c1a"
            >
              {{ bar.workCount }}
            </text>

            <text
              :x="bar.cx"
              :y="BAR_SVG_H - 14"
              text-anchor="middle"
              font-size="11.5"
              fill="#34393c"
            >
              {{ bar.name }}
            </text>
          </g>
        </svg>
      </article>

      <!-- ③ 审核状态占比（双环形图） -->
      <article class="chart-card">
        <div class="chart-card__head">
          <div>
            <h2>内容审核状态占比</h2>
            <p>知识贡献与创意作品全生命周期状态分布</p>
          </div>
        </div>

        <div class="donut-grid">
          <div class="donut-block">
            <div class="donut-visual">
              <svg viewBox="0 0 120 120" class="donut-svg" role="img" aria-label="知识贡献状态占比">
                <circle cx="60" cy="60" :r="DONUT_R" fill="none" stroke="#eeeae0" stroke-width="14" />
                <template v-if="contributionDonut.total > 0">
                  <circle
                    v-for="seg in contributionDonut.segments"
                    :key="seg.key"
                    cx="60"
                    cy="60"
                    :r="DONUT_R"
                    fill="none"
                    :stroke="seg.color"
                    stroke-width="14"
                    :stroke-dasharray="seg.dasharray"
                    :stroke-dashoffset="seg.dashoffset"
                    transform="rotate(-90 60 60)"
                  >
                    <title>{{ seg.label }}：{{ seg.value }}（{{ seg.percent }}%）</title>
                  </circle>
                </template>
                <text x="60" y="57" text-anchor="middle" font-size="18" font-weight="700" fill="#191c1e">
                  {{ contributionDonut.total }}
                </text>
                <text x="60" y="73" text-anchor="middle" font-size="10.5" fill="#69655c">
                  知识贡献
                </text>
              </svg>
            </div>
            <ul class="donut-legend">
              <li v-for="seg in contributionDonut.segments" :key="seg.key">
                <span class="donut-legend__dot" :style="{ background: seg.color }" />
                <span class="donut-legend__label">{{ seg.label }}</span>
                <strong>{{ seg.value }}</strong>
                <span class="donut-legend__pct">{{ seg.percent }}%</span>
              </li>
            </ul>
          </div>

          <div class="donut-block">
            <div class="donut-visual">
              <svg viewBox="0 0 120 120" class="donut-svg" role="img" aria-label="创意作品状态占比">
                <circle cx="60" cy="60" :r="DONUT_R" fill="none" stroke="#eeeae0" stroke-width="14" />
                <template v-if="workDonut.total > 0">
                  <circle
                    v-for="seg in workDonut.segments"
                    :key="seg.key"
                    cx="60"
                    cy="60"
                    :r="DONUT_R"
                    fill="none"
                    :stroke="seg.color"
                    stroke-width="14"
                    :stroke-dasharray="seg.dasharray"
                    :stroke-dashoffset="seg.dashoffset"
                    transform="rotate(-90 60 60)"
                  >
                    <title>{{ seg.label }}：{{ seg.value }}（{{ seg.percent }}%）</title>
                  </circle>
                </template>
                <text x="60" y="57" text-anchor="middle" font-size="18" font-weight="700" fill="#191c1e">
                  {{ workDonut.total }}
                </text>
                <text x="60" y="73" text-anchor="middle" font-size="10.5" fill="#69655c">
                  创意作品
                </text>
              </svg>
            </div>
            <ul class="donut-legend">
              <li v-for="seg in workDonut.segments" :key="seg.key">
                <span class="donut-legend__dot" :style="{ background: seg.color }" />
                <span class="donut-legend__label">{{ seg.label }}</span>
                <strong>{{ seg.value }}</strong>
                <span class="donut-legend__pct">{{ seg.percent }}%</span>
              </li>
            </ul>
          </div>
        </div>
      </article>
    </section>
  </div>
</template>

<style scoped>
.dash-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(210px, 1fr));
  gap: var(--sp-gap);
}

.dash-card {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 18px;
  background: var(--sp-surface);
  border: 1px solid var(--sp-border);
  border-left: 3px solid var(--sp-primary);
  border-radius: var(--sp-radius-lg);
  color: inherit;
  text-decoration: none;
  transition: transform 0.15s ease, box-shadow 0.15s ease;
}

.dash-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 6px 18px rgba(15, 40, 80, 0.08);
}

.dash-card--warning { border-left-color: #b56527; }
.dash-card--danger { border-left-color: #b44842; }
.dash-card--success { border-left-color: #3e7744; }
.dash-card--info { border-left-color: #5f499c; }

.dash-card__label {
  font-size: 12px;
  color: var(--sp-text-muted);
}

.dash-card__value {
  font-family: var(--sp-font-display-num);
  font-size: 30px;
  line-height: 1.1;
  color: var(--sp-text-strong);
  font-variant-numeric: tabular-nums;
}

.dash-card__hint {
  font-size: 12px;
  color: var(--sp-text-muted);
  line-height: 1.6;
}

.dash-card__go {
  margin-top: auto;
  font-size: 12px;
  color: var(--sp-primary);
}

/* ---------------- 图表区 ---------------- */

.dash-charts {
  margin-top: 22px;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--sp-gap);
}

.chart-card {
  padding: 18px 20px;
  background: var(--sp-surface);
  border: 1px solid var(--sp-border);
  border-radius: var(--sp-radius-lg);
  box-shadow: var(--sp-shadow-sm);
}

.chart-card--wide {
  grid-column: 1 / -1;
}

.chart-card__head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 12px;
}

.chart-card__head h2 {
  margin: 0 0 4px;
  font-size: 15px;
  color: var(--sp-text-strong);
}

.chart-card__head p {
  margin: 0;
  font-size: 12px;
  color: var(--sp-text-faint);
}

.chart-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  font-size: 12px;
  color: var(--sp-text-muted);
}

.chart-legend__item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.chart-legend__item i {
  display: inline-block;
  width: 10px;
  height: 10px;
  border-radius: 3px;
}

.chart-wrap {
  position: relative;
}

.chart-tooltip {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 8px;
  padding: 6px 12px;
  border-radius: var(--sp-radius-sm);
  background: var(--sp-primary-softer);
  border: 1px solid var(--sp-border);
  font-size: 12px;
  color: var(--sp-text);
}

.chart-tooltip strong {
  color: var(--sp-text-strong);
}

.chart-svg {
  width: 100%;
  height: auto;
  display: block;
}

.donut-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
  align-items: center;
}

.donut-block {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
}

.donut-svg {
  width: 120px;
  height: 120px;
  display: block;
}

.donut-legend {
  list-style: none;
  margin: 0;
  padding: 0;
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.donut-legend li {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--sp-text);
}

.donut-legend__dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.donut-legend__label {
  flex: 1;
  color: var(--sp-text-muted);
}

.donut-legend__pct {
  width: 34px;
  text-align: right;
  color: var(--sp-text-faint);
  font-variant-numeric: tabular-nums;
}

@media (max-width: 960px) {
  .dash-charts {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 560px) {
  .donut-grid {
    grid-template-columns: 1fr;
  }
}
</style>
