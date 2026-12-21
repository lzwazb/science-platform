<script setup>
import { nextTick, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { uploadImage } from '@/api/file'
import MarkdownRenderer from './MarkdownRenderer.vue'

const props = defineProps({
  modelValue: { type: String, default: '' },
  placeholder: { type: String, default: '支持 Markdown 图文排版，也兼容纯文本分段…' },
  rows: { type: Number, default: 12 },
  scene: { type: String, default: 'content' },
})

const emit = defineEmits(['update:modelValue'])

const ALLOWED_TYPES = ['image/jpeg', 'image/png', 'image/webp', 'image/gif']
const ALLOWED_EXT = /\.(jpe?g|png|webp|gif)$/i
const MAX_SIZE = 5 * 1024 * 1024

const mode = ref('edit') // 'edit' | 'preview' | 'split'
const textareaRef = ref(null)
const fileInputRef = ref(null)
const uploading = ref(false)

function updateValue(val) {
  emit('update:modelValue', val)
}

function insertText(before, after = '', placeholder = '') {
  const el = textareaRef.value
  const current = props.modelValue || ''
  if (!el) {
    updateValue(current + before + placeholder + after)
    return
  }
  const start = el.selectionStart ?? current.length
  const end = el.selectionEnd ?? current.length
  const selected = current.slice(start, end) || placeholder
  const next = current.slice(0, start) + before + selected + after + current.slice(end)
  updateValue(next)
  nextTick(() => {
    el.focus()
    const cursorStart = start + before.length
    const cursorEnd = cursorStart + selected.length
    el.setSelectionRange(cursorStart, cursorEnd)
  })
}

function triggerImageUpload() {
  if (uploading.value) return
  fileInputRef.value?.click()
}

async function handleImagePick(event) {
  const input = event.target
  const file = input.files?.[0]
  input.value = ''
  if (!file) return

  if (!ALLOWED_TYPES.includes(file.type) && !ALLOWED_EXT.test(file.name)) {
    ElMessage.warning('仅支持 jpg、png、webp、gif 格式的图片')
    return
  }
  if (file.size > MAX_SIZE) {
    ElMessage.warning('图片大小不能超过 5MB')
    return
  }

  uploading.value = true
  try {
    const res = await uploadImage(file, props.scene)
    if (res?.url) {
      const alt = file.name.replace(/\.[^.]+$/, '') || '插图'
      insertText(`\n![${alt}](${res.url})\n`)
      ElMessage.success('图片已插入正文')
    } else {
      ElMessage.error('上传成功但未返回图片地址')
    }
  } catch {
    // 错误已由请求拦截器统一提示
  } finally {
    uploading.value = false
  }
}
</script>

<template>
  <div class="md-editor">
    <div class="md-editor__toolbar">
      <div class="md-editor__tools">
        <el-button size="small" text @click="insertText('\n## ', '', '小节标题')">标题</el-button>
        <el-button size="small" text @click="insertText('**', '**', '加粗文字')">加粗</el-button>
        <el-button size="small" text @click="insertText('*', '*', '斜体文字')">斜体</el-button>
        <el-button size="small" text @click="insertText('\n- ', '', '列表项')">列表</el-button>
        <el-button size="small" text @click="insertText('\n> ', '', '引用内容')">引用</el-button>
        <el-button size="small" text @click="insertText('\n```\n', '\n```\n', '代码或公式')">
          代码块
        </el-button>
        <el-button
          size="small"
          type="primary"
          plain
          :loading="uploading"
          @click="triggerImageUpload"
        >
          {{ uploading ? '上传中…' : '插入图片' }}
        </el-button>
        <input
          ref="fileInputRef"
          type="file"
          accept="image/jpeg,image/png,image/webp,image/gif"
          class="md-editor__file"
          @change="handleImagePick"
        />
      </div>

      <el-radio-group v-model="mode" size="small">
        <el-radio-button value="edit">编辑</el-radio-button>
        <el-radio-button value="preview">预览</el-radio-button>
        <el-radio-button value="split">分屏</el-radio-button>
      </el-radio-group>
    </div>

    <div class="md-editor__body" :class="`md-editor__body--${mode}`">
      <textarea
        v-if="mode !== 'preview'"
        ref="textareaRef"
        :value="modelValue"
        :rows="rows"
        :placeholder="placeholder"
        class="md-editor__textarea"
        @input="(e) => updateValue(e.target.value)"
      />

      <div v-if="mode !== 'edit'" class="md-editor__preview">
        <MarkdownRenderer v-if="modelValue && modelValue.trim()" :content="modelValue" />
        <p v-else class="md-editor__empty">暂无内容，开始输入或插入图片后即可预览排版效果。</p>
      </div>
    </div>
  </div>
</template>

<style scoped>
.md-editor {
  width: 100%;
  border: 1px solid var(--sp-border-strong);
  border-radius: var(--sp-radius-sm);
  background: #fff;
  overflow: hidden;
}

.md-editor__toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 6px 10px;
  background: var(--sp-primary-softer);
  border-bottom: 1px solid var(--sp-border);
}

.md-editor__tools {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 2px;
}

.md-editor__file {
  display: none;
}

.md-editor__body {
  display: grid;
  grid-template-columns: 1fr;
}

.md-editor__body--split {
  grid-template-columns: 1fr 1fr;
}

.md-editor__textarea {
  width: 100%;
  min-height: 240px;
  padding: 12px 14px;
  border: none;
  outline: none;
  resize: vertical;
  font-family: inherit;
  font-size: 14px;
  line-height: 1.75;
  color: var(--sp-text);
  background: #fff;
}

.md-editor__body--split .md-editor__textarea {
  border-right: 1px solid var(--sp-border);
}

.md-editor__preview {
  min-height: 240px;
  max-height: 440px;
  overflow-y: auto;
  padding: 12px 16px;
  background: #fcfdff;
}

.md-editor__empty {
  margin: 0;
  font-size: 13px;
  color: var(--sp-text-faint);
}

@media (max-width: 768px) {
  .md-editor__body--split {
    grid-template-columns: 1fr;
  }

  .md-editor__body--split .md-editor__textarea {
    border-right: none;
    border-bottom: 1px solid var(--sp-border);
  }
}
</style>
