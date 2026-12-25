<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { listWorks } from '@/api/work'
import { listCategories } from '@/api/category'
import ContentCard from '@/components/content/ContentCard.vue'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const loadError = ref('')
const works = ref([])
const categories = ref([])
const total = ref(0)

const keyword = ref(typeof route.query.keyword === 'string' ? route.query.keyword : '')
const searchInput = ref(keyword.value)
const activeCategoryId = ref(route.query.categoryId ? Number(route.query.categoryId) : null)
/** 学科筛选：从作品详情页的学科标签跳进来时带上 */
const activeKnowledgeId = ref(
  route.query.knowledgeCategoryId ? Number(route.query.knowledgeCategoryId) : null,
)
/** 作者筛选：从作品详情页的「查看全部」跳进来时带上 */
const activeCreatorId = ref(route.query.creatorId ? Number(route.query.creatorId) : null)
const sortBy = ref(route.query.sortBy === 'hot' ? 'hot' : 'latest')
const page = ref(route.query.page ? Number(route.query.page) : 1)
const size = ref(9)

const activeCategoryName = computed(() => {
  if (!activeCategoryId.value) return '全部'
  return categories.value.find((c) => c.id === activeCategoryId.value)?.name || '全部'
})

/** 学科名与作者名不在分类接口里，从当前结果里回读，避免多一次请求 */
const activeKnowledgeName = computed(
  () =>
    works.value.find((item) => item.knowledgeCategoryId === activeKnowledgeId.value)
      ?.knowledgeCategoryName || '该学科',
)

const activeCreatorName = computed(
  () => works.value.find((item) => item.creatorId === activeCreatorId.value)?.creatorName || '该作者',
)

const hasExtraFilter = computed(() => Boolean(activeKnowledgeId.value || activeCreatorId.value))

async function fetchWorks() {
  loading.value = true
  loadError.value = ''
  try {
    const data = await listWorks({
      page: page.value,
      size: size.value,
      categoryId: activeCategoryId.value || undefined,
      knowledgeCategoryId: activeKnowledgeId.value || undefined,
      creatorId: activeCreatorId.value || undefined,
      keyword: keyword.value || undefined,
      sortBy: sortBy.value,
    })
    works.value = data.records || []
    total.value = data.total || 0
  } catch (error) {
    loadError.value = error?.response?.data?.message || '加载失败，请稍后重试'
    works.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

async function fetchCategories() {
  try {
    categories.value = await listCategories({ type: 'WORK' })
  } catch {
    categories.value = []
  }
}

function syncQuery() {
  const query = {}
  if (keyword.value) query.keyword = keyword.value
  if (activeCategoryId.value) query.categoryId = String(activeCategoryId.value)
  if (activeKnowledgeId.value) query.knowledgeCategoryId = String(activeKnowledgeId.value)
  if (activeCreatorId.value) query.creatorId = String(activeCreatorId.value)
  if (sortBy.value !== 'latest') query.sortBy = sortBy.value
  if (page.value > 1) query.page = String(page.value)
  router.replace({ path: '/works', query })
}

function selectSort(next) {
  if (sortBy.value === next) return
  sortBy.value = next
  page.value = 1
  syncQuery()
  fetchWorks()
}

/** 清掉学科/作者筛选，回到作品广场的全部作品 */
function clearExtraFilters() {
  activeKnowledgeId.value = null
  activeCreatorId.value = null
  page.value = 1
  syncQuery()
  fetchWorks()
}

function applyFilters() {
  keyword.value = searchInput.value.trim()
  page.value = 1
  syncQuery()
  fetchWorks()
}

function selectCategory(id) {
  activeCategoryId.value = activeCategoryId.value === id ? null : id
  page.value = 1
  syncQuery()
  fetchWorks()
}

function handlePageChange(p) {
  page.value = p
  syncQuery()
  fetchWorks()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

watch(
  () => route.query,
  () => {
    const q = route.query
    const nextKeyword = typeof q.keyword === 'string' ? q.keyword : ''
    const nextCategory = q.categoryId ? Number(q.categoryId) : null
    const nextKnowledge = q.knowledgeCategoryId ? Number(q.knowledgeCategoryId) : null
    const nextCreator = q.creatorId ? Number(q.creatorId) : null
    const nextSort = q.sortBy === 'hot' ? 'hot' : 'latest'
    const nextPage = q.page ? Number(q.page) : 1
    if (
      nextKeyword !== keyword.value ||
      nextCategory !== activeCategoryId.value ||
      nextKnowledge !== activeKnowledgeId.value ||
      nextCreator !== activeCreatorId.value ||
      nextSort !== sortBy.value ||
      nextPage !== page.value
    ) {
      keyword.value = nextKeyword
      searchInput.value = nextKeyword
      activeCategoryId.value = nextCategory
      activeKnowledgeId.value = nextKnowledge
      activeCreatorId.value = nextCreator
      sortBy.value = nextSort
      page.value = nextPage
      fetchWorks()
    }
  },
)

onMounted(() => {
  fetchCategories()
  fetchWorks()
})
</script>

<template>
  <div class="works-page">
    <header class="works-header">
      <div class="works-header__text">
        <h1>创意作品</h1>
        <p>创作者把科普知识做成图文、海报、漫画与科普故事；作品按学科分类与知识库文章双向联动。</p>
      </div>
      <div class="works-header__right">
        <el-input
          v-model="searchInput"
          placeholder="搜索作品标题或简介"
          clearable
          class="works-header__search"
          @keyup.enter="applyFilters"
        >
          <template #append>
            <el-button type="primary" @click="applyFilters">检索</el-button>
          </template>
        </el-input>
        <RouterLink to="/creator/works" class="works-header__cta">
          <el-button type="primary">去创作</el-button>
        </RouterLink>
      </div>
    </header>

    <section class="works-filters">
      <div class="works-filters__tabs" role="tablist" aria-label="按作品形态筛选">
        <button
          type="button"
          class="works-chip"
          :class="{ 'works-chip--active': activeCategoryId === null }"
          @click="selectCategory(null)"
        >
          全部形态
        </button>
        <button
          v-for="category in categories"
          :key="category.id"
          type="button"
          class="works-chip"
          :class="{ 'works-chip--active': activeCategoryId === category.id }"
          @click="selectCategory(category.id)"
        >
          {{ category.name }}
        </button>
      </div>

      <div class="works-result-bar">
        <span>
          共 <strong>{{ total }}</strong> 件作品<template v-if="activeCategoryName !== '全部'">
            · {{ activeCategoryName }}</template
          >
        </span>
        <div v-if="hasExtraFilter" class="works-result-bar__filters">
          <span v-if="activeKnowledgeId" class="works-filter-chip">
            学科：{{ activeKnowledgeName }}
          </span>
          <span v-if="activeCreatorId" class="works-filter-chip">作者：{{ activeCreatorName }}</span>
          <button type="button" class="works-reset-btn" @click="clearExtraFilters">清空筛选</button>
        </div>

        <div class="works-sort" role="group" aria-label="排序方式">
          <button
            type="button"
            class="works-sort__btn"
            :class="{ 'works-sort__btn--active': sortBy === 'latest' }"
            @click="selectSort('latest')"
          >
            最新发布
          </button>
          <button
            type="button"
            class="works-sort__btn"
            :class="{ 'works-sort__btn--active': sortBy === 'hot' }"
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
      />

      <el-empty
        v-else-if="!loading && works.length === 0"
        description="还没有符合条件的作品"
      />

      <div v-else class="works-grid">
        <ContentCard
          v-for="work in works"
          :key="work.id"
          :to="`/works/${work.id}`"
          :cover="work.coverUrl || ''"
          :title="work.title"
          :summary="work.description"
          :tag="work.categoryName || '未分类'"
          :category="work.knowledgeCategoryName"
          :left="work.creatorName"
          :right="
            sortBy === 'hot' && work.shareCount
              ? `浏览 ${work.viewCount} · 分享 ${work.shareCount}`
              : `浏览 ${work.viewCount}`
          "
        />
      </div>
    </div>

    <div v-if="!loading && total > size" class="works-pagination">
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
.works-page {
  max-width: var(--sp-container);
  margin: 0 auto;
  padding: 18px 24px 44px;
}

.works-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  padding: 0 0 16px;
  border-bottom: 1px solid var(--sp-border);
}

.works-header__text {
  min-width: 0;
}

.works-header__text h1 {
  margin: 0 0 4px;
  font-size: 22px;
  color: var(--sp-text-strong);
}

.works-header__text p {
  margin: 0;
  font-size: 13px;
  line-height: 1.65;
  color: var(--sp-text-muted);
}

.works-header__right {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.works-header__search {
  width: 280px;
}

.works-header__cta {
  text-decoration: none;
  flex-shrink: 0;
}

.works-filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px 16px;
  margin: 14px 0 18px;
}

.works-filters__tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.works-chip {
  padding: 5px 13px;
  border: 1px solid var(--sp-border-strong);
  border-radius: var(--sp-radius-sm);
  background: var(--sp-surface);
  font-size: 13px;
  color: var(--sp-text);
  cursor: pointer;
  transition: all var(--sp-transition);
}

.works-chip:hover {
  border-color: var(--sp-primary);
  color: var(--sp-primary-dark);
}

.works-chip--active {
  background: var(--sp-text-strong);
  border-color: var(--sp-text-strong);
  color: #faf8f4;
  font-weight: 500;
}

.works-chip--active:hover {
  background: var(--sp-primary);
  border-color: var(--sp-primary);
  color: #fff;
}

.works-result-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  font-size: 12.5px;
  color: var(--sp-text-muted);
}

.works-result-bar strong {
  color: var(--sp-text-strong);
  font-family: var(--sp-font-mono);
}

.works-result-bar__filters {
  display: flex;
  align-items: center;
  gap: 8px;
}

.works-filter-chip {
  padding: 2px 9px;
  border-radius: 3px;
  background: var(--sp-primary-soft);
  color: var(--sp-primary-dark);
  font-size: 11.5px;
  font-weight: 500;
}

.works-reset-btn {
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

.works-sort {
  margin-left: auto;
  display: inline-flex;
  padding: 2px;
  border-radius: var(--sp-radius-sm);
  background: var(--sp-bg-warm);
  border: 1px solid var(--sp-border);
}

.works-sort__btn {
  padding: 4px 11px;
  border: none;
  border-radius: 3px;
  background: transparent;
  font-size: 12px;
  color: var(--sp-text-muted);
  cursor: pointer;
  transition: background var(--sp-transition), color var(--sp-transition);
}

.works-sort__btn--active {
  background: var(--sp-surface);
  color: var(--sp-primary-dark);
  font-weight: 600;
  box-shadow: 0 1px 2px rgba(20, 30, 28, 0.08);
}

.works-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

@media (max-width: 1180px) {
  .works-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 860px) {
  .works-header {
    flex-direction: column;
    align-items: flex-start;
  }

  .works-header__right {
    width: 100%;
  }

  .works-header__search {
    flex: 1;
    width: auto;
  }

  .works-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 540px) {
  .works-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

/* 卡片本体统一由 ContentCard 提供，这里只保留网格与分页 */

.works-pagination {
  display: flex;
  justify-content: center;
  margin-top: 28px;
}
</style>
