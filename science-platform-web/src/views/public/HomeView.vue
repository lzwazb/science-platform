<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { getHealth } from '@/api/health'
import { getSiteContributors, getSiteStats } from '@/api/system'
import { useSiteStore } from '@/stores/site'
import { listArticles } from '@/api/article'
import { listWorks } from '@/api/work'
import { listEvents } from '@/api/event'
import ContentCard from '@/components/content/ContentCard.vue'
import { TIME_STATUS, themeOf } from '@/constants/dict'

/**
 * 首页：高信息密度现代科普门户布局（暖纸墨韵风）
 * 紧凑一行报头检索与数据 + 等高左主图/右4条速览 + 72:28 门户双栏（左：文章/作品矩阵，右：活动/共建/公告/状态）。
 */

const router = useRouter()
const siteStore = useSiteStore()
const stats = ref(null)
const quickQuery = ref('')

const site = computed(() => ({
  name: siteStore.name,
  subtitle: siteStore.subtitle,
  description: siteStore.description,
  banner: siteStore.banner,
  contact: siteStore.contact,
  announcements: siteStore.announcements,
}))

const articles = ref([])
const works = ref([])
const events = ref([])
const contributors = ref([])
const contentLoading = ref(true)
const brokenCovers = reactive({})

const expandedAnnouncement = ref(null)
function toggleAnnouncement(id) {
  expandedAnnouncement.value = expandedAnnouncement.value === id ? null : id
}

function handleQuickSearch() {
  const kw = quickQuery.value.trim()
  router.push(kw ? { path: '/knowledge', query: { keyword: kw } } : '/knowledge')
}

const health = ref(null)
const healthError = ref('')

async function loadStats() {
  try {
    stats.value = await getSiteStats()
  } catch {
    stats.value = null
  }
}

async function loadContributors() {
  try {
    contributors.value = (await getSiteContributors(5)) || []
  } catch {
    contributors.value = []
  }
}

async function loadContent() {
  contentLoading.value = true
  // 拉取 8 篇最新科普文章 + 6 件作品 + 活动，首屏与主内容区信息饱满
  const [articleResult, workResult, eventResult] = await Promise.allSettled([
    listArticles({ page: 1, size: 8 }),
    listWorks({ page: 1, size: 6 }),
    listEvents(),
  ])

  articles.value = articleResult.status === 'fulfilled' ? articleResult.value.records || [] : []
  works.value = workResult.status === 'fulfilled' ? workResult.value.records || [] : []
  events.value = eventResult.status === 'fulfilled' ? eventResult.value || [] : []

  contentLoading.value = false
}

async function loadHealth() {
  try {
    health.value = await getHealth()
    healthError.value = ''
  } catch {
    health.value = null
    healthError.value = '后端服务未连接'
  }
}

/** 首屏头版：左主图轮播最新 5 篇 + 右 4 条紧凑速览（等高严丝合缝） */
const featuredArticles = computed(() => articles.value.slice(0, 5))
const activeSlide = ref(0)
const featurePaused = ref(false)
let featureTimer = null

const currentFeature = computed(() => featuredArticles.value[activeSlide.value] || null)
const railArticles = computed(() => articles.value.slice(1, 5))

function stopFeatureAutoplay() {
  if (featureTimer) {
    clearInterval(featureTimer)
    featureTimer = null
  }
}

function startFeatureAutoplay() {
  stopFeatureAutoplay()
  if (featuredArticles.value.length <= 1) return
  featureTimer = setInterval(() => {
    if (!featurePaused.value && featuredArticles.value.length > 1) {
      activeSlide.value = (activeSlide.value + 1) % featuredArticles.value.length
    }
  }, 5000)
}

function goFeatureSlide(index) {
  const len = featuredArticles.value.length
  if (len === 0) return
  activeSlide.value = ((index % len) + len) % len
  startFeatureAutoplay()
}

function prevFeatureSlide() {
  goFeatureSlide(activeSlide.value - 1)
}

function nextFeatureSlide() {
  goFeatureSlide(activeSlide.value + 1)
}

watch(
  () => featuredArticles.value.length,
  (len) => {
    if (activeSlide.value >= len) {
      activeSlide.value = 0
    }
    startFeatureAutoplay()
  },
)

onBeforeUnmount(() => {
  stopFeatureAutoplay()
})
/** 主栏文章网格：展示最新 6 篇（或剩余篇目，确保 3 列两行饱满展示） */
const feedArticles = computed(() => {
  const rest = articles.value.slice(5)
  // 若总数 <= 8，下方用全部最新 6 篇组成完整 2×3 矩阵，避免只剩 2–3 张孤卡片
  return rest.length >= 6 ? rest.slice(0, 6) : articles.value.slice(0, 6)
})

const statItems = computed(() => {
  const s = stats.value
  if (!s) return []
  return [
    { key: 'article', value: s.articleCount, label: '科普文章' },
    { key: 'work', value: s.workCount, label: '创意作品' },
    { key: 'event', value: s.eventCount, label: '主题活动' },
    { key: 'contribution', value: s.adoptedContributionCount, label: '已采纳建议' },
    { key: 'creator', value: s.creatorCount, label: '创作者' },
  ]
})

const workflow = [
  { step: '01', title: '阅读核验', detail: '按学科与专题浏览经核对的科普条目' },
  { step: '02', title: '提出共建', detail: '提交补充或纠错建议，附可查证来源' },
  { step: '03', title: '双栏编审', detail: '评审员对照原文与行级差异逐条审阅' },
  { step: '04', title: '版本留痕', detail: '正文更新升版，旧快照留存并通知本人' },
]

const ongoingEvents = computed(() =>
  events.value.filter((event) => event.acceptingSubmission),
)
const otherEvents = computed(() =>
  events.value.filter((event) => !event.acceptingSubmission),
)
const displayEvents = computed(() => [...ongoingEvents.value, ...otherEvents.value].slice(0, 3))

const timeMeta = TIME_STATUS

function formatDate(value) {
  return (value || '').slice(0, 10)
}

onMounted(() => {
  loadStats()
  loadContributors()
  loadContent()
  loadHealth()
})
</script>

<template>
  <div class="portal">
    <!-- 一、紧凑一行报头概览条：数据 + 标语 + 快捷检索，不占首屏高度 -->
    <section class="brief-bar">
      <div class="brief-bar__left">
        <span class="brief-bar__dot" aria-hidden="true" />
        <span class="brief-bar__motto">{{ site.banner || site.description }}</span>
      </div>

      <div class="brief-bar__right">
        <dl v-if="statItems.length" class="brief-metrics">
          <div v-for="item in statItems" :key="item.key" class="brief-metric">
            <dd>{{ item.value }}</dd>
            <dt>{{ item.label }}</dt>
          </div>
        </dl>

        <form class="brief-search" @submit.prevent="handleQuickSearch">
          <input
            v-model="quickQuery"
            type="text"
            placeholder="快速检索科普文章…"
            aria-label="快速检索科普文章"
          />
          <button type="submit">检索</button>
        </form>
      </div>
    </section>

    <!-- 二、高密度首屏头版：左主推 5 篇封面滚动推荐 + 右 4 条紧凑速览（严格等高对齐） -->
    <section v-loading="contentLoading" class="front-grid">
      <div
        v-if="featuredArticles.length"
        class="feature-carousel"
        @mouseenter="featurePaused = true"
        @mouseleave="featurePaused = false"
      >
        <RouterLink
          v-for="(item, idx) in featuredArticles"
          :key="item.id"
          :to="`/knowledge/${item.id}`"
          class="feature-card"
          :class="{ 'feature-card--active': idx === activeSlide }"
          :style="{ '--cat': themeOf(item.categoryName).color }"
          :tabindex="idx === activeSlide ? 0 : -1"
          :aria-hidden="idx !== activeSlide"
        >
          <img
            v-if="item.coverUrl && !brokenCovers[item.id]"
            :src="item.coverUrl"
            :alt="item.title"
            class="feature-card__img"
            @error="brokenCovers[item.id] = true"
          />
          <div v-else class="feature-card__fallback">
            {{ (item.title || '科').charAt(0) }}
          </div>

          <div class="feature-card__scrim" />

          <div class="feature-card__bottom">
            <div class="feature-card__meta">
              <span class="feature-card__cat">{{ item.categoryName || '科普' }}</span>
              <span>·</span>
              <span>{{ formatDate(item.publishedAt) }}</span>
              <span>·</span>
              <span>{{ item.viewCount }} 次阅读</span>
            </div>
            <h1>{{ item.title }}</h1>
            <p v-if="item.summary">{{ item.summary }}</p>
          </div>
        </RouterLink>

        <!-- 顶部固定标签与切换控制（独立于链接层，避免误触跳转） -->
        <div class="feature-card__top">
          <div class="feature-card__badges">
            <span class="feature-card__pill">封面推荐</span>
            <span v-if="currentFeature?.versionNo > 1" class="feature-card__ver">
              第 {{ currentFeature.versionNo }} 版
            </span>
          </div>

          <div v-if="featuredArticles.length > 1" class="feature-controls">
            <span class="feature-controls__counter">
              {{ String(activeSlide + 1).padStart(2, '0') }} / {{ String(featuredArticles.length).padStart(2, '0') }}
            </span>
            <button
              type="button"
              class="feature-controls__btn"
              aria-label="上一篇封面推荐"
              @click.stop.prevent="prevFeatureSlide"
            >
              <svg viewBox="0 0 16 16" width="13" height="13" fill="none">
                <path d="M10 3.5L5.5 8L10 12.5" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
              </svg>
            </button>
            <button
              type="button"
              class="feature-controls__btn"
              aria-label="下一篇封面推荐"
              @click.stop.prevent="nextFeatureSlide"
            >
              <svg viewBox="0 0 16 16" width="13" height="13" fill="none">
                <path d="M6 3.5L10.5 8L6 12.5" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
              </svg>
            </button>
          </div>
        </div>

        <!-- 底部 5 篇切换指示条 -->
        <div v-if="featuredArticles.length > 1" class="feature-dots" role="tablist" aria-label="封面推荐切换">
          <button
            v-for="(item, idx) in featuredArticles"
            :key="item.id"
            type="button"
            role="tab"
            class="feature-dot"
            :class="{ 'feature-dot--active': idx === activeSlide }"
            :aria-selected="idx === activeSlide"
            :aria-label="`切换到第 ${idx + 1} 篇：${item.title}`"
            :title="item.title"
            @click.stop.prevent="goFeatureSlide(idx)"
          />
        </div>
      </div>

      <!-- 右侧 4 条紧凑速览卡片：无冗余摘要，4 条刚好与左主图严丝合缝等高 -->
      <div class="rail-box">
        <div class="rail-box__head">
          <h2>近期刊发</h2>
          <RouterLink to="/knowledge" class="more-link">全部 {{ stats?.articleCount ?? '' }} 篇 →</RouterLink>
        </div>

        <div class="rail-list">
          <RouterLink
            v-for="item in railArticles"
            :key="item.id"
            :to="`/knowledge/${item.id}`"
            class="rail-row"
            :style="{ '--cat': themeOf(item.categoryName).color }"
          >
            <div class="rail-row__thumb">
              <img
                v-if="item.coverUrl && !brokenCovers[item.id]"
                :src="item.coverUrl"
                :alt="item.title"
                loading="lazy"
                @error="brokenCovers[item.id] = true"
              />
              <span v-else class="rail-row__fallback">{{ (item.title || '?').charAt(0) }}</span>
            </div>

            <div class="rail-row__info">
              <div class="rail-row__meta">
                <span class="rail-row__cat">{{ item.categoryName }}</span>
                <span class="rail-row__stat">{{ item.viewCount }} 阅读</span>
              </div>
              <h3>{{ item.title }}</h3>
            </div>
          </RouterLink>
        </div>
      </div>
    </section>

    <!-- 三、经典门户 72:28 双栏主体：左栏内容矩阵，右栏活动/共建/公告/状态 -->
    <div class="portal-body">
      <main class="portal-main">
        <!-- 科普知识库精选 -->
        <section class="block">
          <div class="block__head">
            <div class="block__title-wrap">
              <h2>科普知识库</h2>
              <span class="block__sub">人工核对 · 支持读者纠错与版本回溯</span>
            </div>
            <RouterLink to="/knowledge" class="more-link">进入知识库 →</RouterLink>
          </div>

          <div class="card-grid-3">
            <ContentCard
              v-for="article in feedArticles"
              :key="article.id"
              :to="`/knowledge/${article.id}`"
              :cover="article.coverUrl || ''"
              :title="article.title"
              :summary="article.summary"
              :category="article.categoryName"
              :meta-right="`${article.viewCount} 阅读`"
              :summary-lines="2"
            >
              <template v-if="article.versionNo > 1" #badge>
                <span class="card-version">v{{ article.versionNo }}</span>
              </template>
            </ContentCard>
          </div>
        </section>

        <!-- 创意作品广场 -->
        <section class="block">
          <div class="block__head">
            <div class="block__title-wrap">
              <h2>创意作品展廊</h2>
              <span class="block__sub">图文、漫画与信息图解 · 与同学科文章双向联动</span>
            </div>
            <RouterLink to="/works" class="more-link">全部作品 →</RouterLink>
          </div>

          <div v-loading="contentLoading" class="card-grid-3">
            <ContentCard
              v-for="work in works"
              :key="work.id"
              :to="`/works/${work.id}`"
              :cover="work.coverUrl || ''"
              :title="work.title"
              :summary="work.description"
              :tag="work.categoryName"
              :category="work.knowledgeCategoryName"
              :left="work.creatorName"
              :right="work.viewCount ? `${work.viewCount} 浏览` : ''"
              :summary-lines="2"
            />
            <el-empty
              v-if="!contentLoading && works.length === 0"
              description="暂无已发布作品"
              :image-size="72"
              class="grid-empty"
            />
          </div>
        </section>
      </main>

      <!-- 右侧功能信息栏 -->
      <aside class="portal-aside">
        <!-- 主题创作活动 -->
        <section class="side-panel">
          <div class="side-panel__head">
            <h2>主题创作活动</h2>
            <RouterLink to="/events" class="more-link">全部 →</RouterLink>
          </div>

          <div v-if="displayEvents.length" class="side-events">
            <RouterLink
              v-for="event in displayEvents"
              :key="event.id"
              :to="`/events/${event.id}`"
              class="side-event"
            >
              <div class="side-event__top">
                <span
                  class="event-pill"
                  :class="`event-pill--${event.timeStatus?.toLowerCase() || 'info'}`"
                >
                  {{ timeMeta[event.timeStatus]?.text || event.timeStatus }}
                </span>
                <span class="side-event__count">{{ event.submissionCount }} 件投稿</span>
              </div>
              <h3>{{ event.title }}</h3>
              <p class="side-event__date">
                {{ formatDate(event.startAt) }} ~ {{ formatDate(event.endAt) }}
              </p>
            </RouterLink>
          </div>
          <p v-else class="side-empty">暂无活动</p>
        </section>

        <!-- 知识共建机制（紧凑步骤卡片） -->
        <section class="side-panel">
          <div class="side-panel__head">
            <h2>知识共建机制</h2>
            <span class="side-badge">已采纳 {{ stats?.adoptedContributionCount ?? 0 }} 条</span>
          </div>

          <ol class="side-steps">
            <li v-for="item in workflow" :key="item.step" class="side-step">
              <span class="side-step__no">{{ item.step }}</span>
              <div>
                <strong>{{ item.title }}</strong>
                <p>{{ item.detail }}</p>
              </div>
            </li>
          </ol>

          <div class="side-panel__foot">
            <RouterLink to="/topics" class="side-cta">按专题探索科普 →</RouterLink>
          </div>
        </section>

        <!-- 知识共创贡献榜 -->
        <section class="side-panel">
          <div class="side-panel__head">
            <h2>知识共创贡献榜</h2>
            <span class="side-hint">按已采纳计</span>
          </div>

          <ol v-if="contributors.length" class="side-rank">
            <li v-for="(item, idx) in contributors" :key="item.userId" class="side-rank__item">
              <span class="side-rank__no" :class="{ 'side-rank__no--top': idx === 0 }">
                {{ String(idx + 1).padStart(2, '0') }}
              </span>
              <span class="side-rank__avatar" aria-hidden="true">
                {{ (item.nickname || '共').charAt(0) }}
              </span>
              <div class="side-rank__info">
                <strong>{{ item.nickname }}</strong>
                <p>{{ item.bio || '热心参与科普知识核验与补充' }}</p>
              </div>
              <span class="side-rank__count">采纳 {{ item.adoptedCount }}</span>
            </li>
          </ol>

          <p v-else class="side-empty">
            暂无已采纳记录，前往<RouterLink to="/knowledge" class="more-link">知识库</RouterLink>提交首条共创建议。
          </p>
        </section>

        <!-- 编辑部公告 -->
        <section v-if="site.announcements?.length" class="side-panel">
          <div class="side-panel__head">
            <h2>编辑部公告</h2>
            <span class="side-hint">点击展开</span>
          </div>

          <ul class="side-notices">
            <li
              v-for="item in site.announcements"
              :key="item.id"
              class="side-notice"
              :class="{ 'side-notice--open': expandedAnnouncement === item.id }"
              @click="toggleAnnouncement(item.id)"
            >
              <div class="side-notice__head">
                <strong>{{ item.title }}</strong>
                <span>{{ formatDate(item.publishedAt) }}</span>
              </div>
              <p v-if="expandedAnnouncement === item.id" class="side-notice__body">
                {{ item.content }}
              </p>
            </li>
          </ul>
        </section>

        <!-- 极简连通状态 -->
        <div class="side-status">
          <template v-if="health">
            <span class="status-dot status-dot--ok" />
            <span>服务正常 · {{ health.db?.database }} · {{ health.db?.publishedArticleCount }} 篇在线</span>
          </template>
          <template v-else>
            <span class="status-dot status-dot--down" />
            <span>{{ healthError || '检测状态中…' }}</span>
          </template>
        </div>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.portal {
  max-width: var(--sp-container);
  margin: 0 auto;
  padding: 16px 24px 40px;
}

/* ---------- 一、紧凑一行报头概览条 ---------- */

.brief-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px 20px;
  padding: 10px 16px;
  margin-bottom: 18px;
  background: var(--sp-surface);
  border: 1px solid var(--sp-border);
  border-radius: var(--sp-radius);
}

.brief-bar__left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  flex: 1 1 280px;
}

.brief-bar__dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--sp-accent);
  flex-shrink: 0;
}

.brief-bar__motto {
  font-size: 13px;
  color: var(--sp-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.brief-bar__right {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 16px;
}

.brief-metrics {
  display: flex;
  align-items: baseline;
  gap: 14px;
  margin: 0;
}

.brief-metric {
  display: inline-flex;
  align-items: baseline;
  gap: 4px;
}

.brief-metric dd {
  margin: 0;
  font-family: var(--sp-font-display-num);
  font-size: 16px;
  font-weight: 700;
  color: var(--sp-primary-dark);
  font-variant-numeric: tabular-nums;
}

.brief-metric dt {
  font-size: 11.5px;
  color: var(--sp-text-muted);
}

.brief-search {
  display: flex;
  align-items: stretch;
  height: 30px;
  border: 1px solid var(--sp-border-strong);
  border-radius: var(--sp-radius-sm);
  overflow: hidden;
  background: var(--sp-bg);
}

.brief-search input {
  width: 170px;
  padding: 0 10px;
  border: none;
  background: transparent;
  font-size: 12.5px;
  color: var(--sp-text-strong);
  outline: none;
}

.brief-search input::placeholder {
  color: var(--sp-text-faint);
}

.brief-search button {
  padding: 0 12px;
  border: none;
  border-left: 1px solid var(--sp-border);
  background: var(--sp-primary);
  color: #fff;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  transition: background var(--sp-transition);
}

.brief-search button:hover {
  background: var(--sp-primary-dark);
}

/* ---------- 二、等高首屏头版：左主推 + 右4条紧凑速览 ---------- */

.front-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.32fr) minmax(0, 1fr);
  gap: 18px;
  align-items: stretch;
}

.feature-carousel {
  position: relative;
  min-height: 368px;
  border-radius: var(--sp-radius);
  overflow: hidden;
  background: #172325;
  border: 1px solid var(--sp-border-strong);
}

.feature-card {
  position: absolute;
  inset: 0;
  z-index: 1;
  display: flex;
  flex-direction: column;
  justify-content: flex-end;
  text-decoration: none;
  opacity: 0;
  pointer-events: none;
  transition: opacity 0.58s cubic-bezier(0.22, 1, 0.36, 1);
}

.feature-card--active {
  z-index: 2;
  opacity: 1;
  pointer-events: auto;
}

.feature-card__img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  transform: scale(1.03);
  transition: transform 0.72s cubic-bezier(0.22, 0.61, 0.36, 1);
}

.feature-card--active .feature-card__img {
  transform: scale(1);
}

.feature-carousel:hover .feature-card--active .feature-card__img {
  transform: scale(1.035);
}

.feature-card__fallback {
  position: absolute;
  inset: 0;
  display: grid;
  place-items: center;
  font-family: var(--sp-font-serif);
  font-size: 64px;
  color: rgba(255, 255, 255, 0.2);
}

.feature-card__scrim {
  position: absolute;
  inset: 0;
  background: linear-gradient(
    to top,
    rgba(14, 18, 20, 0.92) 0%,
    rgba(14, 18, 20, 0.52) 44%,
    rgba(14, 18, 20, 0.14) 100%
  );
}

.feature-card__top {
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  z-index: 4;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 14px 18px;
  pointer-events: none;
}

.feature-card__badges {
  display: flex;
  align-items: center;
  gap: 8px;
}

.feature-card__pill {
  padding: 2px 9px;
  border-radius: 3px;
  background: var(--sp-accent);
  color: #fff;
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.4px;
}

.feature-card__ver {
  padding: 2px 8px;
  border-radius: 3px;
  background: rgba(25, 28, 30, 0.72);
  color: #f3efe6;
  font-family: var(--sp-font-mono);
  font-size: 11px;
}

.feature-controls {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  pointer-events: auto;
}

.feature-controls__counter {
  margin-right: 4px;
  padding: 2px 8px;
  border-radius: 999px;
  background: rgba(14, 22, 25, 0.58);
  border: 1px solid rgba(255, 255, 255, 0.16);
  backdrop-filter: blur(6px);
  color: rgba(247, 244, 238, 0.9);
  font-family: var(--sp-font-display-num);
  font-size: 11.5px;
  font-variant-numeric: tabular-nums;
}

.feature-controls__btn {
  display: inline-grid;
  place-items: center;
  width: 26px;
  height: 26px;
  padding: 0;
  border-radius: 6px;
  border: 1px solid rgba(255, 255, 255, 0.22);
  background: rgba(14, 22, 25, 0.56);
  backdrop-filter: blur(6px);
  color: #f7f4ee;
  cursor: pointer;
  transition: background-color 0.2s ease, border-color 0.2s ease, transform 0.16s ease;
}

.feature-controls__btn:hover {
  background: rgba(20, 89, 92, 0.85);
  border-color: rgba(255, 255, 255, 0.45);
}

.feature-controls__btn:active {
  transform: scale(0.94);
}

.feature-card__bottom {
  position: relative;
  z-index: 2;
  padding: 20px 22px 34px;
  color: #f7f4ee;
}

.feature-dots {
  position: absolute;
  left: 22px;
  bottom: 14px;
  z-index: 4;
  display: flex;
  align-items: center;
  gap: 6px;
}

.feature-dot {
  width: 8px;
  height: 4px;
  padding: 0;
  border: none;
  border-radius: 999px;
  background: rgba(247, 244, 238, 0.36);
  cursor: pointer;
  transition: width 0.28s cubic-bezier(0.22, 1, 0.36, 1), background-color 0.24s ease;
}

.feature-dot:hover {
  background: rgba(247, 244, 238, 0.72);
}

.feature-dot--active {
  width: 24px;
  background: #f0b272;
}

.feature-card__meta {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-bottom: 8px;
  font-size: 12px;
  color: rgba(247, 244, 238, 0.78);
  font-variant-numeric: tabular-nums;
}

.feature-card__cat {
  font-weight: 600;
  color: #f4d3a7;
}

.feature-card__bottom h1 {
  margin: 0 0 8px;
  font-family: var(--sp-font-serif);
  font-size: 23px;
  font-weight: 700;
  line-height: 1.35;
  color: #fff;
}

.feature-card__bottom p {
  margin: 0;
  font-size: 13px;
  line-height: 1.68;
  color: rgba(247, 244, 238, 0.86);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

/* 右侧 4 条紧凑速览：白纸卡片，严格等高 */
.rail-box {
  display: flex;
  flex-direction: column;
  background: var(--sp-surface);
  border: 1px solid var(--sp-border);
  border-radius: var(--sp-radius);
  padding: 14px 16px 10px;
}

.rail-box__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--sp-border);
}

.rail-box__head h2 {
  margin: 0;
  font-size: 15.5px;
  font-weight: 700;
  color: var(--sp-text-strong);
}

.rail-list {
  display: flex;
  flex-direction: column;
  flex: 1;
  justify-content: space-between;
}

.rail-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 0;
  border-bottom: 1px solid var(--sp-border);
  text-decoration: none;
}

.rail-row:last-child {
  border-bottom: none;
  padding-bottom: 4px;
}

.rail-row__thumb {
  flex-shrink: 0;
  width: 96px;
  aspect-ratio: 16 / 10;
  border-radius: 4px;
  overflow: hidden;
  background: var(--sp-bg-warm);
  border: 1px solid var(--sp-border);
}

.rail-row__thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  transition: transform 0.4s ease;
}

.rail-row:hover .rail-row__thumb img {
  transform: scale(1.06);
}

.rail-row__fallback {
  width: 100%;
  height: 100%;
  display: grid;
  place-items: center;
  font-weight: 700;
  color: var(--cat, var(--sp-primary));
}

.rail-row__info {
  flex: 1;
  min-width: 0;
}

.rail-row__meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 4px;
}

.rail-row__cat {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 11px;
  font-weight: 600;
  color: var(--cat, var(--sp-primary-dark));
}

.rail-row__cat::before {
  content: '';
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--cat, var(--sp-primary));
}

.rail-row__stat {
  font-family: var(--sp-font-mono);
  font-size: 11px;
  color: var(--sp-text-faint);
}

.rail-row__info h3 {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  line-height: 1.4;
  color: var(--sp-text-strong);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  transition: color var(--sp-transition);
}

.rail-row:hover .rail-row__info h3 {
  color: var(--sp-primary);
}

/* ---------- 三、72:28 门户双栏主体 ---------- */

.portal-body {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 310px;
  gap: 22px;
  margin-top: 24px;
  align-items: start;
}

.portal-main {
  display: flex;
  flex-direction: column;
  gap: 28px;
  min-width: 0;
}

.block__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--sp-border-strong);
}

.block__title-wrap {
  display: flex;
  align-items: baseline;
  gap: 12px;
  flex-wrap: wrap;
}

.block__head h2 {
  margin: 0;
  font-size: 18px;
  font-weight: 700;
  color: var(--sp-text-strong);
}

.block__sub {
  font-size: 12px;
  color: var(--sp-text-faint);
}

.more-link {
  flex-shrink: 0;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--sp-primary-dark);
  text-decoration: none;
}

.more-link:hover {
  text-decoration: underline;
  text-underline-offset: 3px;
}

.card-grid-3 {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 15px;
}

.card-version {
  position: absolute;
  top: 8px;
  right: 8px;
  padding: 1px 7px;
  border-radius: 3px;
  background: rgba(25, 28, 30, 0.8);
  color: #f7f4ee;
  font-family: var(--sp-font-mono);
  font-size: 11px;
}

.grid-empty {
  grid-column: 1 / -1;
}

/* ---------- 右侧功能信息栏 ---------- */

.portal-aside {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.side-panel {
  background: var(--sp-surface);
  border: 1px solid var(--sp-border);
  border-radius: var(--sp-radius);
  padding: 14px 16px;
}

.side-panel__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-bottom: 10px;
  margin-bottom: 10px;
  border-bottom: 1px solid var(--sp-border);
}

.side-panel__head h2 {
  margin: 0;
  font-size: 15px;
  font-weight: 700;
  color: var(--sp-text-strong);
}

.side-badge {
  padding: 1px 7px;
  border-radius: 3px;
  background: var(--sp-accent-soft);
  color: var(--sp-accent-dark);
  font-size: 11px;
  font-weight: 600;
}

.side-hint {
  font-size: 11px;
  color: var(--sp-text-faint);
}

.side-events {
  display: flex;
  flex-direction: column;
}

.side-event {
  padding: 10px 0;
  border-bottom: 1px solid var(--sp-border);
  text-decoration: none;
}

.side-event:first-child {
  padding-top: 2px;
}

.side-event:last-child {
  border-bottom: none;
  padding-bottom: 2px;
}

.side-event__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 5px;
}

.event-pill {
  padding: 1px 7px;
  border-radius: 3px;
  font-size: 11px;
  font-weight: 600;
}

.event-pill--ongoing {
  background: var(--sp-primary-soft);
  color: var(--sp-primary-dark);
}

.event-pill--ended,
.event-pill--not_started,
.event-pill--info {
  background: var(--sp-bg-warm);
  color: var(--sp-text-muted);
}

.side-event__count {
  font-family: var(--sp-font-mono);
  font-size: 11px;
  color: var(--sp-text-muted);
}

.side-event h3 {
  margin: 0 0 4px;
  font-size: 13.5px;
  font-weight: 600;
  line-height: 1.45;
  color: var(--sp-text-strong);
  transition: color var(--sp-transition);
}

.side-event:hover h3 {
  color: var(--sp-primary);
}

.side-event__date {
  margin: 0;
  font-family: var(--sp-font-mono);
  font-size: 11px;
  color: var(--sp-text-faint);
}

.side-empty {
  margin: 8px 0;
  font-size: 12.5px;
  color: var(--sp-text-faint);
}

/* 紧凑共建四步 */
.side-steps {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.side-step {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}

.side-step__no {
  flex-shrink: 0;
  font-family: var(--sp-font-display-num);
  font-size: 16px;
  font-weight: 700;
  line-height: 1.3;
  color: var(--sp-accent);
  width: 22px;
}

.side-step strong {
  display: block;
  font-size: 13px;
  color: var(--sp-text-strong);
  margin-bottom: 2px;
}

.side-step p {
  margin: 0;
  font-size: 12px;
  line-height: 1.55;
  color: var(--sp-text-muted);
}

.side-panel__foot {
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px solid var(--sp-border);
}

.side-cta {
  display: block;
  text-align: center;
  padding: 7px 12px;
  border-radius: var(--sp-radius-sm);
  background: var(--sp-primary-soft);
  color: var(--sp-primary-dark);
  font-size: 12.5px;
  font-weight: 600;
  text-decoration: none;
  transition: background var(--sp-transition);
}

.side-cta:hover {
  background: var(--sp-primary);
  color: #fff;
}

/* 知识共创贡献榜 */
.side-rank {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.side-rank__item {
  display: flex;
  align-items: center;
  gap: 9px;
}

.side-rank__no {
  flex-shrink: 0;
  width: 20px;
  font-family: var(--sp-font-display-num);
  font-size: 14px;
  font-weight: 700;
  color: var(--sp-text-faint);
}

.side-rank__no--top {
  color: var(--sp-accent);
}

.side-rank__avatar {
  flex-shrink: 0;
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--sp-primary-soft);
  color: var(--sp-primary-dark);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 600;
}

.side-rank__info {
  flex: 1;
  min-width: 0;
}

.side-rank__info strong {
  display: block;
  font-size: 13px;
  color: var(--sp-text-strong);
  line-height: 1.3;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.side-rank__info p {
  margin: 2px 0 0;
  font-size: 11.5px;
  color: var(--sp-text-faint);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.side-rank__count {
  flex-shrink: 0;
  padding: 2px 7px;
  border-radius: 3px;
  background: var(--sp-accent-soft);
  color: var(--sp-accent-dark);
  font-family: var(--sp-font-mono);
  font-size: 11px;
  font-weight: 600;
}

/* 公告 */
.side-notices {
  list-style: none;
  margin: 0;
  padding: 0;
}

.side-notice {
  padding: 9px 0;
  border-bottom: 1px solid var(--sp-border);
  cursor: pointer;
}

.side-notice:first-child {
  padding-top: 2px;
}

.side-notice:last-child {
  border-bottom: none;
  padding-bottom: 2px;
}

.side-notice__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
}

.side-notice__head strong {
  font-size: 13px;
  font-weight: 600;
  color: var(--sp-text-strong);
  line-height: 1.45;
}

.side-notice:hover .side-notice__head strong,
.side-notice--open .side-notice__head strong {
  color: var(--sp-primary);
}

.side-notice__head span {
  flex-shrink: 0;
  font-family: var(--sp-font-mono);
  font-size: 11px;
  color: var(--sp-text-faint);
}

.side-notice__body {
  margin: 6px 0 2px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--sp-text-muted);
  white-space: pre-wrap;
}

/* 侧栏底部极简状态 */
.side-status {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 9px 14px;
  border: 1px solid var(--sp-border);
  border-radius: var(--sp-radius);
  background: var(--sp-bg-warm);
  font-family: var(--sp-font-mono);
  font-size: 11px;
  color: var(--sp-text-muted);
}

.status-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  flex-shrink: 0;
}

.status-dot--ok {
  background: #2f855a;
}

.status-dot--down {
  background: #c53030;
}

/* ---------- 响应式 ---------- */

@media (max-width: 1080px) {
  .front-grid {
    grid-template-columns: 1fr;
  }

  .feature-carousel {
    min-height: 320px;
  }

  .portal-body {
    grid-template-columns: 1fr;
  }

  .portal-aside {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 14px;
  }
}

@media (max-width: 768px) {
  .portal {
    padding: 14px 16px 32px;
  }

  .card-grid-3 {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .portal-aside {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 560px) {
  .card-grid-3 {
    grid-template-columns: 1fr;
  }

  .brief-search {
    width: 100%;
  }

  .brief-search input {
    flex: 1;
    width: auto;
  }
}
</style>
