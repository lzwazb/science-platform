<script setup>
import { onMounted, reactive, ref } from 'vue'
import { listOperationLogs } from '@/api/admin'

const loading = ref(false)
const rows = ref([])
const total = ref(0)

const filters = reactive({
  page: 1,
  size: 20,
  module: '',
  keyword: '',
})

const moduleOptions = [
  { value: '', label: '全部模块' },
  { value: 'CONTRIBUTION', label: '知识贡献' },
  { value: 'ARTICLE', label: '科普文章' },
  { value: 'WORK', label: '创意作品' },
  { value: 'EVENT', label: '主题活动' },
  { value: 'COMMENT', label: '社区评论' },
  { value: 'FEEDBACK', label: '内容反馈' },
  { value: 'USER', label: '用户与角色' },
  { value: 'ANNOUNCEMENT', label: '系统公告' },
  { value: 'SYSTEM', label: '系统设置' },
]

const moduleLabels = {
  CONTRIBUTION: '知识贡献',
  ARTICLE: '科普文章',
  WORK: '创意作品',
  EVENT: '主题活动',
  COMMENT: '社区评论',
  FEEDBACK: '内容反馈',
  USER: '用户与角色',
  ANNOUNCEMENT: '系统公告',
  SYSTEM: '系统设置',
}

const actionLabels = {
  ARTICLE_CREATE: { text: '新建文章', type: 'primary' },
  ARTICLE_UPDATE: { text: '更新文章', type: 'info' },
  ARTICLE_PUBLISH: { text: '发布文章', type: 'success' },
  ARTICLE_OFFLINE: { text: '下架文章', type: 'warning' },
  ARTICLE_VERSION_RESTORE: { text: '版本回滚', type: 'warning' },
  ARTICLE_DELETE: { text: '删除文章', type: 'danger' },
  CONTRIBUTION_APPROVE: { text: '采纳贡献', type: 'success' },
  CONTRIBUTION_REJECT: { text: '驳回贡献', type: 'danger' },
  WORK_APPROVE: { text: '作品通过', type: 'success' },
  WORK_REJECT: { text: '作品驳回', type: 'danger' },
  WORK_OFFLINE: { text: '作品下架', type: 'warning' },
  WORK_REPUBLISH: { text: '作品上架', type: 'success' },
  EVENT_CREATE: { text: '新建活动', type: 'primary' },
  EVENT_UPDATE: { text: '更新活动', type: 'info' },
  EVENT_PUBLISH: { text: '发布活动', type: 'success' },
  EVENT_CLOSE: { text: '结束活动', type: 'warning' },
  EVENT_DELETE: { text: '删除活动', type: 'danger' },
  EVENT_AWARD_CONFIRM: { text: '确认获奖', type: 'success' },
  EVENT_AWARD_REVOKE: { text: '撤销获奖', type: 'warning' },
  COMMENT_HIDE: { text: '隐藏评论', type: 'warning' },
  COMMENT_RESTORE: { text: '恢复评论', type: 'success' },
  COMMENT_DELETE: { text: '删除评论', type: 'danger' },
  FEEDBACK_HANDLE: { text: '处理反馈', type: 'primary' },
  ANNOUNCEMENT_CREATE: { text: '新建公告', type: 'primary' },
  ANNOUNCEMENT_UPDATE: { text: '更新公告', type: 'info' },
  ANNOUNCEMENT_PUBLISH: { text: '发布公告', type: 'success' },
  ANNOUNCEMENT_OFFLINE: { text: '下架公告', type: 'warning' },
  ANNOUNCEMENT_DELETE: { text: '删除公告', type: 'danger' },
  SITE_SETTINGS_UPDATE: { text: '更新设置', type: 'primary' },
  USER_ROLE_UPDATE: { text: '调整角色', type: 'warning' },
  USER_DISABLE: { text: '禁用账号', type: 'danger' },
  USER_ENABLE: { text: '启用账号', type: 'success' },
  USER_STATUS_DISABLED: { text: '禁用账号', type: 'danger' },
  USER_STATUS_ACTIVE: { text: '启用账号', type: 'success' },
  USER_RESET_PASSWORD: { text: '重置密码', type: 'warning' },
}

function actionMeta(action) {
  return actionLabels[action] || { text: action || '—', type: 'info' }
}

function moduleName(row) {
  const key = row.module || row.targetType
  return moduleLabels[key] || key || '—'
}

function targetText(row) {
  const label = moduleLabels[row.targetType] || row.targetType || '系统'
  return row.targetId ? `${label} #${row.targetId}` : label
}

async function fetchRows() {
  loading.value = true
  try {
    const data = await listOperationLogs({
      page: filters.page,
      size: filters.size,
      module: filters.module || undefined,
      keyword: filters.keyword.trim() || undefined,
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

function handleSearch() {
  filters.page = 1
  fetchRows()
}

function handleReset() {
  filters.module = ''
  filters.keyword = ''
  filters.page = 1
  fetchRows()
}

function handlePageChange(p) {
  filters.page = p
  fetchRows()
}

onMounted(fetchRows)
</script>

<template>
  <div class="admin-page">
    <header class="sp-page-head">
      <div class="sp-page-head__text">
        <h1>操作审计日志</h1>
        <p>记录审核通过/驳回、内容下架、获奖确认、角色变更与系统配置等关键管理操作，支持全链路追溯。</p>
      </div>
      <el-button size="small" :loading="loading" @click="fetchRows">刷新</el-button>
    </header>

    <div class="admin-toolbar">
      <el-select v-model="filters.module" placeholder="全部模块" style="width: 150px" @change="handleSearch">
        <el-option v-for="opt in moduleOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
      </el-select>
      <el-input
        v-model="filters.keyword"
        placeholder="搜索操作人、动作详情或目标类型"
        clearable
        style="width: 260px"
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      />
      <el-button type="primary" plain @click="handleSearch">查询</el-button>
      <el-button @click="handleReset">重置</el-button>
      <span class="admin-toolbar__hint">共 {{ total }} 条</span>
    </div>

    <el-table v-loading="loading" :data="rows" border stripe style="width: 100%">
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column label="操作人" width="150" show-overflow-tooltip>
        <template #default="{ row }">
          <span class="log-operator">{{ row.operatorNickname || row.operatorUsername || '系统' }}</span>
          <span v-if="row.operatorUsername" class="log-username">@{{ row.operatorUsername }}</span>
        </template>
      </el-table-column>
      <el-table-column label="模块 / 动作" width="210">
        <template #default="{ row }">
          <el-tag size="small" effect="plain" type="info" class="log-tag">
            {{ moduleName(row) }}
          </el-tag>
          <el-tag size="small" :type="actionMeta(row.action).type" class="log-tag">
            {{ actionMeta(row.action).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="目标对象" width="140" show-overflow-tooltip>
        <template #default="{ row }">{{ targetText(row) }}</template>
      </el-table-column>
      <el-table-column prop="detail" label="操作详情" min-width="260" show-overflow-tooltip>
        <template #default="{ row }">{{ row.detail || '—' }}</template>
      </el-table-column>
      <el-table-column label="操作时间" width="170">
        <template #default="{ row }">{{ row.createdAt || '—' }}</template>
      </el-table-column>
    </el-table>

    <div class="admin-pagination">
      <el-pagination
        :current-page="filters.page"
        :page-size="filters.size"
        :total="total"
        layout="total, prev, pager, next"
        background
        @current-change="handlePageChange"
      />
    </div>
  </div>
</template>

<style scoped>
.admin-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
}

.admin-toolbar__hint {
  font-size: 12px;
  color: var(--sp-text-muted);
}

.admin-pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.log-operator {
  font-weight: 500;
  color: var(--sp-text-strong);
}

.log-username {
  margin-left: 4px;
  font-size: 11.5px;
  color: var(--sp-text-faint);
}

.log-tag {
  margin-right: 6px;
}
</style>
