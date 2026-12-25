<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  listNotifications,
  markAllNotificationsRead,
  markNotificationRead,
} from '@/api/notification'
import { useNotificationStore } from '@/stores/notification'

const router = useRouter()
const notificationStore = useNotificationStore()

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const onlyUnread = ref(false)

const detailVisible = ref(false)
const activeItem = ref(null)

const typeMeta = {
  REVIEW_RESULT: { label: '审核结果', type: 'success' },
  COMMENT_REPLY: { label: '评论回复', type: 'primary' },
  EVENT_NOTICE: { label: '活动通知', type: 'warning' },
  SYSTEM: { label: '系统消息', type: 'info' },
}

const unreadCount = computed(() => rows.value.filter((n) => !n.read).length)

/** 根据关联类型与跳转路径推导更直观的目标文案 */
function resolveTargetMeta(item) {
  if (!item?.linkPath) return null
  const path = item.linkPath
  if (path.startsWith('/knowledge/')) {
    return { badge: '关联科普文章', actionText: '前往目标文章 →' }
  }
  if (path.startsWith('/works/')) {
    return { badge: '关联创意作品', actionText: '前往目标作品 →' }
  }
  if (path.startsWith('/creator/works')) {
    return { badge: '关联我的作品', actionText: '前往创作者中心 →' }
  }
  if (path.startsWith('/events/')) {
    return { badge: '关联主题活动', actionText: '前往目标活动 →' }
  }
  if (path.startsWith('/contributions')) {
    return { badge: '关联知识贡献', actionText: '查看我的贡献 →' }
  }
  const typeMap = {
    ARTICLE: { badge: '关联科普文章', actionText: '前往目标文章 →' },
    WORK: { badge: '关联创意作品', actionText: '前往目标作品 →' },
    EVENT: { badge: '关联主题活动', actionText: '前往目标活动 →' },
    CONTRIBUTION: { badge: '关联知识贡献', actionText: '查看知识贡献 →' },
  }
  return typeMap[item.relatedType] || { badge: '关联页面', actionText: '前往对应页面 →' }
}

const activeTargetMeta = computed(() => resolveTargetMeta(activeItem.value))

async function fetchRows() {
  loading.value = true
  try {
    const data = await listNotifications({
      page: page.value,
      size: size.value,
      onlyUnread: onlyUnread.value,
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

async function handleRead(item) {
  if (!item || item.read) return
  try {
    await markNotificationRead(item.id)
    item.read = true
    notificationStore.consumeOne()
  } catch {
    // 错误已提示
  }
}

async function openDetail(item) {
  activeItem.value = item
  detailVisible.value = true
  await handleRead(item)
}

function handleJumpToTarget() {
  const path = activeItem.value?.linkPath
  if (!path) return
  detailVisible.value = false
  router.push(path)
}

async function handleReadAll() {
  try {
    await markAllNotificationsRead()
    ElMessage.success('已全部标记为已读')
    notificationStore.reset()
    fetchRows()
  } catch {
    // 错误已提示
  }
}

function handleFilterChange() {
  page.value = 1
  fetchRows()
}

onMounted(fetchRows)
</script>

<template>
  <div class="notify-page">
    <header class="notify-head">
      <div>
        <h1>站内消息</h1>
        <p>
          审核结果、评论回复与活动通知都会送到这里。点击消息可弹出窗口查看完整内容，并在窗口内跳转至对应文章、作品或活动页面。
        </p>
      </div>
      <div class="notify-head__actions">
        <el-tag v-if="unreadCount > 0" type="danger" effect="plain">
          本页未读 {{ unreadCount }}
        </el-tag>
        <el-button size="small" @click="handleReadAll">全部已读</el-button>
        <el-button size="small" @click="fetchRows">刷新</el-button>
      </div>
    </header>

    <div class="notify-toolbar">
      <el-radio-group v-model="onlyUnread" @change="handleFilterChange">
        <el-radio-button :value="false">全部</el-radio-button>
        <el-radio-button :value="true">仅未读</el-radio-button>
      </el-radio-group>
      <span class="notify-toolbar__hint">共 {{ total }} 条</span>
    </div>

    <div v-loading="loading">
      <el-empty
        v-if="!loading && rows.length === 0"
        :description="onlyUnread ? '没有未读消息' : '还没有收到任何消息'"
      />

      <ul v-else class="notify-list">
        <li
          v-for="item in rows"
          :key="item.id"
          class="notify-item"
          :class="{ 'notify-item--unread': !item.read }"
          @click="openDetail(item)"
        >
          <span class="notify-item__dot" :class="{ 'notify-item__dot--on': !item.read }" />

          <div class="notify-item__main">
            <div class="notify-item__head">
              <el-tag size="small" :type="typeMeta[item.type]?.type || 'info'" effect="plain">
                {{ item.typeLabel || typeMeta[item.type]?.label || '消息' }}
              </el-tag>
              <strong>{{ item.title }}</strong>
              <span class="notify-item__time">{{ item.createdAt }}</span>
            </div>
            <p class="notify-item__content">{{ item.content }}</p>
            <div class="notify-item__actions">
              <el-button
                link
                type="primary"
                size="small"
                @click.stop="openDetail(item)"
              >
                查看详情
              </el-button>
              <el-button v-if="!item.read" link size="small" @click.stop="handleRead(item)">
                标记已读
              </el-button>
              <span v-else class="notify-item__read">已读</span>
            </div>
          </div>
        </li>
      </ul>
    </div>

    <div v-if="!loading && total > size" class="notify-pagination">
      <el-pagination
        :current-page="page"
        :page-size="size"
        :total="total"
        layout="prev, pager, next"
        background
        @current-change="(p) => { page = p; fetchRows() }"
      />
    </div>

    <!-- 消息详情悬浮窗口 -->
    <el-dialog
      v-model="detailVisible"
      title="消息详情"
      width="min(560px, 92vw)"
      align-center
      destroy-on-close
    >
      <div v-if="activeItem" class="notify-modal">
        <div class="notify-modal__meta">
          <el-tag
            size="small"
            :type="typeMeta[activeItem.type]?.type || 'info'"
            effect="plain"
          >
            {{ activeItem.typeLabel || typeMeta[activeItem.type]?.label || '消息' }}
          </el-tag>
          <span v-if="activeTargetMeta" class="notify-modal__target-tag">
            {{ activeTargetMeta.badge }}
          </span>
          <span class="notify-modal__time">{{ activeItem.createdAt }}</span>
        </div>

        <h3 class="notify-modal__title">{{ activeItem.title }}</h3>

        <div class="notify-modal__body">
          {{ activeItem.content }}
        </div>
      </div>

      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
        <el-button
          v-if="activeItem?.linkPath && activeTargetMeta"
          type="primary"
          @click="handleJumpToTarget"
        >
          {{ activeTargetMeta.actionText }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.notify-page {
  max-width: var(--sp-container-reading);
  margin: 0 auto;
  padding: var(--sp-gap-lg) 20px var(--sp-gap-xl);
}

.notify-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 16px;
}

.notify-head h1 {
  margin: 0 0 6px;
  font-size: 22px;
  color: var(--sp-text-strong);
}

.notify-head p {
  margin: 0;
  max-width: 580px;
  font-size: 12px;
  line-height: 1.8;
  color: var(--sp-text-muted);
}

.notify-head__actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.notify-toolbar {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 14px;
}

.notify-toolbar__hint {
  font-size: 12px;
  color: var(--sp-text-muted);
}

.notify-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.notify-item {
  display: flex;
  gap: 10px;
  padding: 14px 16px;
  border: 1px solid var(--sp-border);
  border-radius: 12px;
  background: var(--sp-surface);
  cursor: pointer;
  transition: border-color 0.18s ease, box-shadow 0.18s ease, background 0.18s ease;
}

.notify-item--unread {
  border-color: var(--sp-primary-a40);
  background: var(--sp-primary-softer);
}

.notify-item:hover {
  border-color: var(--sp-primary-a40);
  box-shadow: 0 6px 18px var(--sp-primary-a08);
}

.notify-item__dot {
  flex-shrink: 0;
  width: 8px;
  height: 8px;
  margin-top: 7px;
  border-radius: 50%;
  background: transparent;
}

.notify-item__dot--on {
  background: var(--sp-primary);
}

.notify-item__main {
  flex: 1;
  min-width: 0;
}

.notify-item__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.notify-item__head strong {
  font-size: 14px;
  color: var(--sp-text-strong);
}

.notify-item__time {
  margin-left: auto;
  font-size: 11px;
  font-family: var(--sp-font-mono);
  color: var(--sp-text-faint);
}

.notify-item__content {
  margin: 8px 0 6px;
  font-size: 13px;
  line-height: 1.8;
  color: var(--sp-text);
  white-space: pre-wrap;
  word-break: break-word;
}

.notify-item__actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.notify-item__read {
  font-size: 11px;
  color: var(--sp-text-faint);
}

.notify-pagination {
  display: flex;
  justify-content: center;
  margin-top: 20px;
}

/* ---------- 消息详情悬浮窗 ---------- */

.notify-modal__meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.notify-modal__target-tag {
  padding: 2px 8px;
  border-radius: 4px;
  background: var(--sp-bg-warm);
  color: var(--sp-text-muted);
  font-size: 11.5px;
}

.notify-modal__time {
  margin-left: auto;
  font-size: 12px;
  font-family: var(--sp-font-mono);
  color: var(--sp-text-faint);
}

.notify-modal__title {
  margin: 14px 0 12px;
  font-size: 18px;
  line-height: 1.45;
  color: var(--sp-text-strong);
}

.notify-modal__body {
  padding: 14px 16px;
  border-left: 3px solid var(--sp-primary);
  border-radius: 0 var(--sp-radius-sm) var(--sp-radius-sm) 0;
  background: #faf8f3;
  font-size: 14px;
  line-height: 1.85;
  color: var(--sp-text);
  white-space: pre-wrap;
  word-break: break-word;
}

@media (max-width: 768px) {
  .notify-page {
    padding: var(--sp-gap) 16px var(--sp-gap-lg);
  }
}
</style>
