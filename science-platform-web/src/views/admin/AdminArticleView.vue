<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createArticle,
  deleteArticle,
  getAdminArticle,
  listAdminArticles,
  offlineArticle,
  publishArticle,
  restoreArticleVersion,
  updateArticle,
} from '@/api/article'
import { getArticleVersion, listArticleVersions } from '@/api/contribution'
import { listCategories } from '@/api/category'
import { STATUS_META } from '@/constants/dict'
import { diffLines, summarizeDiff } from '@/utils/diff'
import ImageUploader from '@/components/ImageUploader.vue'
import MarkdownEditor from '@/components/MarkdownEditor.vue'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const categories = ref([])

const filters = reactive({
  page: 1,
  size: 10,
  status: '',
  keyword: '',
})

const statusOptions = [
  { value: '', label: '全部状态' },
  { value: 'DRAFT', label: '草稿' },
  { value: 'PUBLISHED', label: '已发布' },
  { value: 'OFFLINE', label: '已下架' },
]

const statusMeta = STATUS_META

// ---------------- 表单 ----------------

const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitting = ref(false)
const formRef = ref(null)
const editingId = ref(null)

const form = reactive({
  title: '',
  summary: '',
  content: '',
  coverUrl: '',
  categoryId: null,
})

const rules = {
  title: [
    { required: true, message: '请输入标题', trigger: 'blur' },
    { max: 150, message: '标题不能超过 150 个字符', trigger: 'blur' },
  ],
  content: [{ required: true, message: '请输入正文', trigger: 'blur' }],
  summary: [{ max: 500, message: '摘要不能超过 500 个字符', trigger: 'blur' }],
}

const dialogTitle = computed(() => (dialogMode.value === 'create' ? '新建文章' : '编辑文章'))

/** 在后台直接预览前台文章页（新标签打开，不打断当前编辑流） */
function openPreview(row) {
  window.open(`/knowledge/${row.id}`, '_blank', 'noopener')
}

async function fetchRows() {
  loading.value = true
  try {
    const data = await listAdminArticles({
      page: filters.page,
      size: filters.size,
      status: filters.status || undefined,
      keyword: filters.keyword || undefined,
    })
    rows.value = data.records || []
    total.value = data.total || 0
  } catch {
    rows.value = []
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

function resetForm() {
  form.title = ''
  form.summary = ''
  form.content = ''
  form.coverUrl = ''
  form.categoryId = null
  editingId.value = null
}

function openCreate() {
  dialogMode.value = 'create'
  resetForm()
  dialogVisible.value = true
}

async function openEdit(row) {
  dialogMode.value = 'edit'
  resetForm()
  try {
    const detail = await getAdminArticle(row.id)
    editingId.value = detail.id
    form.title = detail.title
    form.summary = detail.summary || ''
    form.content = detail.content
    form.coverUrl = detail.coverUrl || ''
    form.categoryId = detail.categoryId
    dialogVisible.value = true
  } catch {
    // 错误已提示
  }
}

async function handleSubmit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    const payload = {
      title: form.title.trim(),
      summary: form.summary.trim(),
      content: form.content,
      coverUrl: form.coverUrl.trim(),
      categoryId: form.categoryId,
    }
    if (dialogMode.value === 'create') {
      await createArticle(payload)
      ElMessage.success('已保存为草稿，可在列表中发布')
    } else {
      await updateArticle(editingId.value, payload)
      ElMessage.success('文章已更新')
    }
    dialogVisible.value = false
    fetchRows()
  } catch {
    // 错误已提示
  } finally {
    submitting.value = false
  }
}

async function handlePublish(row) {
  try {
    await publishArticle(row.id)
    ElMessage.success('文章已发布')
    fetchRows()
  } catch {
    // 错误已提示
  }
}

async function handleOffline(row) {
  try {
    await ElMessageBox.confirm(`确定下架《${row.title}》吗？下架后前台立即不可见。`, '下架文章', {
      confirmButtonText: '下架',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  try {
    await offlineArticle(row.id)
    ElMessage.success('文章已下架')
    fetchRows()
  } catch {
    // 错误已提示
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(
      `确定删除《${row.title}》吗？删除后列表与前台都不再显示，历史数据仍保留在库中。`,
      '删除文章',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  try {
    await deleteArticle(row.id)
    ElMessage.success('文章已删除')
    fetchRows()
  } catch {
    // 错误已提示
  }
}

function handleSearch() {
  filters.page = 1
  fetchRows()
}

function handleReset() {
  filters.status = ''
  filters.keyword = ''
  filters.page = 1
  fetchRows()
}

function handlePageChange(p) {
  filters.page = p
  fetchRows()
}

// ---------------- 历史版本与一键回滚 ----------------

const versionsVisible = ref(false)
const versionsLoading = ref(false)
const versionArticle = ref(null)
const versions = ref([])
const versionDetailVisible = ref(false)
const versionDetailLoading = ref(false)
const versionDetailMode = ref('snapshot')
const selectedVersion = ref(null)
const versionDetailCache = reactive({})
const restoringVersion = ref(false)

const snapshotParagraphs = computed(() => {
  const raw = selectedVersion.value?.contentSnapshot || ''
  return raw.split(/\n+/).filter((line) => line.trim().length > 0)
})

const versionDiffRows = computed(() => {
  if (!selectedVersion.value || !versionArticle.value) return []
  return diffLines(selectedVersion.value.contentSnapshot || '', versionArticle.value.content || '')
})

const versionDiffSummary = computed(() => summarizeDiff(versionDiffRows.value))

const versionTitleChanged = computed(() => {
  if (!selectedVersion.value || !versionArticle.value) return false
  return Boolean(
    selectedVersion.value.titleSnapshot &&
      selectedVersion.value.titleSnapshot !== versionArticle.value.title,
  )
})

async function openVersions(row) {
  versionsVisible.value = true
  versionsLoading.value = true
  versionArticle.value = null
  versions.value = []
  selectedVersion.value = null
  versionDetailVisible.value = false
  Object.keys(versionDetailCache).forEach((k) => delete versionDetailCache[k])
  try {
    const [detail, list] = await Promise.all([
      getAdminArticle(row.id),
      listArticleVersions(row.id),
    ])
    versionArticle.value = detail
    versions.value = list || []
  } catch {
    versions.value = []
  } finally {
    versionsLoading.value = false
  }
}

async function openVersionDetail(version, mode = 'snapshot') {
  if (!versionArticle.value) return
  versionDetailMode.value = mode
  versionDetailVisible.value = true
  const cacheKey = `${versionArticle.value.id}:${version.versionNo}`
  if (versionDetailCache[cacheKey]) {
    selectedVersion.value = versionDetailCache[cacheKey]
    return
  }
  selectedVersion.value = null
  versionDetailLoading.value = true
  try {
    const detail = await getArticleVersion(versionArticle.value.id, version.versionNo)
    versionDetailCache[cacheKey] = detail
    selectedVersion.value = detail
  } catch {
    versionDetailVisible.value = false
  } finally {
    versionDetailLoading.value = false
  }
}

async function handleRestoreVersion(version) {
  if (!version || !versionArticle.value) return
  let reason = ''
  try {
    const res = await ElMessageBox.prompt(
      `确认将文章《${versionArticle.value.title}》恢复为第 ${version.versionNo} 版快照吗？当前第 ${versionArticle.value.versionNo} 版会自动归档保留，版本号将递增。`,
      `恢复至第 ${version.versionNo} 版`,
      {
        confirmButtonText: '确认恢复',
        cancelButtonText: '取消',
        inputPlaceholder: '可选：填写回滚原因（将写入版本记录与审计日志）',
        inputValidator: (val) => (!val || val.length <= 300 ? true : '回滚原因不能超过 300 字'),
      },
    )
    reason = (res.value || '').trim()
  } catch {
    return
  }

  restoringVersion.value = true
  try {
    const updated = await restoreArticleVersion(versionArticle.value.id, version.versionNo, reason)
    versionArticle.value = updated
    versionDetailVisible.value = false
    Object.keys(versionDetailCache).forEach((k) => delete versionDetailCache[k])
    versions.value = (await listArticleVersions(updated.id)) || []
    await fetchRows()
    ElMessage.success(`已恢复至第 ${version.versionNo} 版内容（当前已升级为第 ${updated.versionNo} 版）`)
  } catch {
    // 错误已提示
  } finally {
    restoringVersion.value = false
  }
}

onMounted(() => {
  fetchCategories()
  fetchRows()
})
</script>

<template>
  <div class="admin-page">
    <header class="sp-page-head">
      <div class="sp-page-head__text">
        <h1>文章管理</h1>
        <p>新建的文章先保存为草稿，发布后才对前台可见。删除为逻辑删除，历史数据仍保留。</p>
      </div>
      <el-button type="primary" @click="openCreate">新建文章</el-button>
    </header>

    <div class="admin-toolbar">
      <el-select v-model="filters.status" placeholder="状态" style="width: 140px" @change="handleSearch">
        <el-option v-for="opt in statusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
      </el-select>
      <el-input
        v-model="filters.keyword"
        placeholder="搜索标题或摘要"
        clearable
        style="width: 260px"
        @keyup.enter="handleSearch"
      />
      <el-button @click="handleSearch">查询</el-button>
      <el-button @click="handleReset">重置</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" border stripe style="width: 100%">
      <el-table-column prop="id" label="ID" width="64" />
      <el-table-column label="标题" min-width="280" show-overflow-tooltip>
        <template #default="{ row }">
          <!-- 标题做成链接：直接打开前台文章页，省得复制标题再去搜 -->
          <el-link type="primary" :underline="false" @click="openPreview(row)">
            {{ row.title }}
          </el-link>
        </template>
      </el-table-column>
      <el-table-column prop="categoryName" label="分类" width="110">
        <template #default="{ row }">{{ row.categoryName || '未分类' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="96">
        <template #default="{ row }">
          <el-tag size="small" :type="statusMeta[row.status]?.type || 'info'">
            {{ statusMeta[row.status]?.text || row.status }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="versionNo" label="版本" width="72" />
      <el-table-column prop="authorName" label="发布者" width="110" />
      <el-table-column label="发布时间" width="170">
        <template #default="{ row }">{{ row.publishedAt || '—' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="260" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="primary" @click="openVersions(row)">版本</el-button>
          <el-button
            v-if="row.status !== 'PUBLISHED'"
            link
            type="success"
            @click="handlePublish(row)"
          >
            发布
          </el-button>
          <el-button v-else link type="warning" @click="handleOffline(row)">下架</el-button>
          <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="admin-pagination">
      <el-pagination
        :current-page="filters.page"
        :page-size="filters.size"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, prev, pager, next"
        background
        @current-change="handlePageChange"
      />
    </div>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="min(820px, 94vw)" top="4vh" :close-on-click-modal="false" destroy-on-close>
      <div class="editor-dialog-body">
        <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
          <el-form-item label="标题" prop="title">
            <el-input v-model="form.title" maxlength="150" show-word-limit />
          </el-form-item>
          <el-form-item label="分类" prop="categoryId">
            <el-select v-model="form.categoryId" placeholder="选择文章分类" clearable style="width: 100%">
              <el-option
                v-for="category in categories"
                :key="category.id"
                :label="category.name"
                :value="category.id"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="摘要" prop="summary">
            <el-input
              v-model="form.summary"
              type="textarea"
              :rows="2"
              maxlength="500"
              show-word-limit
              placeholder="列表页展示，建议 60–120 字"
            />
          </el-form-item>
          <el-form-item label="封面" prop="coverUrl">
            <ImageUploader
              v-model="form.coverUrl"
              scene="cover"
              placeholder="上传封面图片或填写地址，例如 /images/articles/article-01-galaxy-ngc3147.jpg"
            />
          </el-form-item>
          <el-form-item label="正文" prop="content">
            <MarkdownEditor
              v-model="form.content"
              scene="content"
              :rows="12"
              placeholder="支持 Markdown 标题、列表、引用与插图，也兼容纯文本分段"
            />
          </el-form-item>
        </el-form>
      </div>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">保存</el-button>
      </template>
    </el-dialog>

    <!-- 历史版本抽屉 -->
    <el-drawer
      v-model="versionsVisible"
      :title="versionArticle ? `版本历史 · ${versionArticle.title}` : '版本历史'"
      size="520px"
    >
      <div v-loading="versionsLoading">
        <el-empty
          v-if="!versionsLoading && versions.length === 0"
          description="这篇文章还没有历史版本快照（首次采纳纠错或回滚后会自动留档）"
          :image-size="80"
        />

        <el-timeline v-else>
          <el-timeline-item
            v-for="version in versions"
            :key="version.id"
            :timestamp="version.createdAt"
            placement="top"
          >
            <div class="version-item">
              <strong>第 {{ version.versionNo }} 版</strong>
              <p>{{ version.changeNote || '内容更新' }}</p>
              <span class="version-item__meta">
                操作人：{{ version.operatorName || '—' }}
                <template v-if="version.sourceContributionId">
                  · 来源建议 #{{ version.sourceContributionId }}
                </template>
              </span>
              <div class="version-item__actions">
                <el-button link type="primary" size="small" @click="openVersionDetail(version, 'snapshot')">
                  查看该版正文
                </el-button>
                <el-button link type="primary" size="small" @click="openVersionDetail(version, 'diff')">
                  对比当前版
                </el-button>
                <el-button
                  link
                  type="warning"
                  size="small"
                  :loading="restoringVersion"
                  @click="handleRestoreVersion(version)"
                >
                  恢复到此版本
                </el-button>
              </div>
            </div>
          </el-timeline-item>
        </el-timeline>

        <p v-if="versionArticle" class="version-note">
          当前文章为第 {{ versionArticle.versionNo }} 版（最新版）。恢复任意历史版本前会自动将当前版本归档，不丢失任何历史记录。
        </p>
      </div>
    </el-drawer>

    <!-- 历史版本快照与差异对比弹窗 -->
    <el-dialog
      v-model="versionDetailVisible"
      :title="selectedVersion ? `第 ${selectedVersion.versionNo} 版快照` : '历史版本详情'"
      width="min(860px, 94vw)"
      top="5vh"
      destroy-on-close
    >
      <div v-loading="versionDetailLoading" class="version-dialog">
        <template v-if="selectedVersion">
          <div class="version-dialog__bar">
            <div class="version-dialog__meta">
              <span>操作人：{{ selectedVersion.operatorName || '—' }}</span>
              <span>{{ selectedVersion.createdAt }}</span>
              <span v-if="selectedVersion.sourceContributionId">
                来源建议 #{{ selectedVersion.sourceContributionId }}
              </span>
            </div>
            <el-radio-group v-model="versionDetailMode" size="small">
              <el-radio-button value="snapshot">快照原文</el-radio-button>
              <el-radio-button value="diff">
                与当前第 {{ versionArticle?.versionNo }} 版对比
              </el-radio-button>
            </el-radio-group>
          </div>

          <p v-if="selectedVersion.changeNote" class="version-dialog__note">
            变更说明：{{ selectedVersion.changeNote }}
          </p>

          <div v-if="versionDetailMode === 'snapshot'" class="version-snapshot">
            <h3 class="version-snapshot__title">
              {{ selectedVersion.titleSnapshot || versionArticle?.title }}
            </h3>
            <p v-if="selectedVersion.summarySnapshot" class="version-snapshot__summary">
              {{ selectedVersion.summarySnapshot }}
            </p>
            <div class="version-snapshot__body">
              <p v-for="(para, idx) in snapshotParagraphs" :key="idx">{{ para }}</p>
            </div>
          </div>

          <div v-else class="version-diff">
            <div v-if="versionTitleChanged" class="version-diff__title-change">
              <div class="diff-line diff-line--remove">
                <span class="diff-line__prefix">-</span>
                <span class="diff-line__text">标题（第 {{ selectedVersion.versionNo }} 版）：{{ selectedVersion.titleSnapshot }}</span>
              </div>
              <div class="diff-line diff-line--add">
                <span class="diff-line__prefix">+</span>
                <span class="diff-line__text">标题（当前第 {{ versionArticle?.versionNo }} 版）：{{ versionArticle?.title }}</span>
              </div>
            </div>

            <div class="version-diff__summary">
              <span>
                对比基准：第 {{ selectedVersion.versionNo }} 版 → 当前第 {{ versionArticle?.versionNo }} 版
              </span>
              <span class="version-diff__badges">
                <span class="diff-badge diff-badge--add">+{{ versionDiffSummary.added }} 行</span>
                <span class="diff-badge diff-badge--remove">-{{ versionDiffSummary.removed }} 行</span>
              </span>
            </div>

            <el-alert
              v-if="versionDiffSummary.added === 0 && versionDiffSummary.removed === 0"
              type="info"
              :closable="false"
              show-icon
              title="该版本正文与当前正式版完全一致"
              class="version-diff__same-tip"
            />

            <div class="diff-box">
              <div
                v-for="(row, idx) in versionDiffRows"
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
          </div>
        </template>
      </div>

      <template #footer>
        <el-button @click="versionDetailVisible = false">关闭</el-button>
        <el-button
          v-if="selectedVersion"
          type="warning"
          :loading="restoringVersion"
          @click="handleRestoreVersion(selectedVersion)"
        >
          恢复到此版本
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.admin-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 14px;
}

.admin-pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.editor-dialog-body {
  max-height: 70vh;
  overflow-y: auto;
  padding-right: 6px;
}

.version-item strong {
  font-size: 14px;
  color: var(--sp-text-strong);
}

.version-item p {
  margin: 4px 0;
  font-size: 13px;
  color: var(--sp-text);
}

.version-item__meta {
  display: block;
  font-size: 12px;
  color: var(--sp-text-faint);
}

.version-item__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 6px;
}

.version-note {
  margin: 18px 0 0;
  padding-top: 14px;
  border-top: 1px dashed var(--sp-border);
  font-size: 12px;
  line-height: 1.7;
  color: var(--sp-text-faint);
}

.version-dialog {
  min-height: 160px;
}

.version-dialog__bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--sp-border);
}

.version-dialog__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  font-size: 12px;
  color: var(--sp-text-muted);
}

.version-dialog__note {
  margin: 12px 0;
  padding: 8px 12px;
  border-radius: var(--sp-radius-sm);
  background: var(--sp-primary-softer);
  font-size: 12.5px;
  color: var(--sp-text);
}

.version-snapshot {
  max-height: 60vh;
  overflow-y: auto;
  padding-right: 4px;
}

.version-snapshot__title {
  margin: 12px 0 8px;
  font-size: 18px;
  color: var(--sp-text-strong);
}

.version-snapshot__summary {
  margin: 0 0 14px;
  padding: 10px 14px;
  border-left: 3px solid var(--sp-primary);
  background: var(--sp-bg);
  font-size: 13px;
  line-height: 1.7;
  color: var(--sp-text-muted);
}

.version-snapshot__body p {
  margin: 0 0 12px;
  font-size: 14px;
  line-height: 1.85;
  color: var(--sp-text);
  white-space: pre-wrap;
  word-break: break-word;
}

.version-diff__title-change {
  margin-top: 12px;
  border: 1px solid var(--sp-border);
  border-radius: var(--sp-radius-sm);
  overflow: hidden;
}

.version-diff__summary {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin: 12px 0 10px;
  font-size: 12px;
  color: var(--sp-text-muted);
}

.version-diff__badges {
  display: inline-flex;
  gap: 8px;
}

.diff-badge {
  padding: 2px 8px;
  border-radius: 10px;
  font-size: 11.5px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.diff-badge--add {
  background: #e6f7ed;
  color: #137333;
}

.diff-badge--remove {
  background: #fdecea;
  color: #c5221f;
}

.version-diff__same-tip {
  margin-bottom: 10px;
}

.diff-box {
  max-height: 56vh;
  overflow-y: auto;
  border: 1px solid var(--sp-border);
  border-radius: var(--sp-radius-sm);
  background: #fff;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12.5px;
  line-height: 1.65;
}

.diff-line {
  display: flex;
  align-items: flex-start;
  padding: 2px 10px;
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
  width: 34px;
  text-align: right;
  padding-right: 8px;
  color: var(--sp-text-faint);
  user-select: none;
  font-variant-numeric: tabular-nums;
}

.diff-line__prefix {
  flex-shrink: 0;
  width: 16px;
  font-weight: 700;
  user-select: none;
}

.diff-line__text {
  flex: 1;
  min-width: 0;
  white-space: pre-wrap;
  word-break: break-word;
}
</style>
