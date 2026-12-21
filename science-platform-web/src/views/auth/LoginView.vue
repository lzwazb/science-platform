<script setup>
import { computed, onBeforeUnmount, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const portalRef = ref(null)
const formRef = ref(null)
const submitting = ref(false)

// 银河封面 -> 登录表单交互状态
const isHovered = ref(false)
const isFocused = ref(false)
const isPinned = ref(false)
const forceCover = ref(false)
let leaveTimer = null

const form = reactive({
  username: '',
  password: '',
})

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}

const isRevealed = computed(() => {
  if (forceCover.value) return false
  return (
    isHovered.value ||
    isFocused.value ||
    isPinned.value ||
    submitting.value ||
    Boolean(form.username.trim() || form.password)
  )
})

function handleMouseEnter() {
  if (leaveTimer) {
    clearTimeout(leaveTimer)
    leaveTimer = null
  }
  if (!forceCover.value) {
    isHovered.value = true
  }
}

function handleMouseLeave() {
  if (leaveTimer) clearTimeout(leaveTimer)
  leaveTimer = setTimeout(() => {
    isHovered.value = false
    forceCover.value = false
    leaveTimer = null
  }, 240)
}

function handleFocusIn() {
  if (!forceCover.value) {
    isFocused.value = true
  }
}

function handleFocusOut(event) {
  const nextTarget = event.relatedTarget
  if (!portalRef.value || !nextTarget || !portalRef.value.contains(nextTarget)) {
    isFocused.value = false
  }
}

function handleRevealClick() {
  forceCover.value = false
  isPinned.value = true
}

function handleCollapseToGalaxy() {
  isPinned.value = false
  isFocused.value = false
  isHovered.value = false
  forceCover.value = true
  if (document.activeElement instanceof HTMLElement) {
    document.activeElement.blur()
  }
}

onBeforeUnmount(() => {
  if (leaveTimer) clearTimeout(leaveTimer)
})

// 演示账号，方便答辩现场快速切换角色
const demoAccounts = [
  { username: 'user01', label: '普通用户' },
  { username: 'creator01', label: '创作者' },
  { username: 'reviewer01', label: '评审员' },
  { username: 'admin01', label: '管理员' },
  { username: 'superadmin', label: '超级管理员' },
]

function fillDemo(account) {
  forceCover.value = false
  isPinned.value = true
  form.username = account.username
  form.password = '123456'
}

async function handleSubmit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    const user = await userStore.login({ username: form.username.trim(), password: form.password })
    ElMessage.success(`欢迎回来，${user.nickname}`)
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    router.replace(redirect)
  } catch {
    // 错误提示已由 request.js 统一处理
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="auth-page">
    <div
      ref="portalRef"
      class="auth-portal"
      :class="{ 'is-revealed': isRevealed }"
      @mouseenter="handleMouseEnter"
      @mouseleave="handleMouseLeave"
      @focusin="handleFocusIn"
      @focusout="handleFocusOut"
    >
      <!-- 登录表单层 -->
      <div class="auth-card" :aria-hidden="!isRevealed">
        <button
          v-if="!submitting"
          type="button"
          class="auth-card__collapse"
          title="返回银河封面"
          aria-label="返回银河封面"
          @click="handleCollapseToGalaxy"
        >
          <svg viewBox="0 0 24 24" width="15" height="15" fill="none">
            <path
              d="M12 3.5l1.85 5.45L19.5 10.8l-5.65 1.85L12 18.1l-1.85-5.45L4.5 10.8l5.65-1.85L12 3.5z"
              stroke="currentColor"
              stroke-width="1.6"
              stroke-linejoin="round"
            />
          </svg>
        </button>

        <header class="auth-card__head">
          <span class="auth-card__mark" aria-hidden="true">
            <svg viewBox="0 0 24 24" width="22" height="22" fill="none">
              <circle cx="12" cy="12" r="8.5" stroke="currentColor" stroke-width="1.5" stroke-opacity="0.85" />
              <ellipse cx="12" cy="12" rx="9" ry="3.8" stroke="currentColor" stroke-width="1.4" transform="rotate(-28 12 12)" />
              <circle cx="12" cy="12" r="2.3" fill="#f0a868" />
            </svg>
          </span>
          <h1>登录账号</h1>
          <p>科普知识共创与创意传播平台</p>
        </header>

        <el-form
          ref="formRef"
          :model="form"
          :rules="rules"
          label-position="top"
          size="large"
          @keyup.enter="handleSubmit"
        >
          <el-form-item label="用户名" prop="username">
            <el-input v-model="form.username" placeholder="请输入用户名" autocomplete="username" clearable />
          </el-form-item>
          <el-form-item label="密码" prop="password">
            <el-input
              v-model="form.password"
              type="password"
              placeholder="请输入密码"
              autocomplete="current-password"
              show-password
            />
          </el-form-item>

          <el-button
            type="primary"
            class="auth-card__submit"
            :loading="submitting"
            @click="handleSubmit"
          >
            登录
          </el-button>
        </el-form>

        <div class="auth-card__footer">
          <span>还没有账号？</span>
          <RouterLink to="/register">立即注册</RouterLink>
        </div>

        <el-divider content-position="left">
          <span class="auth-card__divider">演示账号（密码均为 123456）</span>
        </el-divider>
        <div class="demo-list">
          <el-tag
            v-for="account in demoAccounts"
            :key="account.username"
            class="demo-list__item"
            type="info"
            effect="plain"
            @click="fillDemo(account)"
          >
            {{ account.username }} · {{ account.label }}
          </el-tag>
        </div>
      </div>

      <!-- 银河星空封面层 -->
      <div
        class="galaxy-cover"
        role="button"
        :tabindex="isRevealed ? -1 : 0"
        aria-label="移入或点击银河封面进入登录界面"
        @click="handleRevealClick"
        @keydown.enter.prevent="handleRevealClick"
        @keydown.space.prevent="handleRevealClick"
      >
        <img
          src="/images/login-galaxy.jpg"
          alt="银河星空"
          class="galaxy-cover__img"
          draggable="false"
        />
        <div class="galaxy-cover__scrim" aria-hidden="true" />
        <div class="galaxy-cover__frame" aria-hidden="true" />

        <div class="galaxy-cover__top">
          <span class="galaxy-cover__plate">MILKY WAY · PLATE 01</span>
          <span class="galaxy-cover__emblem" aria-hidden="true">
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none">
              <circle cx="12" cy="12" r="8.5" stroke="currentColor" stroke-width="1.5" stroke-opacity="0.88" />
              <ellipse cx="12" cy="12" rx="9" ry="3.8" stroke="currentColor" stroke-width="1.35" transform="rotate(-28 12 12)" />
              <circle cx="12" cy="12" r="2.2" fill="#f0b272" />
            </svg>
          </span>
        </div>

        <div class="galaxy-cover__bottom">
          <p class="galaxy-cover__kicker">科普知识共创与创意传播平台</p>
          <h2 class="galaxy-cover__title">探索星河 · 共创科学</h2>
          <p class="galaxy-cover__desc">在浩瀚知识星海之中，汇聚严谨科普与灵感表达</p>
          <div class="galaxy-cover__hint">
            <span class="galaxy-cover__pulse" aria-hidden="true" />
            <span>移入鼠标，开启登录</span>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.auth-page {
  min-height: calc(100vh - var(--sp-header-height));
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 36px 20px;
  background: var(--sp-bg);
}

.auth-portal {
  position: relative;
  width: 100%;
  max-width: 440px;
  min-height: 556px;
  border-radius: 12px;
  overflow: hidden;
  background: #0b161b;
  box-shadow:
    0 22px 48px -16px rgba(10, 24, 28, 0.36),
    0 6px 16px rgba(10, 24, 28, 0.14);
  transition:
    box-shadow 0.52s cubic-bezier(0.22, 1, 0.36, 1),
    background-color 0.4s ease;
}

.auth-portal.is-revealed {
  background: var(--sp-surface);
  box-shadow: var(--sp-shadow);
}

/* 登录表单层 */
.auth-card {
  position: relative;
  z-index: 1;
  min-height: 556px;
  padding: 30px 32px 26px;
  background: var(--sp-surface);
  border: 1px solid var(--sp-border);
  border-top: 3px solid var(--sp-primary);
  border-radius: 12px;
  opacity: 0;
  transform: translateY(14px) scale(0.985);
  pointer-events: none;
  transition:
    opacity 0.46s cubic-bezier(0.22, 1, 0.36, 1) 0.06s,
    transform 0.56s cubic-bezier(0.22, 1, 0.36, 1) 0.04s;
}

.auth-portal.is-revealed .auth-card {
  opacity: 1;
  transform: translateY(0) scale(1);
  pointer-events: auto;
}

.auth-card__collapse {
  position: absolute;
  top: 14px;
  right: 14px;
  width: 30px;
  height: 30px;
  display: grid;
  place-items: center;
  border: 1px solid var(--sp-border-light);
  border-radius: 7px;
  background: var(--sp-bg-soft);
  color: var(--sp-text-muted);
  cursor: pointer;
  transition: border-color 0.18s ease, color 0.18s ease, background-color 0.18s ease;
}

.auth-card__collapse:hover {
  border-color: var(--sp-primary);
  color: var(--sp-primary-dark);
  background: var(--sp-primary-soft);
}

.auth-card__head {
  text-align: center;
  margin-bottom: 22px;
}

.auth-card__mark {
  display: inline-grid;
  place-items: center;
  width: 42px;
  height: 42px;
  margin-bottom: 12px;
  border-radius: 9px;
  background: linear-gradient(145deg, var(--sp-primary) 0%, var(--sp-primary-dark) 100%);
  color: #f7f4ee;
  box-shadow: 0 3px 10px rgba(20, 89, 92, 0.22);
}

.auth-card__head h1 {
  margin: 0 0 6px;
  font-size: 22px;
  color: var(--sp-text-strong);
}

.auth-card__head p {
  margin: 0;
  font-size: 13px;
  color: var(--sp-text-muted);
}

.auth-card__submit {
  width: 100%;
  margin-top: 4px;
}

.auth-card__footer {
  margin-top: 16px;
  text-align: center;
  font-size: 13px;
  color: var(--sp-text-muted);
}

.auth-card__footer a {
  margin-left: 4px;
  color: var(--sp-primary-dark);
  text-decoration: none;
  font-weight: 600;
}

.auth-card__divider {
  font-size: 12px;
  color: var(--sp-text-faint);
}

.demo-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.demo-list__item {
  cursor: pointer;
  transition: border-color 0.18s ease, color 0.18s ease;
}

.demo-list__item:hover {
  border-color: var(--sp-primary);
  color: var(--sp-primary-dark);
}

/* 银河星空封面层 */
.galaxy-cover {
  position: absolute;
  inset: 0;
  z-index: 2;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding: 24px 26px 26px;
  cursor: pointer;
  user-select: none;
  opacity: 1;
  transform: scale(1);
  filter: blur(0);
  transition:
    opacity 0.52s cubic-bezier(0.22, 1, 0.36, 1),
    transform 0.65s cubic-bezier(0.22, 1, 0.36, 1),
    filter 0.5s ease;
}

.auth-portal.is-revealed .galaxy-cover {
  opacity: 0;
  transform: scale(1.09);
  filter: blur(8px);
  pointer-events: none;
}

.galaxy-cover__img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center;
  animation: galaxy-drift 22s ease-in-out infinite alternate;
}

@keyframes galaxy-drift {
  0% {
    transform: scale(1.01) translate3d(0, 0, 0);
  }
  100% {
    transform: scale(1.07) translate3d(-4px, -6px, 0);
  }
}

.galaxy-cover__scrim {
  position: absolute;
  inset: 0;
  background: linear-gradient(
    180deg,
    rgba(7, 17, 22, 0.44) 0%,
    rgba(7, 17, 22, 0.08) 38%,
    rgba(7, 17, 22, 0.24) 64%,
    rgba(7, 17, 22, 0.82) 100%
  );
  pointer-events: none;
}

.galaxy-cover__frame {
  position: absolute;
  inset: 12px;
  border: 1px solid rgba(255, 255, 255, 0.16);
  border-radius: 8px;
  pointer-events: none;
}

.galaxy-cover__top,
.galaxy-cover__bottom {
  position: relative;
  z-index: 1;
}

.galaxy-cover__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.galaxy-cover__plate {
  font-family: var(--sp-font-display-num);
  font-size: 11px;
  letter-spacing: 0.14em;
  color: rgba(242, 238, 229, 0.78);
}

.galaxy-cover__emblem {
  display: inline-grid;
  place-items: center;
  width: 32px;
  height: 32px;
  border-radius: 8px;
  background: rgba(15, 42, 47, 0.56);
  border: 1px solid rgba(255, 255, 255, 0.18);
  color: #f6f2ea;
  backdrop-filter: blur(6px);
}

.galaxy-cover__bottom {
  color: #f7f4ec;
}

.galaxy-cover__kicker {
  margin: 0 0 6px;
  font-size: 12px;
  letter-spacing: 0.06em;
  color: rgba(240, 189, 130, 0.92);
}

.galaxy-cover__title {
  margin: 0 0 8px;
  font-size: 24px;
  font-weight: 700;
  letter-spacing: 0.03em;
  line-height: 1.3;
  color: #ffffff;
  text-shadow: 0 2px 14px rgba(0, 0, 0, 0.45);
}

.galaxy-cover__desc {
  margin: 0 0 18px;
  font-size: 13px;
  line-height: 1.6;
  color: rgba(239, 236, 228, 0.8);
}

.galaxy-cover__hint {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 7px 14px;
  border-radius: 999px;
  background: rgba(16, 41, 46, 0.62);
  border: 1px solid rgba(255, 255, 255, 0.22);
  backdrop-filter: blur(8px);
  font-size: 12.5px;
  font-weight: 500;
  color: #f8f5ee;
  letter-spacing: 0.03em;
}

.galaxy-cover__pulse {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #f0b272;
  box-shadow: 0 0 0 0 rgba(240, 178, 114, 0.65);
  animation: star-pulse 2.2s ease-out infinite;
}

@keyframes star-pulse {
  0% {
    box-shadow: 0 0 0 0 rgba(240, 178, 114, 0.65);
  }
  70% {
    box-shadow: 0 0 0 7px rgba(240, 178, 114, 0);
  }
  100% {
    box-shadow: 0 0 0 0 rgba(240, 178, 114, 0);
  }
}

@media (max-width: 768px) {
  .auth-page {
    padding: var(--sp-gap) 16px var(--sp-gap-lg);
  }

  .auth-portal,
  .auth-card {
    min-height: 528px;
  }

  .auth-card {
    padding: 26px 22px 22px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .galaxy-cover__img,
  .galaxy-cover__pulse {
    animation: none;
  }

  .auth-portal,
  .auth-card,
  .galaxy-cover {
    transition-duration: 0.01ms;
  }
}
</style>
