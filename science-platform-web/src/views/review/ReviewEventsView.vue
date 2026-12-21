<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { listEvents, listEventSubmissionsForReview, reviewSubmission } from '@/api/event'

const loading = ref(false)
const eventsLoading = ref(false)
const events = ref([])
const selectedEventId = ref(null)
const submissions = ref([])

const selectedId = ref(null)
const submitting = ref(false)
const form = reactive({
  score: 5,
  comment: '',
})

const awardLabels = {
  FIRST: '一等奖',
  SECOND: '二等奖',
  THIRD: '三等奖',
  EXCELLENT: '优秀奖',
}

const currentEvent = computed(() => events.value.find((e) => e.id === selectedEventId.value) || null)
const current = computed(() => submissions.value.find((s) => s.id === selectedId.value) || null)

function selectSubmission(row) {
  if (!row) {
    selectedId.value = null
    return
  }
  selectedId.value = row.id
  form.score = 5
  form.comment = ''
}

async function fetchEvents() {
  eventsLoading.value = true
  try {
    // 用公开的活动列表接口：评审员没有 /admin/events 的权限，
    // 评审真正需要的投稿与打分接口都在 /review 下。
    events.value = await listEvents()
    if (events.value.length > 0 && !selectedEventId.value) {
      const candidate = events.value.find((e) => e.status !== 'DRAFT') || events.value[0]
      selectedEventId.value = candidate.id
      fetchSubmissions()
    }
  } catch {
    events.value = []
  } finally {
    eventsLoading.value = false
  }
}

async function fetchSubmissions() {
  if (!selectedEventId.value) return
  loading.value = true
  try {
    submissions.value = await listEventSubmissionsForReview(selectedEventId.value)
    if (submissions.value.length > 0) {
      const keep = submissions.value.find((s) => s.id === selectedId.value)
      selectSubmission(keep || submissions.value[0])
    } else {
      selectedId.value = null
    }
  } catch {
    submissions.value = []
    selectedId.value = null
  } finally {
    loading.value = false
  }
}

async function handleSubmit() {
  if (!current.value) return
  if (!form.comment.trim()) {
    ElMessage.warning('请填写评语')
    return
  }
  submitting.value = true
  try {
    await reviewSubmission(current.value.id, {
      score: form.score,
      comment: form.comment.trim(),
    })
    ElMessage.success('评审已提交')
    await fetchSubmissions()
  } catch {
    // 错误已提示
  } finally {
    submitting.value = false
  }
}

function handleEventChange() {
  selectedId.value = null
  fetchSubmissions()
}

onMounted(fetchEvents)
</script>

<template>
  <div class="review-page">
    <header class="review-head">
      <div>
        <h1>活动投稿评审</h1>
        <p>
          评分统一 1–5 分，评语必填。同一评审员对同一投稿只保留一份有效评审——重新提交会覆盖上次结果。
          获奖名单由管理员在后台确认，评审员只负责打分。
        </p>
      </div>
      <el-tag effect="plain" type="warning">评审工作台</el-tag>
    </header>

    <div class="review-toolbar">
      <el-select
        v-model="selectedEventId"
        placeholder="选择活动"
        style="width: 100%; max-width: 320px"
        :loading="eventsLoading"
        @change="handleEventChange"
      >
        <el-option
          v-for="event in events"
          :key="event.id"
          :label="`${event.title}（${event.status === 'DRAFT' ? '草稿' : event.timeStatus === 'ONGOING' ? '进行中' : event.timeStatus === 'ENDED' ? '已结束' : '未开始'}）`"
          :value="event.id"
          :disabled="event.status === 'DRAFT'"
        />
      </el-select>
      <span class="review-toolbar__hint">共 {{ submissions.length }} 件投稿</span>
      <el-button size="small" :loading="loading" @click="fetchSubmissions">刷新</el-button>
    </div>

    <el-alert
      v-if="currentEvent && currentEvent.timeStatus === 'ONGOING'"
      type="info"
      :closable="false"
      show-icon
      title="活动进行中也可以提前评审"
      description="评审与投稿时间互不影响；活动结束后管理员才会确认获奖名单。"
      class="review-tip"
    />

    <div class="rw-body">
      <!-- 左侧投稿队列 -->
      <aside class="rw-list" v-loading="loading">
        <el-empty
          v-if="!loading && submissions.length === 0"
          description="该活动暂无投稿作品"
          :image-size="68"
        />

        <button
          v-for="row in submissions"
          :key="row.id"
          type="button"
          class="rw-item"
          :class="{ 'rw-item--active': selectedId === row.id }"
          @click="selectSubmission(row)"
        >
          <div class="rw-item__top">
            <el-tag v-if="row.reviewedByMe" size="small" type="warning">已评</el-tag>
            <el-tag v-else size="small" type="info" effect="plain">未评</el-tag>

            <el-tag v-if="row.awardLevel" size="small" type="danger">
              {{ awardLabels[row.awardLevel] || row.awardLevel }}
            </el-tag>
            <el-tag v-else-if="row.reviewCount > 0" size="small" type="success" effect="plain">
              均分 {{ row.averageScore }}
            </el-tag>
          </div>
          <h3 class="rw-item__title">{{ row.workTitle }}</h3>
          <div class="rw-item__meta">
            <span>{{ row.submitterName }} · {{ row.reviewCount }} 条评审</span>
            <span>{{ (row.submittedAt || '').slice(0, 16) }}</span>
          </div>
        </button>
      </aside>

      <!-- 右侧固定作品预览与评分表单 -->
      <section class="rw-detail">
        <el-empty
          v-if="!current"
          description="在左侧选择一件投稿作品进行评审打分"
          :image-size="80"
          class="rw-detail__empty"
        />

        <template v-else>
          <div class="event-detail__head">
            <div>
              <h2>{{ current.workTitle }}</h2>
              <div class="event-detail__meta">
                <span>投稿人：{{ current.submitterName }}</span>
                <span>投稿时间：{{ current.submittedAt }}</span>
                <span v-if="current.reviewCount > 0">
                  当前 {{ current.reviewCount }} 条评审 · 均分 {{ current.averageScore }}
                </span>
                <span v-else>暂无评审记录</span>
              </div>
            </div>
            <RouterLink
              v-if="current.workId"
              :to="`/works/${current.workId}`"
              target="_blank"
              class="event-detail__link"
            >
              <el-button size="small" plain>新标签查看完整作品 ↗</el-button>
            </RouterLink>
          </div>

          <div v-if="current.workCover" class="event-detail__cover">
            <img :src="current.workCover" :alt="current.workTitle" />
          </div>

          <p v-if="current.workDescription" class="event-detail__desc">
            {{ current.workDescription }}
          </p>

          <el-form label-width="70px" class="review-form">
            <el-form-item label="评分">
              <el-rate v-model="form.score" :max="5" show-score score-template="{value} 分" />
            </el-form-item>
            <el-form-item label="评语">
              <el-input
                v-model="form.comment"
                type="textarea"
                :rows="4"
                maxlength="1000"
                show-word-limit
                placeholder="说明打分依据，例如科学性、可读性、创意"
              />
            </el-form-item>
          </el-form>

          <p v-if="current.reviewedByMe" class="review-warn">
            你已经评过这件作品，本次提交会覆盖上次的分数与评语。
          </p>

          <div class="rw-detail__actions">
            <el-button type="primary" :loading="submitting" @click="handleSubmit">
              {{ current.reviewedByMe ? '更新评审' : '提交评审' }}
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

.review-tip {
  margin-bottom: 14px;
}

.event-detail__head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.event-detail__head h2 {
  margin: 0 0 8px;
  font-size: 19px;
  color: var(--sp-text-strong);
}

.event-detail__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  font-size: 12px;
  color: var(--sp-text-muted);
}

.event-detail__link {
  text-decoration: none;
}

.event-detail__cover {
  margin-top: 14px;
  border-radius: var(--sp-radius);
  overflow: hidden;
  border: 1px solid var(--sp-border);
  max-height: 280px;
}

.event-detail__cover img {
  width: 100%;
  max-height: 280px;
  object-fit: cover;
  display: block;
}

.event-detail__desc {
  margin: 14px 0 0;
  padding: 10px 14px;
  border-left: 3px solid var(--sp-primary);
  background: var(--sp-primary-softer);
  border-radius: 0 var(--sp-radius-sm) var(--sp-radius-sm) 0;
  font-size: 13px;
  line-height: 1.75;
  color: var(--sp-text);
}

.review-form {
  margin-top: 18px;
}

.review-warn {
  margin: 8px 0 0;
  padding: 8px 12px;
  background: #fff7e6;
  border-radius: 6px;
  font-size: 12px;
  color: #8c6b2f;
}
</style>
