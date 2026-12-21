<script setup>
import { onMounted, reactive, ref } from 'vue'
import { listTopics } from '@/api/topic'

const loading = ref(false)
const loadError = ref('')
const topics = ref([])
const brokenCovers = reactive({})

async function fetchTopics() {
  loading.value = true
  loadError.value = ''
  try {
    topics.value = await listTopics()
  } catch (error) {
    loadError.value = error?.response?.data?.message || '专题加载失败'
    topics.value = []
  } finally {
    loading.value = false
  }
}

onMounted(fetchTopics)
</script>

<template>
  <div class="topic-page">
    <header class="topic-header">
      <div>
        <h1>科普专题</h1>
        <p>把零散的知识串成一条线：每个专题围绕一个主题组织文章，按推荐顺序系统阅读。</p>
      </div>
      <span v-if="!loading && topics.length" class="topic-header__meta">
        共 <strong>{{ topics.length }}</strong> 个专题
      </span>
    </header>

    <div v-loading="loading">
      <el-alert
        v-if="loadError && !loading"
        type="error"
        :closable="false"
        show-icon
        :title="loadError"
      />

      <el-empty v-else-if="!loading && topics.length === 0" description="暂无已发布的专题" />

      <div v-else class="topic-grid">
        <RouterLink v-for="topic in topics" :key="topic.id" :to="`/topics/${topic.id}`" class="topic-card">
          <div class="topic-card__cover">
            <img
              v-if="topic.coverUrl && !brokenCovers[topic.id]"
              :src="topic.coverUrl"
              :alt="topic.title"
              loading="lazy"
              @error="brokenCovers[topic.id] = true"
            />
            <div v-else class="topic-card__cover-fallback">{{ topic.title.charAt(0) }}</div>
            <span class="topic-card__count">{{ topic.articleCount }} 篇</span>
          </div>
          <div class="topic-card__body">
            <h3>{{ topic.title }}</h3>
            <p>{{ topic.description }}</p>
          </div>
        </RouterLink>
      </div>
    </div>
  </div>
</template>

<style scoped>
.topic-page {
  max-width: var(--sp-container);
  margin: 0 auto;
  padding: 18px 24px 44px;
}

.topic-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 20px;
  padding: 0 0 16px;
  margin-bottom: 20px;
  border-bottom: 1px solid var(--sp-border);
}

.topic-header h1 {
  margin: 0 0 4px;
  font-size: 22px;
  color: var(--sp-text-strong);
}

.topic-header p {
  margin: 0;
  font-size: 13px;
  line-height: 1.65;
  color: var(--sp-text-muted);
}

.topic-header__meta {
  flex-shrink: 0;
  font-size: 12.5px;
  color: var(--sp-text-muted);
}

.topic-header__meta strong {
  font-family: var(--sp-font-display-num);
  font-size: 16px;
  color: var(--sp-primary-dark);
}

.topic-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 18px;
}

.topic-card {
  display: flex;
  flex-direction: column;
  border: 1px solid var(--sp-border);
  border-radius: var(--sp-radius);
  background: var(--sp-surface);
  overflow: hidden;
  text-decoration: none;
  box-shadow: var(--sp-shadow-sm);
  transition: border-color 0.2s ease, box-shadow 0.2s ease, transform 0.2s ease;
}

.topic-card:hover {
  border-color: var(--sp-border-strong);
  box-shadow: var(--sp-shadow);
  transform: translateY(-2px);
}

.topic-card__cover {
  position: relative;
  aspect-ratio: 16 / 8;
  background: var(--sp-bg-warm);
  overflow: hidden;
}

.topic-card__cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  transition: transform 0.45s cubic-bezier(0.22, 0.61, 0.36, 1);
}

.topic-card:hover .topic-card__cover img {
  transform: scale(1.04);
}

.topic-card__cover-fallback {
  width: 100%;
  height: 100%;
  display: grid;
  place-items: center;
  font-size: 30px;
  font-weight: 700;
  color: var(--sp-primary-dark);
  background: var(--sp-bg-warm);
}

.topic-card__count {
  position: absolute;
  right: 10px;
  bottom: 10px;
  padding: 2px 9px;
  border-radius: 3px;
  background: rgba(25, 28, 30, 0.78);
  color: #f7f4ee;
  font-family: var(--sp-font-mono);
  font-size: 11.5px;
}

.topic-card__body {
  padding: 14px 16px 16px;
}

.topic-card__body h3 {
  margin: 0 0 6px;
  font-size: 16px;
  font-weight: 700;
  color: var(--sp-text-strong);
  transition: color var(--sp-transition);
}

.topic-card:hover .topic-card__body h3 {
  color: var(--sp-primary);
}

.topic-card__body p {
  margin: 0;
  font-size: 13px;
  line-height: 1.68;
  color: var(--sp-text-muted);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

@media (max-width: 1024px) {
  .topic-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 768px) {
  .topic-page {
    padding: var(--sp-gap) 16px var(--sp-gap-lg);
  }

  .topic-header {
    flex-direction: column;
    align-items: flex-start;
    gap: 8px;
  }

  .topic-grid {
    grid-template-columns: 1fr;
  }
}
</style>
