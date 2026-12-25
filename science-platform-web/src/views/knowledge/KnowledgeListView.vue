<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { listArticles } from '@/api/article'
import { listCategories } from '@/api/category'
import ContentCard from '@/components/content/ContentCard.vue'
import { themeOf } from '@/constants/dict'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const loadError = ref('')
const articles = ref([])
const categories = ref([])
const total = ref(0)

const keyword = ref(typeof route.query.keyword === 'string' ? route.query.keyword : '')
const activeCategoryId = ref(route.query.categoryId ? Number(route.query.categoryId) : null)
const sortBy = ref(route.query.sortBy === 'hot' ? 'hot' : 'latest')
const page = ref(route.query.page ? Number(route.query.page) : 1)
const size = ref(9)

/** 搜索框输入与已提交的搜索词分离，避免输入过程中反复请求 */
const searchInput = ref(keyword.value)

const activeCategoryName = computed(() => {
  if (!activeCategoryId.value) return '全部'
  return categories.value.find((c) => c.id === activeCategoryId.value)?.name || '全部'
})

async function fetchArticles() {
  loading.value = true
  loadError.value = ''
  try {
    const data = await listArticles({
      page: page.value,
      size: size.value,
      categoryId: activeCategoryId.value || undefined,
      keyword: keyword.value || undefined,
      sortBy: sortBy.value,
    })
    articles.value = data.records || []
    total.value = data.total || 0
  } catch (error) {
    loadError.value = error?.response?.data?.message || '加载失败，请稍后重试'
    articles.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

async function fetchCategories() {
  try {
    categories.value = await listCategories({ type: 'ARTICLE' })
  } catch {
    categories.value = []
  }
}

/** 把当前筛选条件写进地址栏，保证刷新与分享后状态不丢 */
function syncQuery() {
  const query = {}
  if (keyword.value) query.keyword = keyword.value
  if (activeCategoryId.value) query.categoryId = String(activeCategoryId.value)
  if (sortBy.value !== 'latest') query.sortBy = sortBy.value
  if (page.value > 1) query.page = String(page.value)
  router.replace({ path: '/knowledge', query })
}

function selectSort(next) {
  if (sortBy.value === next) return
  sortBy.value = next
  page.value = 1
  syncQuery()
  fetchArticles()
}

function applyFilters() {
  keyword.value = searchInput.value.trim()
  page.value = 1
  syncQuery()
  fetchArticles()
}

function selectCategory(id) {
  activeCategoryId.value = activeCategoryId.value === id ? null : id
  page.value = 1
  syncQuery()
  fetchArticles()
}

function resetFilters() {
  keyword.value = ''
  searchInput.value = ''
  activeCategoryId.value = null
  page.value = 1
  syncQuery()
  fetchArticles()
}

function handlePageChange(newPage) {
  page.value = newPage
  syncQuery()
  fetchArticles()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

watch(
  () => route.query,
  () => {
    // 浏览器前进/后退时同步状态
    const q = route.query
    const nextKeyword = typeof q.keyword === 'string' ? q.keyword : ''
    const nextCategory = q.categoryId ? Number(q.categoryId) : null
    const nextSort = q.sortBy === 'hot' ? 'hot' : 'latest'
    const nextPage = q.page ? Number(q.page) : 1
    if (
      nextKeyword !== keyword.value ||
      nextCategory !== activeCategoryId.value ||
      nextSort !== sortBy.value ||
      nextPage !== page.value
    ) {
      keyword.value = nextKeyword
      searchInput.value = nextKeyword
      activeCategoryId.value = nextCategory
      sortBy.value = nextSort
      page.value = nextPage
      fetchArticles()
    }
  },
)

onMounted(() => {
  fetchCategories()
  fetchArticles()
})
</script>

<template>
  <div class="kb-page">
    <header class="kb-header">
      <div class="kb-header__text">
        <h1>科普知识库</h1>
        <p>经过核对的科普文章，按学科分类与专题系统组织；发现疏漏可随时提交纠错建议。</p>
      </div>

      <div class="kb-search">
        <el-input
          v-model="searchInput"
          placeholder="搜索标题、摘要或正文，例如：DNA、富兰克林"
          size="large"
          clearable
          @keyup.enter="applyFilters"
        >
          <template #append>
            <el-button type="primary" @click="applyFilters">检索</el-button>
          </template>
        </el-input>
      </div>
    </header>

    <section class="kb-filters">
      <div class="kb-filters__tabs" role="tablist" aria-label="按学科筛选">
        <button
          type="button"
          class="kb-chip"
          :class="{ 'kb-chip--active': activeCategoryId === null }"
          @click="selectCategory(null)"
        >
          全部学科
        </button>
        <button
          v-for="category in categories"
          :key="category.id"
          type="button"
          class="kb-chip"
          :class="{ 'kb-chip--active': activeCategoryId === category.id }"
          :style="{ '--cat': themeOf(category.name).color }"
          @click="selectCategory(category.id)"
        >
          <span class="kb-chip__dot" aria-hidden="true" />
          {{ category.name }}
        </button>
      </div>

      <div class="kb-result-bar">
        <div class="kb-result-bar__left">
          <span>
            共 <strong>{{ total }}</strong> 篇
            <template v-if="keyword"> · 关键词「{{ keyword }}」</template>
            · {{ activeCategoryName }}
          </span>
          <button
            v-if="keyword || activeCategoryId"
            type="button"
            class="kb-reset-btn"
            @click="resetFilters"
          >
            清空筛选
          </button>
        </div>

        <div class="kb-sort" role="group" aria-label="排序方式">
          <button
            type="button"
            class="kb-sort__btn"
            :class="{ 'kb-sort__btn--active': sortBy === 'latest' }"
            @click="selectSort('latest')"
          >
            最新发布
          </button>
          <button
            type="button"
            class="kb-sort__btn"
            :class="{ 'kb-sort__btn--active': sortBy === 'hot' }"
            @click="selectSort('hot')"
          >
            热门传播
          </button>
        </div>
      </div>
    </section>

    <div v-loading="loading">
      <el-alert
        v-if="loadError && !loading"
        type="error"
        :closable="false"
        show-icon
        :title="loadError"
        class="kb-alert"
      />

      <el-empty
        v-else-if="!loading && articles.length === 0"
        description="没有找到符合条件的文章，换个关键词试试"
      />

      <div v-else class="kb-grid">
        <ContentCard
          v-for="article in articles"
          :key="article.id"
          :to="`/knowledge/${article.id}`"
          :cover="article.coverUrl || ''"
          :title="article.title"
          :summary="article.summary"
          :category="article.categoryName"
          :meta-right="(article.publishedAt || '').slice(0, 10)"
          :left="article.authorName"
          :right="
            sortBy === 'hot' && article.shareCount
              ? `阅读 ${article.viewCount} · 分享 ${article.shareCount}`
              : `阅读 ${article.viewCount}`
          "
        />
      </div>
    </div>

    <div v-if="!loading && total > size" class="kb-pagination">
      <el-pagination
        :current-page="page"
        :page-size="size"
        :total="total"
        layout="prev, pager, next"
        background
        @current-change="handlePageChange"
      />
    </div>
  </div>
</template>

<style scoped>
.kb-page {
  max-width: var(--sp-container);
  margin: 0 auto;
  padding: 18px 24px 44px;
}

.kb-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  padding: 0 0 16px;
  border-bottom: 1px solid var(--sp-border);
}

.kb-header__text {
  min-width: 0;
}

.kb-header h1 {
  margin: 0 0 4px;
  font-family: var(--sp-font-serif);
  font-size: 22px;
  letter-spacing: 0.2px;
  color: var(--sp-text-strong);
}

.kb-header p {
  margin: 0;
  font-size: 13px;
  line-height: 1.6;
  color: var(--sp-text-muted);
}

.kb-search {
  width: 100%;
  max-width: 400px;
  flex-shrink: 0;
}

.kb-filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px 16px;
  margin: 14px 0 18px;
}

.kb-filters__tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.kb-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 13px;
  border: 1px solid var(--sp-border-strong);
  border-radius: var(--sp-radius-sm);
  background: var(--sp-surface);
  font-size: 13px;
  color: var(--sp-text);
  cursor: pointer;
  transition: all var(--sp-transition);
}

.kb-chip:hover {
  border-color: var(--sp-primary);
  color: var(--sp-primary-dark);
}

.kb-chip__dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--cat, var(--sp-primary));
}

.kb-chip--active {
  background: var(--sp-text-strong);
  border-color: var(--sp-text-strong);
  color: #faf8f4;
  font-weight: 500;
}

.kb-chip--active:hover {
  background: var(--sp-primary);
  border-color: var(--sp-primary);
  color: #fff;
}

.kb-result-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 12.5px;
  color: var(--sp-text-muted);
}

.kb-result-bar strong {
  color: var(--sp-text-strong);
  font-family: var(--sp-font-mono);
}

.kb-reset-btn {
  padding: 0;
  border: none;
  background: transparent;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--sp-primary-dark);
  cursor: pointer;
  text-decoration: underline;
  text-underline-offset: 3px;
}

.kb-result-bar__left {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.kb-sort {
  margin-left: auto;
  display: inline-flex;
  padding: 2px;
  border-radius: var(--sp-radius-sm);
  background: var(--sp-bg-warm);
  border: 1px solid var(--sp-border);
}

.kb-sort__btn {
  padding: 4px 11px;
  border: none;
  border-radius: 3px;
  background: transparent;
  font-size: 12px;
  color: var(--sp-text-muted);
  cursor: pointer;
  transition: background var(--sp-transition), color var(--sp-transition);
}

.kb-sort__btn--active {
  background: var(--sp-surface);
  color: var(--sp-primary-dark);
  font-weight: 600;
  box-shadow: 0 1px 2px rgba(20, 30, 28, 0.08);
}

@media (max-width: 860px) {
  .kb-header {
    flex-direction: column;
    align-items: flex-start;
  }

  .kb-search {
    max-width: 100%;
  }
}

.kb-alert {
  margin-bottom: 12px;
}

.kb-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

@media (max-width: 1180px) {
  .kb-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 820px) {
  .kb-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 540px) {
  .kb-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

/* 卡片本体（封面比例、学科色标签、hover 手感）统一由 ContentCard 提供，
   这里只保留网格与分页；样式细化请改 components/content/ContentCard.vue */

.kb-pagination {
  display: flex;
  justify-content: center;
  margin-top: var(--sp-gap-lg);
}
</style>
