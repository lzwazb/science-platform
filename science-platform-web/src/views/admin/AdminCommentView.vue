<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  batchDeleteAdminComments,
  batchHideAdminComments,
  deleteAdminComment,
  hideAdminComment,
  listAdminComments,
  restoreAdminComment,
} from '@/api/interaction'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const selectedRows = ref([])
const batchActing = ref(false)

const filters = reactive({
  page: 1,
  size: 10,
  targetType: '',
  status: '',
  keyword: '',
  authorKeyword: '',
})

const targetOptions = [
  { value: '', label: '全部目标' },
  { value: 'ARTICLE', label: '文章' },
  { value: 'WORK', label: '作品' },
]

const statusOptions = [
  { value: '', label: '全部状态' },
  { value: 'VISIBLE', label: '正常' },
  { value: 'HIDDEN', label: '已隐藏' },
  { value: 'DELETED', label: '已删除' },
]

const targetLabels = {
  ARTICLE: '文章',
  WORK: '作品',
}

const statusMeta = {
  VISIBLE: { text: '正常', type: 'success' },
  HIDDEN: { text: '已隐藏', type: 'warning' },
  DELETED: { text: '已删除', type: 'danger' },
}

/** 打开评论所在的内容（新标签，保留后台页面） */
function openTarget(row) {
  const path = row.targetType === 'WORK' ? `/works/${row.targetId}` : `/knowledge/${row.targetId}`
  window.open(path, '_blank', 'noopener')
}

async function fetchRows() {
  loading.value = true
  try {
    const data = await listAdminComments({
      page: filters.page,
      size: filters.size,
      targetType: filters.targetType || undefined,
      status: filters.status || undefined,
      keyword: filters.keyword.trim() || undefined,
      authorKeyword: filters.authorKeyword.trim() || undefined,
    })
    rows.value = data.records || []
    total.value = data.total || 0
    selectedRows.value = []
  } catch {
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function handleFilterChange() {
  filters.page = 1
  fetchRows()
}

function handleSelectionChange(list) {
  selectedRows.value = list || []
}

async function handleBatchHide() {
  const targetIds = selectedRows.value.filter((r) => r.status === 'VISIBLE').map((r) => r.id)
  if (targetIds.length === 0) {
    ElMessage.warning('所选评论中没有处于「正常」状态的记录')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定批量隐藏选中的 ${targetIds.length} 条正常评论吗？隐藏后前台不再展示，后续可恢复。`,
      '批量隐藏评论',
      { type: 'warning', confirmButtonText: '确认隐藏', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  batchActing.value = true
  try {
    const res = await batchHideAdminComments(targetIds)
    ElMessage.success(`已批量隐藏 ${res?.affected ?? targetIds.length} 条评论`)
    fetchRows()
  } catch {
    // 错误已提示
  } finally {
    batchActing.value = false
  }
}

async function handleBatchDelete() {
  const targetIds = selectedRows.value.filter((r) => r.status !== 'DELETED').map((r) => r.id)
  if (targetIds.length === 0) {
    ElMessage.warning('所选评论均已删除')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定批量删除选中的 ${targetIds.length} 条评论吗？删除为逻辑删除并通知作者，不可恢复。`,
      '批量删除评论',
      { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  batchActing.value = true
  try {
    const res = await batchDeleteAdminComments(targetIds)
    ElMessage.success(`已批量删除 ${res?.affected ?? targetIds.length} 条评论`)
    fetchRows()
  } catch {
    // 错误已提示
  } finally {
    batchActing.value = false
  }
}

async function handleHide(row) {
  try {
    await ElMessageBox.confirm(
      '确定隐藏这条评论吗？隐藏后前台将不再展示，后续可随时恢复显示。',
      '隐藏评论',
      { type: 'warning', confirmButtonText: '隐藏', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await hideAdminComment(row.id)
    ElMessage.success('评论已隐藏')
    fetchRows()
  } catch {
    // 错误已提示
  }
}

async function handleRestore(row) {
  try {
    await ElMessageBox.confirm(
      '确定恢复显示这条评论吗？恢复后前台评论区将重新展示该条评论。',
      '恢复显示',
      { type: 'info', confirmButtonText: '恢复显示', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await restoreAdminComment(row.id)
    ElMessage.success('评论已恢复显示')
    fetchRows()
  } catch {
    // 错误已提示
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(
      `确定删除这条评论吗？删除后楼层结构保留，评论内容不再对外可见。`,
      '删除评论',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await deleteAdminComment(row.id)
    ElMessage.success('评论已删除')
    fetchRows()
  } catch {
    // 错误已提示
  }
}

onMounted(fetchRows)
</script>

<template>
  <div class="admin-page">
    <header class="sp-page-head">
      <div class="sp-page-head__text">
        <h1>评论管理</h1>
        <p>跨内容查看全部评论，可按目标、状态与关键词检索；支持隐藏、恢复显示或逻辑删除，所有治理操作均会留痕可追溯。</p>
      </div>
      <el-button size="small" @click="fetchRows">刷新</el-button>
    </header>

    <div class="admin-toolbar">
      <el-select v-model="filters.targetType" style="width: 140px" @change="handleFilterChange">
        <el-option v-for="opt in targetOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
      </el-select>
      <el-select v-model="filters.status" style="width: 140px" @change="handleFilterChange">
        <el-option v-for="opt in statusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
      </el-select>
      <el-input
        v-model="filters.keyword"
        placeholder="搜索评论内容"
        clearable
        style="width: 200px"
        @keyup.enter="handleFilterChange"
        @clear="handleFilterChange"
      />
      <el-input
        v-model="filters.authorKeyword"
        placeholder="评论者昵称/账号"
        clearable
        style="width: 170px"
        @keyup.enter="handleFilterChange"
        @clear="handleFilterChange"
      />
      <el-button type="primary" plain @click="handleFilterChange">搜索</el-button>
      <div v-if="selectedRows.length" class="admin-toolbar__batch">
        <span class="admin-toolbar__hint">已选 {{ selectedRows.length }} 条</span>
        <el-button size="small" type="warning" plain :loading="batchActing" @click="handleBatchHide">
          批量隐藏
        </el-button>
        <el-button size="small" type="danger" plain :loading="batchActing" @click="handleBatchDelete">
          批量删除
        </el-button>
      </div>
      <span class="admin-toolbar__hint">共 {{ total }} 条</span>
    </div>

    <el-table
      v-loading="loading"
      :data="rows"
      border
      stripe
      style="width: 100%"
      @selection-change="handleSelectionChange"
    >
      <el-table-column type="selection" width="44" :selectable="(row) => row.status !== 'DELETED'" />
      <el-table-column prop="id" label="ID" width="64" />
      <el-table-column label="目标" min-width="200" show-overflow-tooltip>
        <template #default="{ row }">
          <el-tag size="small" effect="plain" class="comment-target__type">
            {{ targetLabels[row.targetType] || row.targetType }}
          </el-tag>
          <el-link type="primary" :underline="false" @click="openTarget(row)">
            {{ row.targetTitle }}
          </el-link>
        </template>
      </el-table-column>
      <el-table-column label="评论内容" min-width="280" show-overflow-tooltip>
        <template #default="{ row }">
          <el-tag v-if="row.parentId" size="small" type="info" effect="plain" class="comment-reply-tag">
            回复
          </el-tag>
          <span>{{ row.content }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="userName" label="评论者" width="120" show-overflow-tooltip />
      <el-table-column label="状态" width="96">
        <template #default="{ row }">
          <el-tag size="small" :type="statusMeta[row.status]?.type || 'info'">
            {{ statusMeta[row.status]?.text || row.status }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="评论时间" width="170">
        <template #default="{ row }">{{ row.createdAt }}</template>
      </el-table-column>
      <el-table-column label="操作" width="156" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'VISIBLE'"
            link
            type="warning"
            @click="handleHide(row)"
          >
            隐藏
          </el-button>
          <el-button
            v-else-if="row.status === 'HIDDEN'"
            link
            type="success"
            @click="handleRestore(row)"
          >
            恢复显示
          </el-button>
          <el-button
            v-if="row.status !== 'DELETED'"
            link
            type="danger"
            @click="handleDelete(row)"
          >
            删除
          </el-button>
          <span v-else class="comment-deleted-hint">已删除</span>
        </template>
      </el-table-column>
    </el-table>

    <div class="admin-pagination">
      <el-pagination
        :current-page="filters.page"
        :page-size="filters.size"
        :total="total"
        layout="total, prev, pager, next"
        background
        @current-change="(p) => { filters.page = p; fetchRows() }"
      />
    </div>
  </div>
</template>

<style scoped>
.admin-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin: 4px 0 16px;
}

.admin-toolbar__hint {
  margin-left: 6px;
  font-size: 12px;
  color: var(--sp-text-muted);
}

.admin-toolbar__batch {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding-left: 8px;
  border-left: 1px solid var(--sp-border);
}

.admin-pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.comment-target__type {
  margin-right: 6px;
}

.comment-reply-tag {
  margin-right: 6px;
}

.comment-deleted-hint {
  font-size: 12px;
  color: var(--sp-text-faint);
}
</style>
