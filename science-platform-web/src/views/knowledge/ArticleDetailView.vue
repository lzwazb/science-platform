<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getArticleDetail } from '@/api/article'
import { submitContribution } from '@/api/contribution'
import { useUserStore } from '@/stores/user'
import ArticleVersionDrawer from '@/components/ArticleVersionDrawer.vue'
import InteractionBar from '@/components/InteractionBar.vue'
import CommentSection from '@/components/CommentSection.vue'
import FeedbackDialog from '@/components/FeedbackDialog.vue'
import MarkdownRenderer from '@/components/MarkdownRenderer.vue'
import { themeOf } from '@/constants/dict'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const loading = ref(false)
const article = ref(null)
const loadError = ref('')
const coverBroken = ref(false)
const brokenWorkIds = reactive({})
const interactionBarRef = ref(null)
const commentCount = ref(null)

function handleCommentsChanged() {
  interactionBarRef.value?.fetchStatus()
}

const articleId = computed(() => route.params.id)

async function fetchDetail() {
  loading.value = true
  loadError.value = ''
  article.value = null
  coverBroken.value = false
  Object.keys(brokenWorkIds).forEach((k) => delete brokenWorkIds[k])
  try {
    article.value = await getArticleDetail(articleId.value)
  } catch (error) {
    loadError.value = error?.response?.data?.message || '文章加载失败'
  } finally {
    loading.value = false
  }
}

// ---------------- 提交纠错 ----------------

const contributeVisible = ref(false)
const contributing = ref(false)
const contributeFormRef = ref(null)

const contributeForm = reactive({
  contributionType: 'CORRECTION',
  suggestedContent: '',
  reason: '',
  referenceSource: '',
})

const contributeRules = {
  contributionType: [{ required: true, message: '请选择建议类型', trigger: 'change' }],
  suggestedContent: [
    { required: true, message: '请填写建议内容', trigger: 'blur' },
    { max: 5000, message: '建议内容不能超过 5000 个字符', trigger: 'blur' },
  ],
  reason: [
    { required: true, message: '请说明提交理由', trigger: 'blur' },
    { max: 1000, message: '提交理由不能超过 1000 个字符', trigger: 'blur' },
  ],
  referenceSource: [
    { required: true, message: '请填写参考来源，便于评审核实', trigger: 'blur' },
    { max: 500, message: '参考来源不能超过 500 个字符', trigger: 'blur' },
  ],
}

function openContribute() {
  if (!userStore.isLoggedIn) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  contributeForm.contributionType = 'CORRECTION'
  contributeForm.suggestedContent = ''
  contributeForm.reason = ''
  contributeForm.referenceSource = ''
  contributeVisible.value = true
}

async function handleContribute() {
  if (!contributeFormRef.value) return
  const valid = await contributeFormRef.value.validate().catch(() => false)
  if (!valid) return

  contributing.value = true
  try {
    await submitContribution({
      articleId: Number(articleId.value),
      contributionType: contributeForm.contributionType,
      suggestedContent: contributeForm.suggestedContent.trim(),
      reason: contributeForm.reason.trim(),
      referenceSource: contributeForm.referenceSource.trim(),
    })
    contributeVisible.value = false
    ElMessage.success('建议已提交，可在「我的贡献」中查看审核进度')
  } catch {
    // 错误已提示
  } finally {
    contributing.value = false
  }
}

// ---------------- 内容反馈 ----------------

const feedbackVisible = ref(false)

function openFeedback() {
  if (!userStore.isLoggedIn) {
    ElMessage.warning('请先登录后再提交内容反馈')
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  feedbackVisible.value = true
}

// ---------------- 版本历史 ----------------

const versionsVisible = ref(false)
const canRestoreVersion = computed(() => userStore.hasAnyRole(['ADMIN', 'SUPER_ADMIN']))

function openVersions() {
  versionsVisible.value = true
}

function handleVersionRestored(updated) {
  article.value = updated
}

watch(articleId, () => {
  versionsVisible.value = false
  fetchDetail()
})
onMounted(fetchDetail)
</script>

<template>
  <div
    class="article-page"
    v-loading="loading"
    :style="{ '--cat': themeOf(article?.categoryName).color }"
  >
    <el-breadcrumb separator="/" class="article-breadcrumb">
      <el-breadcrumb-item :to="{ path: '/' }">首页</el-breadcrumb-item>
      <el-breadcrumb-item :to="{ path: '/knowledge' }">知识库</el-breadcrumb-item>
      <el-breadcrumb-item>{{ article?.title || '文章详情' }}</el-breadcrumb-item>
    </el-breadcrumb>

    <el-result
      v-if="loadError && !loading"
      icon="warning"
      title="无法打开这篇文章"
      :sub-title="loadError"
    >
      <template #extra>
        <el-button type="primary" @click="router.push('/knowledge')">返回知识库</el-button>
      </template>
    </el-result>

    <template v-else-if="article">
      <article class="article-shell">
        <header class="article-head">
          <div class="article-head__meta">
            <span class="article-head__cat">{{ article.categoryName || '未分类' }}</span>
            <span>第 {{ article.versionNo }} 版</span>
            <span>{{ (article.publishedAt || '').slice(0, 10) }}</span>
            <span>阅读 {{ article.viewCount }}</span>
            <span>分享 {{ article.shareCount ?? 0 }}</span>
          </div>

          <h1 class="article-head__title">{{ article.title }}</h1>
          <p v-if="article.summary" class="article-head__summary">{{ article.summary }}</p>

          <div class="article-head__author">
            <div class="article-head__writer">
              <el-avatar :size="30">{{ (article.authorName || '?').charAt(0) }}</el-avatar>
              <span>{{ article.authorName }}</span>
              <span class="article-head__role">主笔</span>
            </div>

            <button
              v-if="article.adoptedContributionCount > 0"
              type="button"
              class="article-cocreate"
              title="点击查看历次共创修订记录与版本对比"
              @click="openVersions"
            >
              <span class="article-cocreate__badge">
                已获 {{ article.adoptedContributionCount }} 次读者共创修订
              </span>
              <span v-if="article.contributors?.length" class="article-cocreate__names">
                共同修订：{{
                  article.contributors
                    .slice(0, 3)
                    .map((c) => c.nickname)
                    .join('、')
                }}<template v-if="article.contributors.length > 3">
                  等 {{ article.contributors.length }} 人
                </template>
              </span>
            </button>

            <button
              v-else
              type="button"
              class="article-cocreate-invite"
              @click="openContribute"
            >
              欢迎参与知识共创 · 提交纠错 / 补充 →
            </button>
          </div>
        </header>

        <div v-if="article.coverUrl && !coverBroken" class="article-cover">
          <img :src="article.coverUrl" :alt="article.title" @error="coverBroken = true" />
        </div>

        <section class="article-body">
          <MarkdownRenderer :content="article.content || ''" />
        </section>

        <footer class="article-foot">
          <div v-if="article.topics?.length" class="article-foot__topics">
            <span class="article-foot__label">所属专题</span>
            <RouterLink
              v-for="topic in article.topics"
              :key="topic.id"
              :to="`/topics/${topic.id}`"
              class="article-foot__topic"
            >
              {{ topic.title }}
            </RouterLink>
          </div>

          <el-divider />

          <div class="article-actions">
            <el-button type="primary" @click="openContribute">提交纠错 / 补充</el-button>
            <el-button @click="openVersions">版本历史</el-button>
            <el-button plain @click="openFeedback">内容反馈</el-button>
          </div>

          <InteractionBar
            ref="interactionBarRef"
            target-type="ARTICLE"
            :target-id="article.id"
            :title="article.title"
            :summary="article.summary"
            :cover-url="article.coverUrl"
            :category="article.categoryName"
            :author="article.authorName"
            :badge-text="article.versionNo ? `科普文章 · 第 ${article.versionNo} 版` : '科普文章'"
            class="article-interaction"
            @comment-count-change="(n) => (commentCount = n)"
            @share-count-change="(n) => { if (article) article.shareCount = n }"
          />

          <p class="article-foot__note">
            发现表述不准确或缺少来源？点击「提交纠错 / 补充」，填写理由与参考来源后进入审核流程。
            建议被采纳时，正式文章会更新，本页的版本历史会记录这次修改。
          </p>
        </footer>

        <CommentSection
          target-type="ARTICLE"
          :target-id="article.id"
          :total-count="commentCount"
          @changed="handleCommentsChanged"
        />
      </article>

      <FeedbackDialog
        v-model="feedbackVisible"
        target-type="ARTICLE"
        :target-id="article.id"
        :target-title="article.title"
      />

      <!-- 提交纠错对话框 -->
      <el-dialog v-model="contributeVisible" title="提交纠错 / 补充建议" width="640px" destroy-on-close>
        <el-alert
          type="info"
          :closable="false"
          show-icon
          title="建议会进入审核流程"
          description="评审员会对照原文核实你的建议；通过后才更新正式文章并保存历史版本。请尽量附上可查证的参考来源。"
          class="contribute-tip"
        />

        <el-form
          ref="contributeFormRef"
          :model="contributeForm"
          :rules="contributeRules"
          label-width="90px"
        >
          <el-form-item label="建议类型" prop="contributionType">
            <el-radio-group v-model="contributeForm.contributionType">
              <el-radio value="SUPPLEMENT">补充知识</el-radio>
              <el-radio value="CORRECTION">纠正错误</el-radio>
              <el-radio value="MODIFICATION">修改建议</el-radio>
            </el-radio-group>
          </el-form-item>

          <el-form-item label="建议内容" prop="suggestedContent">
            <el-input
              v-model="contributeForm.suggestedContent"
              type="textarea"
              :rows="5"
              maxlength="5000"
              show-word-limit
              placeholder="可以写建议修改的片段，也可以给出改写后的完整段落"
            />
          </el-form-item>

          <el-form-item label="提交理由" prop="reason">
            <el-input
              v-model="contributeForm.reason"
              type="textarea"
              :rows="3"
              maxlength="1000"
              show-word-limit
              placeholder="说明原文哪里不准确、为什么不准确"
            />
          </el-form-item>

          <el-form-item label="参考来源" prop="referenceSource">
            <el-input
              v-model="contributeForm.referenceSource"
              maxlength="500"
              placeholder="教材、机构官网或公开文献，便于评审核实"
            />
          </el-form-item>
        </el-form>

        <template #footer>
          <el-button @click="contributeVisible = false">取消</el-button>
          <el-button type="primary" :loading="contributing" @click="handleContribute">
            提交审核
          </el-button>
        </template>
      </el-dialog>

      <ArticleVersionDrawer
        v-model="versionsVisible"
        :article="article"
        :can-restore="canRestoreVersion"
        @restored="handleVersionRestored"
      />

      <!-- 关联创意作品（阶段 5 起） -->
      <section class="article-related">
        <h2 class="article-related__title">相关创意作品</h2>

        <el-empty
          v-if="!article.works?.length"
          description="该学科下暂无已发布的创意作品"
          :image-size="80"
        />

        <div v-else class="article-related__list">
          <RouterLink
            v-for="work in article.works"
            :key="work.id"
            :to="`/works/${work.id}`"
            class="article-work-card"
          >
            <div v-if="work.coverUrl && !brokenWorkIds[work.id]" class="article-work-card__cover">
              <img :src="work.coverUrl" :alt="work.title" loading="lazy" @error="brokenWorkIds[work.id] = true" />
            </div>
            <div class="article-work-card__body">
              <h3>{{ work.title }}</h3>
              <p>{{ work.description }}</p>
              <span class="article-work-card__author">{{ work.creatorName }}</span>
            </div>
          </RouterLink>
        </div>
      </section>
    </template>
  </div>
</template>

<style scoped>
.article-page {
  max-width: var(--sp-container-reading);
  margin: 0 auto;
  padding: 24px 24px 56px;
  /* 学科主题色，由模板上的 :style 注入，用于顶部指示线与分类文字 */
  --cat: var(--sp-primary);
}

/* 学科色圆点指示：与首页、知识库卡片统一 */
.article-head__cat {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.4px;
  color: var(--cat, var(--sp-primary-dark));
}

.article-head__cat::before {
  content: '';
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--cat, var(--sp-primary));
}

.article-shell {
  position: relative;
  overflow: hidden;
  background: var(--sp-surface);
  border: 1px solid var(--sp-border);
  border-radius: var(--sp-radius);
  padding: 42px 54px 36px;
}

.article-shell::before {
  content: '';
  position: absolute;
  inset: 0 0 auto;
  height: 3px;
  background: var(--cat, var(--sp-primary));
}

.article-breadcrumb {
  margin-bottom: 18px;
  font-size: 13px;
}

.article-head__meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  font-family: var(--sp-font-mono);
  font-size: 12px;
  color: var(--sp-text-faint);
}

.article-head__title {
  margin: 14px 0 16px;
  font-family: var(--sp-font-serif);
  font-size: 32px;
  font-weight: 700;
  line-height: 1.38;
  color: var(--sp-text-strong);
  letter-spacing: 0.2px;
  text-wrap: balance;
}

.article-head__summary {
  margin: 0 0 20px;
  padding: 14px 18px;
  border-left: 3px solid var(--sp-accent);
  background: #faf8f3;
  border-radius: 0 var(--sp-radius-sm) var(--sp-radius-sm) 0;
  font-size: 14.5px;
  line-height: 1.85;
  color: var(--sp-text);
}

.article-head__author {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-top: 16px;
  border-top: 1px solid var(--sp-border);
  font-size: 13px;
  color: var(--sp-text-muted);
}

.article-head__writer {
  display: inline-flex;
  align-items: center;
  gap: 10px;
}

.article-head__role {
  padding: 1px 6px;
  border-radius: 3px;
  background: var(--sp-bg-warm);
  color: var(--sp-text-faint);
  font-size: 11px;
}

.article-cocreate {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  padding: 5px 11px;
  border: 1px solid rgba(20, 89, 92, 0.22);
  border-radius: 999px;
  background: var(--sp-primary-softer);
  color: var(--sp-primary-dark);
  font-size: 12px;
  cursor: pointer;
  transition: background var(--sp-transition), border-color var(--sp-transition);
}

.article-cocreate:hover {
  background: var(--sp-primary-soft);
  border-color: rgba(20, 89, 92, 0.4);
}

.article-cocreate__badge {
  font-weight: 600;
}

.article-cocreate__names {
  color: var(--sp-text-muted);
  border-left: 1px solid rgba(20, 89, 92, 0.2);
  padding-left: 8px;
}

.article-cocreate-invite {
  padding: 4px 10px;
  border: 1px dashed var(--sp-border-strong);
  border-radius: 999px;
  background: transparent;
  color: var(--sp-primary);
  font-size: 12px;
  cursor: pointer;
  transition: background var(--sp-transition), border-color var(--sp-transition);
}

.article-cocreate-invite:hover {
  background: var(--sp-primary-softer);
  border-color: var(--sp-primary);
}

.article-cover {
  margin: 26px 0 8px;
  border-radius: var(--sp-radius-sm);
  overflow: hidden;
  border: 1px solid var(--sp-border);
}

.article-cover img {
  width: 100%;
  display: block;
}

.article-body {
  margin-top: 28px;
}

.article-body p {
  margin: 0 0 16px;
  font-size: 15px;
  line-height: 1.95;
  color: var(--sp-text);
  text-align: justify;
}

.article-foot {
  margin-top: 28px;
}

.article-foot__topics {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.article-foot__label {
  font-size: 13px;
  color: var(--sp-text-muted);
}

.article-foot__topic {
  font-size: 12.5px;
  padding: 4px 12px;
  border-radius: var(--sp-radius-sm);
  border: 1px solid var(--sp-border-strong);
  background: var(--sp-bg);
  color: var(--sp-primary-dark);
  text-decoration: none;
  transition: all var(--sp-transition);
}

.article-foot__topic:hover {
  border-color: var(--sp-primary);
  background: var(--sp-primary-soft);
}

.article-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}

.article-interaction {
  margin-top: 16px;
}

.article-actions__hint {
  font-size: 12px;
  color: var(--sp-text-faint);
}

.article-foot__note {
  margin: 18px 0 0;
  padding-top: 14px;
  border-top: 1px dashed var(--sp-border);
  font-size: 12px;
  line-height: 1.8;
  color: var(--sp-text-faint);
}

.article-related {
  margin-top: 26px;
}

.article-related__title {
  margin: 0 0 14px;
  font-family: var(--sp-font-serif);
  font-size: 19px;
  color: var(--sp-text-strong);
}

.article-related__list {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 14px;
}

.article-work-card {
  display: flex;
  flex-direction: column;
  border: 1px solid var(--sp-border);
  border-radius: var(--sp-radius);
  background: var(--sp-surface);
  overflow: hidden;
  text-decoration: none;
  transition: border-color 0.2s ease, box-shadow 0.2s ease, transform 0.2s ease;
}

.article-work-card:hover {
  border-color: var(--sp-border-strong);
  box-shadow: var(--sp-shadow);
  transform: translateY(-2px);
}

.article-work-card__cover {
  aspect-ratio: 16 / 9;
  overflow: hidden;
  background: var(--sp-bg-warm);
}

.article-work-card__cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.article-work-card__body {
  padding: 14px 16px 15px;
}

.article-work-card__body h3 {
  margin: 0 0 6px;
  font-family: var(--sp-font-serif);
  font-size: 15px;
  line-height: 1.48;
  color: var(--sp-text-strong);
}

.article-work-card__body p {
  margin: 0 0 8px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--sp-text-muted);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.article-work-card__author {
  font-size: 11px;
  color: var(--sp-text-faint);
}

.contribute-tip {
  margin-bottom: 18px;
}

@media (max-width: 720px) {
  .article-shell {
    padding: 24px 20px 22px;
  }

  .article-head__title {
    font-size: 22px;
  }
}
</style>
