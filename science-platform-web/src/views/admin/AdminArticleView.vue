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
  updateArticle,
} from '@/api/article'
import { listCategories } from '@/api/category'
import { STATUS_META } from '@/constants/dict'
import ArticleVersionDrawer from '@/components/ArticleVersionDrawer.vue'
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
const versionArticle = ref(null)

async function openVersions(row) {
  versionArticle.value = null
  try {
    versionArticle.value = await getAdminArticle(row.id)
    versionsVisible.value = true
  } catch {
    // 错误已提示
  }
}

async function handleVersionRestored(updated) {
  versionArticle.value = updated
  await fetchRows()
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

    <ArticleVersionDrawer
      v-model="versionsVisible"
      :article="versionArticle"
      can-restore
      show-title-in-drawer
      empty-text="这篇文章还没有历史版本快照（首次采纳纠错或回滚后会自动留档）"
      @restored="handleVersionRestored"
    />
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
</style>
