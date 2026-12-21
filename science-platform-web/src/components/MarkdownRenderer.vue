<script setup>
import { computed, reactive, watch } from 'vue'
import { parseMarkdown } from '@/utils/markdown'

/**
 * 安全 Markdown 渲染器：纯 Vue 模板 v-for 文本插值渲染，严禁 v-html 防 XSS。
 * 100% 向下兼容纯文本文章与作品。
 */
const props = defineProps({
  content: { type: String, default: '' },
})

const blocks = computed(() => parseMarkdown(props.content))

const brokenUrls = reactive({})
watch(
  () => props.content,
  () => {
    Object.keys(brokenUrls).forEach((k) => delete brokenUrls[k])
  },
)
</script>

<template>
  <div class="md-render">
    <template v-for="(block, idx) in blocks" :key="idx">
      <!-- 标题 -->
      <component
        :is="`h${block.level + 1}`"
        v-if="block.type === 'heading'"
        class="md-heading"
        :class="`md-heading--${block.level}`"
      >
        <template v-for="(tok, tIdx) in block.inlines" :key="tIdx">
          <strong v-if="tok.type === 'strong'">{{ tok.text }}</strong>
          <em v-else-if="tok.type === 'em'">{{ tok.text }}</em>
          <code v-else-if="tok.type === 'code'" class="md-inline-code">{{ tok.text }}</code>
          <a
            v-else-if="tok.type === 'link'"
            :href="tok.url"
            target="_blank"
            rel="noopener noreferrer"
            class="md-link"
          >
            {{ tok.text }}
          </a>
          <template v-else>{{ tok.text }}</template>
        </template>
      </component>

      <!-- 独立图片块 -->
      <figure v-else-if="block.type === 'image'" class="md-figure">
        <img
          v-if="!brokenUrls[block.url]"
          :src="block.url"
          :alt="block.alt || '插图'"
          loading="lazy"
          @error="brokenUrls[block.url] = true"
        />
        <div v-else class="md-img-fallback">
          图片暂不可用{{ block.alt ? `（${block.alt}）` : '' }}
        </div>
        <figcaption v-if="block.alt && !brokenUrls[block.url]">{{ block.alt }}</figcaption>
      </figure>

      <!-- 代码块 -->
      <pre v-else-if="block.type === 'code'" class="md-code-block"><code :data-lang="block.lang">{{ block.content }}</code></pre>

      <!-- 引用块 -->
      <blockquote v-else-if="block.type === 'blockquote'" class="md-quote">
        <p v-for="(line, lIdx) in block.lines" :key="lIdx">
          <template v-for="(tok, tIdx) in line" :key="tIdx">
            <strong v-if="tok.type === 'strong'">{{ tok.text }}</strong>
            <em v-else-if="tok.type === 'em'">{{ tok.text }}</em>
            <code v-else-if="tok.type === 'code'" class="md-inline-code">{{ tok.text }}</code>
            <a
              v-else-if="tok.type === 'link'"
              :href="tok.url"
              target="_blank"
              rel="noopener noreferrer"
              class="md-link"
            >
              {{ tok.text }}
            </a>
            <template v-else>{{ tok.text }}</template>
          </template>
        </p>
      </blockquote>

      <!-- 无序列表 -->
      <ul v-else-if="block.type === 'ul'" class="md-list">
        <li v-for="(item, iIdx) in block.items" :key="iIdx">
          <template v-for="(tok, tIdx) in item" :key="tIdx">
            <strong v-if="tok.type === 'strong'">{{ tok.text }}</strong>
            <em v-else-if="tok.type === 'em'">{{ tok.text }}</em>
            <code v-else-if="tok.type === 'code'" class="md-inline-code">{{ tok.text }}</code>
            <a
              v-else-if="tok.type === 'link'"
              :href="tok.url"
              target="_blank"
              rel="noopener noreferrer"
              class="md-link"
            >
              {{ tok.text }}
            </a>
            <img
              v-else-if="tok.type === 'image' && !brokenUrls[tok.url]"
              :src="tok.url"
              :alt="tok.alt || '插图'"
              class="md-inline-img"
              loading="lazy"
              @error="brokenUrls[tok.url] = true"
            />
            <span v-else-if="tok.type === 'image'" class="md-img-fallback md-img-fallback--inline">
              图片暂不可用{{ tok.alt ? `（${tok.alt}）` : '' }}
            </span>
            <template v-else>{{ tok.text }}</template>
          </template>
        </li>
      </ul>

      <!-- 有序列表 -->
      <ol v-else-if="block.type === 'ol'" class="md-list md-list--ordered">
        <li v-for="(item, iIdx) in block.items" :key="iIdx">
          <template v-for="(tok, tIdx) in item" :key="tIdx">
            <strong v-if="tok.type === 'strong'">{{ tok.text }}</strong>
            <em v-else-if="tok.type === 'em'">{{ tok.text }}</em>
            <code v-else-if="tok.type === 'code'" class="md-inline-code">{{ tok.text }}</code>
            <a
              v-else-if="tok.type === 'link'"
              :href="tok.url"
              target="_blank"
              rel="noopener noreferrer"
              class="md-link"
            >
              {{ tok.text }}
            </a>
            <img
              v-else-if="tok.type === 'image' && !brokenUrls[tok.url]"
              :src="tok.url"
              :alt="tok.alt || '插图'"
              class="md-inline-img"
              loading="lazy"
              @error="brokenUrls[tok.url] = true"
            />
            <span v-else-if="tok.type === 'image'" class="md-img-fallback md-img-fallback--inline">
              图片暂不可用{{ tok.alt ? `（${tok.alt}）` : '' }}
            </span>
            <template v-else>{{ tok.text }}</template>
          </template>
        </li>
      </ol>

      <!-- 分割线 -->
      <hr v-else-if="block.type === 'hr'" class="md-hr" />

      <!-- 普通段落 -->
      <p v-else class="md-paragraph">
        <template v-for="(tok, tIdx) in block.inlines" :key="tIdx">
          <strong v-if="tok.type === 'strong'">{{ tok.text }}</strong>
          <em v-else-if="tok.type === 'em'">{{ tok.text }}</em>
          <code v-else-if="tok.type === 'code'" class="md-inline-code">{{ tok.text }}</code>
          <a
            v-else-if="tok.type === 'link'"
            :href="tok.url"
            target="_blank"
            rel="noopener noreferrer"
            class="md-link"
          >
            {{ tok.text }}
          </a>
          <img
            v-else-if="tok.type === 'image'"
            :src="tok.url"
            :alt="tok.alt || '插图'"
            class="md-inline-img"
            loading="lazy"
          />
          <template v-else>{{ tok.text }}</template>
        </template>
      </p>
    </template>
  </div>
</template>

<style scoped>
.md-render {
  font-size: 16px;
  line-height: 1.98;
  color: var(--sp-text);
  word-break: break-word;
}

.md-heading {
  margin: 28px 0 14px;
  font-family: var(--sp-font-serif);
  color: var(--sp-text-strong);
  line-height: 1.42;
  font-weight: 700;
}

.md-heading--1 {
  font-size: 22px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--sp-border);
}

.md-heading--2 {
  font-size: 19px;
}

.md-heading--3 {
  font-size: 16.5px;
}

.md-paragraph {
  margin: 0 0 18px;
  white-space: pre-wrap;
}

.md-paragraph:last-child {
  margin-bottom: 0;
}

.md-quote {
  margin: 20px 0;
  padding: 12px 18px;
  border-left: 3px solid var(--sp-accent);
  background: #faf8f3;
  border-radius: 0 var(--sp-radius-sm) var(--sp-radius-sm) 0;
  color: var(--sp-text-muted);
}

.md-quote p {
  margin: 0 0 6px;
}

.md-quote p:last-child {
  margin-bottom: 0;
}

.md-list {
  margin: 14px 0 18px;
  padding-left: 22px;
}

.md-list li {
  margin-bottom: 7px;
  line-height: 1.85;
}

.md-code-block {
  margin: 18px 0;
  padding: 14px 16px;
  border-radius: var(--sp-radius-sm);
  background: #f5f2ea;
  border: 1px solid var(--sp-border);
  overflow-x: auto;
  font-family: var(--sp-font-mono);
  font-size: 13px;
  line-height: 1.65;
  color: var(--sp-text-strong);
}

.md-inline-code {
  padding: 1px 6px;
  border-radius: 3px;
  background: #f2ede2;
  color: var(--sp-primary-dark);
  font-family: var(--sp-font-mono);
  font-size: 0.88em;
}

.md-link {
  color: var(--sp-primary-dark);
  text-decoration: underline;
  text-underline-offset: 3px;
}

.md-hr {
  margin: 26px 0;
  border: none;
  border-top: 1px solid var(--sp-border-strong);
}

.md-figure {
  margin: 22px 0;
  text-align: center;
}

.md-figure img {
  max-width: 100%;
  height: auto;
  border-radius: var(--sp-radius-sm);
  border: 1px solid var(--sp-border);
  display: block;
  margin: 0 auto;
}

.md-figure figcaption {
  margin-top: 8px;
  font-size: 12px;
  color: var(--sp-text-faint);
}

.md-inline-img {
  max-width: 100%;
  height: auto;
  border-radius: var(--sp-radius-sm);
  margin: 8px 0;
  display: block;
}

.md-img-fallback {
  padding: 18px 14px;
  border-radius: var(--sp-radius-sm);
  border: 1px dashed var(--sp-border-strong);
  background: var(--sp-bg);
  font-size: 12.5px;
  color: var(--sp-text-muted);
  text-align: center;
}

.md-img-fallback--inline {
  display: inline-block;
  padding: 4px 10px;
  margin: 4px 0;
}
</style>
