<script setup>
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { uploadImage } from '@/api/file'

const props = defineProps({
  modelValue: { type: String, default: '' },
  scene: { type: String, default: 'general' },
  placeholder: { type: String, default: '图片地址或点击上传本地图片（支持 jpg/png/webp/gif，≤ 5MB）' },
  shape: { type: String, default: 'cover' }, // 'cover' | 'avatar'
})

const emit = defineEmits(['update:modelValue'])

const ALLOWED_TYPES = ['image/jpeg', 'image/png', 'image/webp', 'image/gif']
const ALLOWED_EXT = /\.(jpe?g|png|webp|gif)$/i
const MAX_SIZE = 5 * 1024 * 1024

const fileInputRef = ref(null)
const uploading = ref(false)
const previewBroken = ref(false)

watch(
  () => props.modelValue,
  () => {
    previewBroken.value = false
  },
)

function triggerPick() {
  if (uploading.value) return
  fileInputRef.value?.click()
}

function handleInput(val) {
  emit('update:modelValue', val)
}

function handleClear() {
  emit('update:modelValue', '')
}

async function handleFileChange(event) {
  const input = event.target
  const file = input.files?.[0]
  // 允许连续选择同一文件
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
      emit('update:modelValue', res.url)
      ElMessage.success('图片上传成功')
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
  <div class="img-uploader">
    <div class="img-uploader__controls">
      <el-input
        :model-value="modelValue"
        :placeholder="placeholder"
        maxlength="255"
        clearable
        class="img-uploader__input"
        @update:model-value="handleInput"
      />
      <el-button type="primary" plain :loading="uploading" @click="triggerPick">
        {{ uploading ? '上传中…' : '上传图片' }}
      </el-button>
      <input
        ref="fileInputRef"
        type="file"
        accept="image/jpeg,image/png,image/webp,image/gif"
        class="img-uploader__file"
        @change="handleFileChange"
      />
    </div>

    <div v-if="modelValue" class="img-uploader__preview" :class="`img-uploader__preview--${shape}`">
      <img v-if="!previewBroken" :src="modelValue" alt="预览" @error="previewBroken = true" />
      <div v-else class="img-uploader__broken">图片无法加载，请检查地址或重新上传</div>
      <el-button link type="danger" size="small" class="img-uploader__remove" @click="handleClear">
        移除
      </el-button>
    </div>

    <p class="img-uploader__hint">支持上传本地图片（jpg / png / webp / gif，≤ 5MB），也可直接填写图片地址。</p>
  </div>
</template>

<style scoped>
.img-uploader {
  width: 100%;
}

.img-uploader__controls {
  display: flex;
  align-items: center;
  gap: 8px;
}

.img-uploader__input {
  flex: 1;
  min-width: 0;
}

.img-uploader__file {
  display: none;
}

.img-uploader__preview {
  display: inline-flex;
  align-items: flex-end;
  gap: 10px;
  margin-top: 10px;
}

.img-uploader__preview--cover img {
  width: 176px;
  height: 99px;
  object-fit: cover;
  border-radius: var(--sp-radius-sm);
  border: 1px solid var(--sp-border);
  background: var(--sp-bg);
}

.img-uploader__preview--avatar img {
  width: 68px;
  height: 68px;
  object-fit: cover;
  border-radius: 50%;
  border: 1px solid var(--sp-border);
  background: var(--sp-bg);
}

.img-uploader__broken {
  padding: 10px 14px;
  border-radius: var(--sp-radius-sm);
  border: 1px dashed var(--sp-border-strong);
  background: var(--sp-bg);
  font-size: 12px;
  color: var(--sp-text-muted);
}

.img-uploader__hint {
  margin: 6px 0 0;
  font-size: 12px;
  line-height: 1.5;
  color: var(--sp-text-faint);
}
</style>
