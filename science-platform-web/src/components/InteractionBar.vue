<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  favorite as favoriteApi,
  getInteractionStatus,
  like as likeApi,
  recordShare,
  unfavorite as unfavoriteApi,
  unlike as unlikeApi,
} from '@/api/interaction'
import { useUserStore } from '@/stores/user'
import { renderSharePoster } from '@/utils/sharePoster'

const props = defineProps({
  targetType: { type: String, required: true },
  targetId: { type: [Number, String], required: true },
  title: { type: String, default: '' },
  summary: { type: String, default: '' },
  coverUrl: { type: String, default: '' },
  category: { type: String, default: '' },
  author: { type: String, default: '' },
  badgeText: { type: String, default: '' },
})

const emit = defineEmits(['comment-count-change', 'share-count-change'])

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const loading = ref(false)
const acting = ref(false)
const liked = ref(false)
const favorited = ref(false)
const likeCount = ref(0)
const favoriteCount = ref(0)
const commentCount = ref(0)
const shareCount = ref(0)

// ---------------- 分享传播弹窗 ----------------

const shareVisible = ref(false)
const posterLoading = ref(false)
const posterUrl = ref('')
const sharing = ref(false)

const pageUrl = computed(() => {
  if (typeof window === 'undefined') return ''
  return `${window.location.origin}${route.fullPath}`
})

const shareCopyText = computed(() => {
  const cat = props.category ? `【${props.category}】` : ''
  const title = props.title || '推荐一篇优质科普内容'
  const desc = props.summary ? `\n${props.summary.slice(0, 90)}${props.summary.length > 90 ? '…' : ''}` : ''
  return `${cat}${title}${desc}\n阅读全文：${pageUrl.value}`
})

async function fetchStatus() {
  loading.value = true
  try {
    const data = await getInteractionStatus(props.targetType, Number(props.targetId))
    liked.value = data.liked
    favorited.value = data.favorited
    likeCount.value = data.likeCount
    favoriteCount.value = data.favoriteCount
    commentCount.value = data.commentCount
    shareCount.value = data.shareCount ?? 0
    emit('comment-count-change', commentCount.value)
    emit('share-count-change', shareCount.value)
  } catch {
    // 状态获取失败不阻塞页面，按钮保持默认态
  } finally {
    loading.value = false
  }
}

/** 未登录时跳登录并带回跳地址 */
function requireLogin() {
  if (userStore.isLoggedIn) return true
  ElMessage.warning('请先登录')
  router.push({ path: '/login', query: { redirect: route.fullPath } })
  return false
}

async function toggleLike() {
  if (!requireLogin() || acting.value) return
  acting.value = true
  try {
    if (liked.value) {
      const result = await unlikeApi(props.targetType, Number(props.targetId))
      liked.value = false
      likeCount.value = result.likeCount
    } else {
      const result = await likeApi(props.targetType, Number(props.targetId))
      liked.value = true
      likeCount.value = result.likeCount
    }
  } catch {
    // 错误已提示
  } finally {
    acting.value = false
  }
}

async function toggleFavorite() {
  if (!requireLogin() || acting.value) return
  acting.value = true
  try {
    if (favorited.value) {
      const result = await unfavoriteApi(props.targetType, Number(props.targetId))
      favorited.value = false
      favoriteCount.value = result.favoriteCount
      ElMessage.success('已取消收藏')
    } else {
      const result = await favoriteApi(props.targetType, Number(props.targetId))
      favorited.value = true
      favoriteCount.value = result.favoriteCount
      ElMessage.success('已收藏，可在「我的收藏」查看')
    }
  } catch {
    // 错误已提示
  } finally {
    acting.value = false
  }
}

function scrollToComments() {
  const el = document.getElementById('comment-section')
  if (el) {
    el.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }
}

async function buildPoster(countForPoster) {
  posterLoading.value = true
  try {
    posterUrl.value = await renderSharePoster({
      title: props.title || '科普知识推荐',
      summary: props.summary,
      coverUrl: props.coverUrl,
      category: props.category,
      author: props.author,
      badgeText:
        props.badgeText || (props.targetType === 'WORK' ? '创意作品 · 科普读卡' : '科普文章 · 科普读卡'),
      url: pageUrl.value,
      shareCount: countForPoster,
    })
  } catch {
    posterUrl.value = ''
  } finally {
    posterLoading.value = false
  }
}

async function openShare() {
  shareVisible.value = true
  await buildPoster(shareCount.value + 1)
}

async function trackShareCount() {
  try {
    const res = await recordShare(props.targetType, Number(props.targetId))
    if (typeof res?.shareCount === 'number') {
      shareCount.value = res.shareCount
      emit('share-count-change', shareCount.value)
    }
  } catch {
    // 分享计数失败不影响用户复制或下载动作
  }
}

async function copyShareText() {
  if (sharing.value) return
  sharing.value = true
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(shareCopyText.value)
    } else {
      const textarea = document.createElement('textarea')
      textarea.value = shareCopyText.value
      textarea.style.position = 'fixed'
      textarea.style.opacity = '0'
      document.body.appendChild(textarea)
      textarea.select()
      document.execCommand('copy')
      document.body.removeChild(textarea)
    }
    await trackShareCount()
    ElMessage.success('已复制科普推荐文案与链接')
  } catch {
    ElMessage.warning('当前环境不支持自动复制，请手动选择右侧文案复制')
  } finally {
    sharing.value = false
  }
}

async function downloadPoster() {
  if (!posterUrl.value || sharing.value) return
  sharing.value = true
  try {
    await trackShareCount()
    await buildPoster(shareCount.value)
    const link = document.createElement('a')
    const safeName = (props.title || '科普分享卡片').replace(/[\\/:*?"<>|]/g, '').slice(0, 32)
    link.href = posterUrl.value
    link.download = `科普卡片-${safeName || 'science'}.png`
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    ElMessage.success('已生成并下载高清科普分享卡片')
  } finally {
    sharing.value = false
  }
}

defineExpose({ fetchStatus, refreshComments: (count) => { commentCount.value = count } })

watch(() => [props.targetType, props.targetId], fetchStatus)
onMounted(fetchStatus)
</script>

<template>
  <div class="interaction-bar" v-loading="loading">
    <el-button
      :type="liked ? 'primary' : 'default'"
      :plain="!liked"
      :loading="acting"
      @click="toggleLike"
    >
      {{ liked ? '已点赞' : '点赞' }} {{ likeCount }}
    </el-button>

    <el-button
      :type="favorited ? 'warning' : 'default'"
      :plain="!favorited"
      :loading="acting"
      @click="toggleFavorite"
    >
      {{ favorited ? '已收藏' : '收藏' }} {{ favoriteCount }}
    </el-button>

    <el-button @click="scrollToComments">评论 {{ commentCount }}</el-button>

    <el-button class="interaction-bar__share" @click="openShare">
      分享传播 {{ shareCount }}
    </el-button>

    <span v-if="!userStore.isLoggedIn" class="interaction-bar__hint">
      登录后可点赞、收藏与评论；游客也可直接分享传播
    </span>

    <el-dialog
      v-model="shareVisible"
      title="科普分享传播 · 生成科普读卡"
      width="min(780px, 94vw)"
      top="5vh"
      destroy-on-close
    >
      <div class="share-dialog">
        <div v-loading="posterLoading" class="share-dialog__preview">
          <img
            v-if="posterUrl"
            :src="posterUrl"
            :alt="`${title || '科普'}分享海报卡片`"
            class="share-dialog__poster"
          />
          <div v-else class="share-dialog__placeholder">正在生成暖纸墨韵科普卡片…</div>
        </div>

        <div class="share-dialog__side">
          <div class="share-dialog__block">
            <span class="share-dialog__label">一键传播推荐文案</span>
            <el-input
              :model-value="shareCopyText"
              type="textarea"
              :rows="5"
              readonly
              resize="none"
            />
          </div>

          <div class="share-dialog__actions">
            <el-button
              type="primary"
              :loading="sharing"
              :disabled="!posterUrl"
              @click="downloadPoster"
            >
              下载高清科普卡片 (PNG)
            </el-button>
            <el-button :loading="sharing" @click="copyShareText">
              复制分享文案与链接
            </el-button>
          </div>

          <p class="share-dialog__stat">
            当前内容已累计传播 <strong>{{ shareCount }}</strong> 次。保存卡片图或复制链接转发，让严谨有趣的科普触达更多读者。
          </p>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.interaction-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.interaction-bar__share {
  border-color: rgba(181, 101, 39, 0.35);
  color: var(--sp-accent-dark);
  background: var(--sp-accent-soft);
}

.interaction-bar__share:hover {
  border-color: var(--sp-accent);
  background: #f6e4d2;
  color: var(--sp-accent-dark);
}

.interaction-bar__hint {
  font-size: 12px;
  color: var(--sp-text-faint);
}

.share-dialog {
  display: grid;
  grid-template-columns: 290px minmax(0, 1fr);
  gap: 24px;
  align-items: start;
}

.share-dialog__preview {
  min-height: 360px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 10px;
  border-radius: var(--sp-radius);
  background: var(--sp-bg);
  border: 1px solid var(--sp-border);
}

.share-dialog__poster {
  width: 100%;
  height: auto;
  display: block;
  border-radius: 6px;
  box-shadow: 0 8px 24px rgba(24, 34, 30, 0.1);
}

.share-dialog__placeholder {
  font-size: 13px;
  color: var(--sp-text-faint);
}

.share-dialog__side {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.share-dialog__label {
  display: block;
  margin-bottom: 8px;
  font-size: 13px;
  font-weight: 600;
  color: var(--sp-text-strong);
}

.share-dialog__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.share-dialog__stat {
  margin: 0;
  padding: 12px 14px;
  border-radius: var(--sp-radius-sm);
  background: var(--sp-bg);
  border-left: 3px solid var(--sp-accent);
  font-size: 12.5px;
  line-height: 1.75;
  color: var(--sp-text-muted);
}

.share-dialog__stat strong {
  color: var(--sp-accent-dark);
  font-family: var(--sp-font-mono);
}

@media (max-width: 680px) {
  .share-dialog {
    grid-template-columns: 1fr;
  }

  .share-dialog__preview {
    max-width: 280px;
    margin: 0 auto;
  }
}
</style>
