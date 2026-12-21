<script setup>
import { reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { submitFeedback } from '@/api/interaction'
import { FEEDBACK_TYPE_LABELS } from '@/constants/dict'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  targetType: { type: String, required: true },
  targetId: { type: [Number, String], required: true },
  targetTitle: { type: String, default: '' },
})

const emit = defineEmits(['update:modelValue', 'submitted'])

const feedbackOptions = Object.entries(FEEDBACK_TYPE_LABELS).map(([value, label]) => ({
  value,
  label,
}))

const formRef = ref(null)
const submitting = ref(false)

const form = reactive({
  feedbackType: 'COPYRIGHT',
  description: '',
})

const rules = {
  feedbackType: [{ required: true, message: '请选择反馈类型', trigger: 'change' }],
  description: [
    {
      required: true,
      validator: (_rule, value, callback) => {
        if (!value || !value.trim()) {
          callback(new Error('请填写具体反馈说明'))
        } else {
          callback()
        }
      },
      trigger: 'blur',
    },
    { max: 1000, message: '反馈说明不能超过 1000 个字符', trigger: 'blur' },
  ],
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      form.feedbackType = 'COPYRIGHT'
      form.description = ''
      formRef.value?.clearValidate()
    }
  },
)

function close() {
  emit('update:modelValue', false)
}

async function handleSubmit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    await submitFeedback({
      targetType: props.targetType,
      targetId: Number(props.targetId),
      feedbackType: form.feedbackType,
      description: form.description.trim(),
    })
    ElMessage.success('反馈已提交，可在「个人中心 - 我的反馈」查看处理进度')
    emit('submitted')
    close()
  } catch {
    // 错误已由请求拦截器统一提示
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    title="内容反馈"
    width="min(540px, 92vw)"
    destroy-on-close
    @update:model-value="(val) => emit('update:modelValue', val)"
  >
    <p v-if="targetTitle" class="feedback-target">
      反馈对象：<strong>{{ targetTitle }}</strong>
    </p>
    <p v-if="targetType === 'ARTICLE'" class="feedback-note">
      提示：如发现文章正文存在科学性或事实错误，请使用页面内的「提交纠错 / 补充」进入评审与版本修订流程。
    </p>

    <el-form ref="formRef" :model="form" :rules="rules" label-width="84px">
      <el-form-item label="反馈类型" prop="feedbackType">
        <el-radio-group v-model="form.feedbackType" class="feedback-radios">
          <el-radio v-for="opt in feedbackOptions" :key="opt.value" :value="opt.value">
            {{ opt.label }}
          </el-radio>
        </el-radio-group>
      </el-form-item>

      <el-form-item label="反馈说明" prop="description">
        <el-input
          v-model="form.description"
          type="textarea"
          :rows="4"
          maxlength="1000"
          show-word-limit
          placeholder="请具体描述发现的问题（如版权线索、垃圾信息表现或改进建议），便于管理员核实处理"
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="close">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="handleSubmit">提交反馈</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.feedback-target {
  margin: 0 0 14px;
  padding: 8px 12px;
  border-radius: var(--sp-radius-sm);
  background: var(--sp-primary-softer);
  font-size: 13px;
  color: var(--sp-text-muted);
  line-height: 1.6;
}

.feedback-target strong {
  color: var(--sp-text-strong);
}

.feedback-note {
  margin: -6px 0 14px;
  padding: 7px 11px;
  border-radius: var(--sp-radius-sm);
  border: 1px solid var(--sp-border-light);
  background: var(--sp-bg-soft);
  font-size: 12px;
  line-height: 1.6;
  color: var(--sp-text-muted);
}

.feedback-radios {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 12px;
}
</style>
