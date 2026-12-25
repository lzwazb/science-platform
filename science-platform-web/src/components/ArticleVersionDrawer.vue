<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { restoreArticleVersion } from '@/api/article'
import { getArticleVersion, listArticleVersions } from '@/api/contribution'
import { diffLines, summarizeDiff } from '@/utils/diff'

/**
 * 文章历史版本抽屉 + 快照原文/按行 Diff 对比弹窗 + 管理员一键回滚。
 * 前台文章详情页与后台文章管理页共用，避免两处重复维护。
 */
const props = defineProps({
  modelValue: { type: Boolean, default: false },
  article: { type: Object, default: null },
  canRestore: { type: Boolean, default: false },
  showTitleInDrawer: { type: Boolean, default: false },
  emptyText: { type: String, default: '这篇文章还没有经过纠错更新' },
})

const emit = defineEmits(['update:modelValue', 'restored'])

const drawerVisible = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val),
})

const drawerTitle = computed(() =>
  props.showTitleInDrawer && props.article?.title
    ? `版本历史 · ${props.article.title}`
    : '版本历史',
)

const versionsLoading = ref(false)
const versions = ref([])
const loadedArticleId = ref(null)

const detailVisible = ref(false)
const detailLoading = ref(false)
const detailMode = ref('snapshot')
const selectedVersion = ref(null)
const detailCache = reactive({})
const restoring = ref(false)

const snapshotParagraphs = computed(() => {
  const text = selectedVersion.value?.contentSnapshot
  if (!text) return []
  return String(text)
    .replace(/\r\n/g, '\n')
    .split(/\n+/)
    .filter((p) => p.trim().length > 0)
})

const diffRows = computed(() => {
  if (!selectedVersion.value || !props.article) return []
  return diffLines(selectedVersion.value.contentSnapshot || '', props.article.content || '')
})

const diffSummary = computed(() => summarizeDiff(diffRows.value))

const titleChanged = computed(() => {
  if (!selectedVersion.value || !props.article) return false
  return Boolean(
    selectedVersion.value.titleSnapshot &&
      selectedVersion.value.titleSnapshot !== props.article.title,
  )
})

function clearCache() {
  Object.keys(detailCache).forEach((k) => delete detailCache[k])
}

async function loadVersions(force = false) {
  const id = props.article?.id
  if (!id) {
    versions.value = []
    return
  }
  if (!force && loadedArticleId.value === id && versions.value.length > 0) return
  versionsLoading.value = true
  try {
    versions.value = (await listArticleVersions(id)) || []
    loadedArticleId.value = id
  } catch {
    versions.value = []
  } finally {
    versionsLoading.value = false
  }
}

async function openVersionDetail(version, mode = 'snapshot') {
  const id = props.article?.id
  if (!id) return
  detailMode.value = mode
  detailVisible.value = true
  const cacheKey = `${id}:${version.versionNo}`
  if (detailCache[cacheKey]) {
    selectedVersion.value = detailCache[cacheKey]
    return
  }
  selectedVersion.value = null
  detailLoading.value = true
  try {
    const detail = await getArticleVersion(id, version.versionNo)
    detailCache[cacheKey] = detail
    selectedVersion.value = detail
  } catch {
    detailVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

async function handleRestore(version) {
  if (!version || !props.article) return
  let reason = ''
  try {
    const res = await ElMessageBox.prompt(
      `确认将文章《${props.article.title}》恢复为第 ${version.versionNo} 版快照吗？当前第 ${props.article.versionNo} 版内容会自动归档保留，版本号将递增。`,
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

  restoring.value = true
  try {
    const updated = await restoreArticleVersion(props.article.id, version.versionNo, reason)
    detailVisible.value = false
    clearCache()
    emit('restored', updated)
    await loadVersions(true)
    ElMessage.success(`已恢复至第 ${version.versionNo} 版内容（当前已升级为第 ${updated.versionNo} 版）`)
  } catch {
    // 错误已提示
  } finally {
    restoring.value = false
  }
}

watch(
  () => props.article?.id,
  (newId, oldId) => {
    if (newId !== oldId) {
      versions.value = []
      loadedArticleId.value = null
      selectedVersion.value = null
      detailVisible.value = false
      clearCache()
      if (props.modelValue && newId) {
        loadVersions(true)
      }
    }
  },
)

watch(
  () => props.modelValue,
  (open) => {
    if (open && props.article?.id) {
      loadVersions(false)
    }
  },
)
</script>

<template>
  <!-- 历史版本抽屉 -->
  <el-drawer v-model="drawerVisible" :title="drawerTitle" size="520px">
    <div v-loading="versionsLoading">
      <el-empty
        v-if="!versionsLoading && versions.length === 0"
        :description="emptyText"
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
                v-if="canRestore"
                link
                type="warning"
                size="small"
                :loading="restoring"
                @click="handleRestore(version)"
              >
                恢复到此版本
              </el-button>
            </div>
          </div>
        </el-timeline-item>
      </el-timeline>

      <p v-if="article" class="version-note">
        当前为第 {{ article.versionNo }} 版（最新版）。历史上的每一版都在这里留有快照，恢复操作会自动归档当前版本。
      </p>
    </div>
  </el-drawer>

  <!-- 历史版本快照与按行差异对比弹窗（纯文本安全渲染，零 v-html） -->
  <el-dialog
    v-model="detailVisible"
    :title="selectedVersion ? `第 ${selectedVersion.versionNo} 版快照` : '历史版本详情'"
    width="min(860px, 94vw)"
    top="5vh"
    destroy-on-close
  >
    <div v-loading="detailLoading" class="version-dialog">
      <template v-if="selectedVersion">
        <div class="version-dialog__bar">
          <div class="version-dialog__meta">
            <span>操作人：{{ selectedVersion.operatorName || '—' }}</span>
            <span>{{ selectedVersion.createdAt }}</span>
            <span v-if="selectedVersion.sourceContributionId">
              来源建议 #{{ selectedVersion.sourceContributionId }}
            </span>
          </div>
          <el-radio-group v-model="detailMode" size="small">
            <el-radio-button value="snapshot">快照原文</el-radio-button>
            <el-radio-button value="diff">
              与当前第 {{ article?.versionNo }} 版对比
            </el-radio-button>
          </el-radio-group>
        </div>

        <p v-if="selectedVersion.changeNote" class="version-dialog__note">
          变更说明：{{ selectedVersion.changeNote }}
        </p>

        <div v-if="detailMode === 'snapshot'" class="version-snapshot">
          <h3 class="version-snapshot__title">
            {{ selectedVersion.titleSnapshot || article?.title }}
          </h3>
          <p v-if="selectedVersion.summarySnapshot" class="version-snapshot__summary">
            {{ selectedVersion.summarySnapshot }}
          </p>
          <div class="version-snapshot__body">
            <p v-for="(para, idx) in snapshotParagraphs" :key="idx">{{ para }}</p>
          </div>
        </div>

        <div v-else class="version-diff">
          <div v-if="titleChanged" class="version-diff__title-change">
            <div class="diff-line diff-line--remove">
              <span class="diff-line__prefix">-</span>
              <span class="diff-line__text">标题（第 {{ selectedVersion.versionNo }} 版）：{{ selectedVersion.titleSnapshot }}</span>
            </div>
            <div class="diff-line diff-line--add">
              <span class="diff-line__prefix">+</span>
              <span class="diff-line__text">标题（当前第 {{ article?.versionNo }} 版）：{{ article?.title }}</span>
            </div>
          </div>

          <div class="version-diff__summary">
            <span>
              对比基准：第 {{ selectedVersion.versionNo }} 版 → 当前第 {{ article?.versionNo }} 版
            </span>
            <span class="version-diff__badges">
              <span class="diff-badge diff-badge--add">+{{ diffSummary.added }} 行</span>
              <span class="diff-badge diff-badge--remove">-{{ diffSummary.removed }} 行</span>
            </span>
          </div>

          <el-alert
            v-if="diffSummary.added === 0 && diffSummary.removed === 0"
            type="info"
            :closable="false"
            show-icon
            title="该版本正文与当前正式版完全一致"
            class="version-diff__same-tip"
          />

          <div class="diff-box">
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
        </div>
      </template>
    </div>

    <template #footer>
      <el-button @click="detailVisible = false">关闭</el-button>
      <el-button
        v-if="canRestore && selectedVersion"
        type="warning"
        :loading="restoring"
        @click="handleRestore(selectedVersion)"
      >
        恢复到此版本
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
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
