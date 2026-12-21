<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { STATUS_META } from '@/constants/dict'
import {
  approveContribution,
  getReviewContribution,
  listReviewContributions,
  rejectContribution,
} from '@/api/contribution'
import { diffLines, summarizeDiff } from '@/utils/diff'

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
  { value: 'APPROVED', label: '已通过' },
  { value: 'REJECTED', label: '已驳回' },
  { value: '', label: '全部' },
]

const statusMeta = STATUS_META

const typeLabels = {
  SUPPLEMENT: '补充',
  CORRECTION: '纠错',
  MODIFICATION: '修改建议',
}

const selectedId = ref(null)
const detailLoading = ref(false)
const current = ref(null)
const compareMode = ref('diff') // 'diff' | 'split'
const comment = ref('')
const finalContent = ref('')
const acting = ref(false)

const canOperate = computed(() => current.value?.status === 'PENDING')

const diffRows = computed(() => {
  if (!current.value) return []
  return diffLines(current.value.articleContent || '', current.value.suggestedContent || '')
})

const diffSummary = computed(() => summarizeDiff(diffRows.value))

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
  finalContent.value = ''
  try {
    const detail = await getReviewContribution(row.id)
    current.value = detail
    // 默认把原文放进「最终正文」编辑框，评审员在此基础上合并建议
    finalContent.value = detail.articleContent || ''
  } catch {
    current.value = null
  } finally {
    detailLoading.value = false
  }
}

async function fetchRows() {
  loading.value = true
  try {
    const data = await listReviewContributions({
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

/** 一键把建议内容填入最终正文（覆盖式），随后可手工微调 */
function applySuggestionAsContent() {
  if (!current.value) return
  finalContent.value = current.value.suggestedContent
  ElMessage.info('已用建议内容替换正文，请按需再调整')
}

async function handleApprove() {
  if (!current.value) return
  if (!comment.value.trim()) {
    ElMessage.warning('通过时必须填写审核意见')
    return
  }
  if (!finalContent.value.trim()) {
    ElMessage.warning('最终正文不能为空')
    return
  }
  acting.value = true
  try {
    await approveContribution(current.value.id, {
      comment: comment.value.trim(),
      finalContent: finalContent.value,
    })
    ElMessage.success('已通过，文章已更新并生成历史版本')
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
    await rejectContribution(current.value.id, comment.value.trim())
    ElMessage.success('已驳回，提交者会收到通知')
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
        <h1>知识贡献审核</h1>
        <p>
          审核通过会在<strong>同一事务</strong>内完成：保存文章历史版本 → 更新正文与版本号 → 修改建议状态 → 记录操作日志 → 通知提交者。
          任一步失败整体回滚。
        </p>
      </div>
      <el-tag effect="plain" type="warning">核心流程</el-tag>
    </header>

    <div class="review-toolbar">
      <el-select v-model="filters.status" style="width: 150px" @change="handleFilterChange">
        <el-option v-for="opt in statusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
      </el-select>
      <span class="review-toolbar__hint">共 {{ total }} 条</span>
      <el-button size="small" :loading="loading" @click="fetchRows">刷新</el-button>
    </div>

    <div class="rw-body">
      <!-- 左侧审核队列 -->
      <aside class="rw-list" v-loading="loading">
        <el-empty
          v-if="!loading && rows.length === 0"
          description="当前筛选下没有知识贡献"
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
            <el-tag size="small" effect="plain">
              {{ typeLabels[row.contributionType] || row.contributionType }}
            </el-tag>
            <el-tag size="small" :type="statusMeta[row.status]?.type || 'info'">
              {{ statusMeta[row.status]?.text || row.status }}
            </el-tag>
          </div>
          <h3 class="rw-item__title">{{ row.articleTitle }}</h3>
          <p class="rw-item__reason">{{ row.reason }}</p>
          <div class="rw-item__meta">
            <span>{{ row.submitterName }}</span>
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
          description="在左侧选择一条知识贡献进行审阅"
          :image-size="80"
          class="rw-detail__empty"
        />

        <template v-else-if="current">
          <div class="review-meta">
            <el-tag size="small" :type="statusMeta[current.status]?.type || 'info'">
              {{ statusMeta[current.status]?.text || current.status }}
            </el-tag>
            <el-tag size="small" effect="plain">
              {{ typeLabels[current.contributionType] || current.contributionType }}
            </el-tag>
            <span>提交人：{{ current.submitterName }}</span>
            <span>文章当前第 {{ current.articleVersionNo }} 版</span>
          </div>

          <h2 class="review-title">{{ current.articleTitle }}</h2>

          <div class="review-compare-bar">
            <el-radio-group v-model="compareMode" size="small">
              <el-radio-button value="diff">按行 Diff 对比</el-radio-button>
              <el-radio-button value="split">左右原文对照</el-radio-button>
            </el-radio-group>
            <div v-if="compareMode === 'diff'" class="diff-badges">
              <span class="diff-badge diff-badge--add">+{{ diffSummary.added }} 行</span>
              <span class="diff-badge diff-badge--remove">-{{ diffSummary.removed }} 行</span>
            </div>
          </div>

          <!-- 按行 Diff（纯文本安全渲染，无 v-html） -->
          <div v-if="compareMode === 'diff'" class="diff-box">
            <div
              v-for="(row, idx) in diffRows"
              :key="idx"
              class="diff-line"
              :class="`diff-line--${row.type}`"
            >
              <span class="diff-line__no">{{ row.oldLine ?? '' }}</span>
              <span class="diff-line__no">{{ row.newLine ?? '' }}</span>
              <span class="diff-line__prefix">{{
                row.type === 'add' ? '+' : row.type === 'remove' ? '-' : ' '
              }}</span>
              <span class="diff-line__text">{{ row.text || ' ' }}</span>
            </div>
          </div>

          <!-- 左右对照 -->
          <div v-else class="review-compare">
            <section class="review-pane">
              <h3>文章当前正文</h3>
              <div class="review-pane__body">{{ current.articleContent }}</div>
            </section>
            <section class="review-pane">
              <h3>提交者建议</h3>
              <div class="review-pane__body">{{ current.suggestedContent }}</div>
            </section>
          </div>

          <section class="review-block">
            <h3>提交理由</h3>
            <p>{{ current.reason }}</p>
          </section>

          <section class="review-block">
            <h3>参考来源</h3>
            <p class="review-source">{{ current.referenceSource }}</p>
          </section>

          <template v-if="canOperate">
            <section class="review-block">
              <h3>
                最终采用的正文
                <el-button link type="primary" size="small" @click="applySuggestionAsContent">
                  用建议内容替换
                </el-button>
              </h3>
              <el-input
                v-model="finalContent"
                type="textarea"
                :rows="8"
                placeholder="默认是文章当前正文；请把建议合并进来，形成最终要发布的完整正文"
              />
              <p class="review-hint">
                这段内容会替换文章正文，原正文会自动存为历史版本，提交者也会收到通知。
              </p>
            </section>

            <section class="review-block">
              <h3>审核意见</h3>
              <el-input
                v-model="comment"
                type="textarea"
                :rows="3"
                maxlength="1000"
                show-word-limit
                placeholder="通过和驳回都必须填写具体原因，提交者会看到这段意见"
              />
            </section>

            <div class="rw-detail__actions">
              <el-button type="danger" plain :loading="acting" @click="handleReject">驳回</el-button>
              <el-button type="success" :loading="acting" @click="handleApprove">
                通过并更新文章
              </el-button>
            </div>
          </template>

          <section v-else class="review-block">
            <h3>处理结果</h3>
            <p v-if="current.reviewerName">审核人：{{ current.reviewerName }}</p>
            <p v-if="current.reviewedAt">处理时间：{{ current.reviewedAt }}</p>
            <p v-if="current.reviewComment" class="review-comment">{{ current.reviewComment }}</p>
          </section>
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

.rw-item__reason {
  margin: 0 0 6px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--sp-text-muted);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.review-pagination {
  display: flex;
  justify-content: center;
  margin-top: 8px;
}

.review-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  font-size: 12px;
  color: var(--sp-text-muted);
}

.review-title {
  margin: 10px 0 12px;
  font-size: 19px;
  line-height: 1.45;
  color: var(--sp-text-strong);
}

.review-compare-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
}

.diff-badges {
  display: inline-flex;
  gap: 6px;
}

.diff-badge {
  padding: 2px 8px;
  border-radius: 10px;
  font-size: 11.5px;
  font-weight: 600;
}

.diff-badge--add {
  background: #e6f7ed;
  color: #137333;
}

.diff-badge--remove {
  background: #fdecea;
  color: #c5221f;
}

.diff-box {
  max-height: 280px;
  overflow-y: auto;
  border: 1px solid var(--sp-border);
  border-radius: var(--sp-radius-sm);
  background: #fff;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12.5px;
  line-height: 1.6;
}

.diff-line {
  display: flex;
  align-items: flex-start;
  padding: 2px 8px;
  border-bottom: 1px solid rgba(227, 235, 245, 0.45);
}

.diff-line:last-child {
  border-bottom: none;
}

.diff-line--add {
  background: #ecf9f1;
  color: #135c2a;
}

.diff-line--remove {
  background: #fef0ef;
  color: #9e1c1a;
}

.diff-line__no {
  flex-shrink: 0;
  width: 30px;
  text-align: right;
  padding-right: 6px;
  color: var(--sp-text-faint);
  user-select: none;
}

.diff-line__prefix {
  flex-shrink: 0;
  width: 14px;
  font-weight: 700;
  user-select: none;
}

.diff-line__text {
  flex: 1;
  min-width: 0;
  white-space: pre-wrap;
  word-break: break-word;
}

.review-compare {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.review-pane {
  border: 1px solid var(--sp-border);
  border-radius: var(--sp-radius-sm);
  padding: 10px 12px;
  background: var(--sp-bg);
}

.review-pane h3 {
  margin: 0 0 8px;
  font-size: 12.5px;
  color: var(--sp-text-strong);
}

.review-pane__body {
  max-height: 240px;
  overflow-y: auto;
  font-size: 13px;
  line-height: 1.7;
  color: var(--sp-text);
  white-space: pre-wrap;
  word-break: break-word;
}

.review-block {
  margin-top: 14px;
}

.review-block h3 {
  margin: 0 0 6px;
  font-size: 13px;
  color: var(--sp-text-strong);
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.review-block p {
  margin: 0;
  font-size: 13px;
  line-height: 1.75;
  color: var(--sp-text);
  white-space: pre-wrap;
}

.review-source {
  padding: 8px 12px;
  border-radius: var(--sp-radius-sm);
  background: var(--sp-primary-softer);
}

.review-hint {
  margin-top: 6px !important;
  font-size: 12px !important;
  color: var(--sp-text-faint) !important;
}

.review-comment {
  margin-top: 6px !important;
  padding: 8px 12px;
  border-radius: var(--sp-radius-sm);
  background: var(--sp-bg);
}

@media (max-width: 720px) {
  .review-compare {
    grid-template-columns: 1fr;
  }
}
</style>
