<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { STATUS_META } from '@/constants/dict'
import {
  approveWork,
  getReviewWork,
  listReviewWorks,
  offlineWork,
  rejectWork,
  republishWork,
} from '@/api/work'
import MarkdownRenderer from '@/components/MarkdownRenderer.vue'

const loading = ref(false)
const rows = ref([])
const total = ref(0)

const filters = reactive({
  page: 1,
  size: 10,
  status: 'PENDING',
})

const statusOptions = [
  { value: 'PENDING', label: '待审核' },
  { value: 'PUBLISHED', label: '已发布' },
  { value: 'REJECTED', label: '已驳回' },
  { value: 'OFFLINE', label: '已下架' },
  { value: 'ALL', label: '全部状态' },
]

const statusMeta = STATUS_META

const selectedId = ref(null)
const detailLoading = ref(false)
const current = ref(null)
const comment = ref('')
const acting = ref(false)

async function selectRow(row) {
  if (!row) {
    selectedId.value = null
    current.value = null
    return
  }
  selectedId.value = row.id
  detailLoading.value = true
  current.value = null
  comment.value = ''
  try {
    current.value = await getReviewWork(row.id)
  } catch {
    current.value = null
  } finally {
    detailLoading.value = false
  }
}

async function fetchRows() {
  loading.value = true
  try {
    const data = await listReviewWorks({
      page: filters.page,
      size: filters.size,
      status: filters.status || undefined,
    })
    rows.value = data.records || []
    total.value = data.total || 0
    if (rows.value.length > 0) {
      const keep = rows.value.find((r) => r.id === selectedId.value)
      await selectRow(keep || rows.value[0])
    } else {
      selectedId.value = null
      current.value = null
    }
  } catch {
    rows.value = []
    total.value = 0
    selectedId.value = null
    current.value = null
  } finally {
    loading.value = false
  }
}

async function handleApprove() {
  if (!current.value) return
  acting.value = true
  try {
    await approveWork(current.value.id, comment.value.trim())
    ElMessage.success('已通过审核')
    await fetchRows()
  } catch {
    // 错误已提示
  } finally {
    acting.value = false
  }
}

async function handleReject() {
  if (!current.value) return
  if (!comment.value.trim()) {
    ElMessage.warning('驳回时必须填写审核意见')
    return
  }
  acting.value = true
  try {
    await rejectWork(current.value.id, comment.value.trim())
    ElMessage.success('已驳回')
    await fetchRows()
  } catch {
    // 错误已提示
  } finally {
    acting.value = false
  }
}

async function handleOffline() {
  if (!current.value) return
  acting.value = true
  try {
    await offlineWork(current.value.id, comment.value.trim())
    ElMessage.success('已下架')
    await fetchRows()
  } catch {
    // 错误已提示
  } finally {
    acting.value = false
  }
}

async function handleRepublish() {
  if (!current.value) return
  acting.value = true
  try {
    await republishWork(current.value.id, comment.value.trim())
    ElMessage.success('作品已重新上架')
    await fetchRows()
  } catch {
    // 错误已提示
  } finally {
    acting.value = false
  }
}

function handleFilterChange() {
  filters.page = 1
  fetchRows()
}

onMounted(fetchRows)
</script>

<template>
  <div class="review-page">
    <header class="review-head">
      <div>
        <h1>作品审核</h1>
        <p>
          审核通过后作品才会出现在前台。驳回必须填写意见，作者会在「创作者中心」看到并据此修改。
          只有<strong>待审核</strong>状态的作品可以通过或驳回；已发布作品支持直接下架，已下架作品支持重新上架。
        </p>
      </div>
      <el-tag effect="plain" type="warning">评审工作台</el-tag>
    </header>

    <div class="review-toolbar">
      <el-select v-model="filters.status" placeholder="全部状态" style="width: 150px" @change="handleFilterChange">
        <el-option v-for="opt in statusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
      </el-select>
      <span class="review-toolbar__hint">共 {{ total }} 件</span>
      <el-button size="small" :loading="loading" @click="fetchRows">刷新</el-button>
    </div>

    <div class="rw-body">
      <!-- 左侧作品队列 -->
      <aside class="rw-list" v-loading="loading">
        <el-empty
          v-if="!loading && rows.length === 0"
          description="当前筛选下没有作品"
          :image-size="68"
        />

        <button
          v-for="row in rows"
          :key="row.id"
          type="button"
          class="rw-item"
          :class="{ 'rw-item--active': selectedId === row.id }"
          @click="selectRow(row)"
        >
          <div class="rw-item__top">
            <el-tag size="small" effect="plain">{{ row.categoryName || '未分类' }}</el-tag>
            <el-tag size="small" :type="statusMeta[row.status]?.type || 'info'">
              {{ statusMeta[row.status]?.text || row.status }}
            </el-tag>
          </div>
          <h3 class="rw-item__title">{{ row.title }}</h3>
          <div class="rw-item__meta">
            <span>{{ row.creatorName }} · {{ row.knowledgeCategoryName || '未关联学科' }}</span>
            <span>{{ (row.createdAt || '').slice(0, 16) }}</span>
          </div>
        </button>

        <div v-if="total > filters.size" class="review-pagination">
          <el-pagination
            :current-page="filters.page"
            :page-size="filters.size"
            :total="total"
            layout="prev, pager, next"
            small
            background
            @current-change="(p) => { filters.page = p; fetchRows() }"
          />
        </div>
      </aside>

      <!-- 右侧固定审阅详情与操作面板 -->
      <section class="rw-detail" v-loading="detailLoading">
        <el-empty
          v-if="!detailLoading && !current"
          description="在左侧选择一件作品进行审阅"
          :image-size="80"
          class="rw-detail__empty"
        />

        <template v-else-if="current">
          <h2 class="review-detail__title">{{ current.title }}</h2>
          <div class="review-detail__meta">
            <el-tag size="small" :type="statusMeta[current.status]?.type || 'info'">
              {{ statusMeta[current.status]?.text || current.status }}
            </el-tag>
            <span>创作者：{{ current.creatorName }}</span>
            <span>分类：{{ current.categoryName || '未分类' }}</span>
            <span>所属学科：{{ current.knowledgeCategoryName || '未关联' }}</span>
          </div>

          <p v-if="current.description" class="review-detail__desc">{{ current.description }}</p>

          <div v-if="current.coverUrl" class="review-detail__cover">
            <img :src="current.coverUrl" :alt="current.title" />
          </div>

          <section class="review-detail__section">
            <h3>作品正文</h3>
            <div class="review-detail__content">
              <MarkdownRenderer :content="current.content || ''" />
            </div>
          </section>

          <section class="review-detail__section">
            <h3>同学科的科普文章</h3>
            <el-empty
              v-if="!current.articles?.length"
              description="该作品未归属学科，或该学科下还没有已发布文章"
              :image-size="56"
            />
            <ul v-else class="review-detail__articles">
              <li v-for="article in current.articles" :key="article.id">
                <RouterLink :to="`/knowledge/${article.id}`" target="_blank">
                  {{ article.title }}
                </RouterLink>
                <span class="review-detail__article-cat">{{ article.categoryName }}</span>
              </li>
            </ul>
          </section>

          <section class="review-detail__section">
            <h3>审核意见</h3>
            <el-input
              v-model="comment"
              type="textarea"
              :rows="3"
              maxlength="1000"
              show-word-limit
              placeholder="通过或重新上架可不填；驳回必须填写具体原因，作者会看到"
            />
            <p v-if="current.reviewComment" class="review-detail__history">
              上一条审核意见：{{ current.reviewComment }}
            </p>
          </section>

          <div
            v-if="current.status === 'PENDING' || current.status === 'PUBLISHED' || current.status === 'OFFLINE'"
            class="rw-detail__actions"
          >
            <template v-if="current.status === 'PENDING'">
              <el-button type="danger" plain :loading="acting" @click="handleReject">驳回</el-button>
              <el-button type="success" :loading="acting" @click="handleApprove">通过审核</el-button>
            </template>
            <el-button
              v-else-if="current.status === 'PUBLISHED'"
              type="warning"
              :loading="acting"
              @click="handleOffline"
            >
              下架作品
            </el-button>
            <el-button
              v-else-if="current.status === 'OFFLINE'"
              type="success"
              :loading="acting"
              @click="handleRepublish"
            >
              重新上架
            </el-button>
          </div>
        </template>
      </section>
    </div>
  </div>
</template>

<style scoped>
.review-page {
  max-width: var(--sp-container-wide);
  margin: 0 auto;
  padding: 4px 0 var(--sp-gap-lg);
}

.review-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 16px;
}

.review-head h1 {
  margin: 0 0 6px;
  font-size: 22px;
  color: var(--sp-text-strong);
}

.review-head p {
  margin: 0;
  max-width: 720px;
  font-size: 12px;
  line-height: 1.8;
  color: var(--sp-text-muted);
}

.review-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
}

.review-toolbar__hint {
  font-size: 12px;
  color: var(--sp-text-muted);
}

.review-pagination {
  display: flex;
  justify-content: center;
  margin-top: 8px;
}

.review-detail__title {
  margin: 0 0 10px;
  font-size: 20px;
  line-height: 1.45;
  color: var(--sp-text-strong);
}

.review-detail__meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  font-size: 12px;
  color: var(--sp-text-muted);
}

.review-detail__desc {
  margin: 12px 0 0;
  padding: 10px 14px;
  border-left: 3px solid var(--sp-primary);
  background: var(--sp-primary-softer);
  border-radius: 0 var(--sp-radius-sm) var(--sp-radius-sm) 0;
  font-size: 13px;
  line-height: 1.7;
  color: var(--sp-text);
}

.review-detail__cover {
  margin-top: 14px;
  border-radius: var(--sp-radius);
  overflow: hidden;
  border: 1px solid var(--sp-border);
  max-height: 320px;
}

.review-detail__cover img {
  width: 100%;
  max-height: 320px;
  object-fit: cover;
  display: block;
}

.review-detail__section {
  margin-top: 16px;
}

.review-detail__section h3 {
  margin: 0 0 8px;
  font-size: 13.5px;
  color: var(--sp-text-strong);
}

.review-detail__content {
  padding: 12px 14px;
  border: 1px solid var(--sp-border);
  border-radius: var(--sp-radius-sm);
  background: #fcfdff;
  max-height: 340px;
  overflow-y: auto;
}

.review-detail__articles {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.review-detail__articles li {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 6px 10px;
  border-radius: var(--sp-radius-sm);
  background: var(--sp-bg);
  font-size: 13px;
}

.review-detail__articles a {
  color: var(--sp-primary-dark);
  text-decoration: none;
}

.review-detail__articles a:hover {
  text-decoration: underline;
}

.review-detail__article-cat {
  font-size: 11.5px;
  color: var(--sp-text-faint);
}

.review-detail__history {
  margin: 8px 0 0;
  font-size: 12px;
  color: var(--sp-text-muted);
}
</style>
