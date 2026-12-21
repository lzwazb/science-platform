<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { useNotificationStore } from '@/stores/notification'
import { useSiteStore } from '@/stores/site'
import {
  PRIMARY_NAV,
  ROLE_LABELS,
  buildPersonalItems,
  buildWorkspaceItems,
  primaryRoleLabel as pickRoleLabel,
} from '@/config/navigation'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const siteStore = useSiteStore()

/** 主导航（公共入口） */
const primaryNav = PRIMARY_NAV

/**
 * 判断某个导航项是否属于当前路径。
 *
 * <p>不用 RouterLink 自带的 router-link-exact-active / router-link-active：</p>
 * <ul>
 *   <li>exact 版在 /knowledge/3 这类详情页不命中，用户失去位置感；</li>
 *   <li>非 exact 版会让「首页」（路径 /）在所有页面都高亮，因为它是所有路径的前缀。</li>
 * </ul>
 * <p>所以这里显式判断，并对根路径单独处理。</p>
 */
function isActive(path) {
  if (path === '/') return route.path === '/'
  return route.path === path || route.path.startsWith(path + '/')
}

/** 取最高权限角色用于顶栏展示 */
const primaryRoleLabel = computed(() =>
  ROLE_LABELS[pickRoleLabel(userStore.roles)] || '',
)

/** 角色工作台菜单：按权限动态拼装，无权限的不出现 */
const workspaceItems = computed(() =>
  buildWorkspaceItems(userStore.roles, userStore.isLoggedIn),
)

/** 管理员与超管进后台布局；评审员进审核工作台；其余登录用户只有创作者中心 */
const isBackendStaff = computed(() => userStore.hasAnyRole(['ADMIN', 'SUPER_ADMIN']))
const isReviewer = computed(() => userStore.hasAnyRole(['REVIEWER']))

const workbenchPath = computed(() => {
  if (isBackendStaff.value) return '/admin/dashboard'
  if (isReviewer.value) return '/workbench/reviews/contributions'
  return null
})

const workbenchBase = computed(() => (isBackendStaff.value ? '/admin' : '/workbench'))

/** 个人菜单 */
const personalItems = computed(() =>
  buildPersonalItems(userStore.isLoggedIn, unreadCount.value),
)

/** 移动端抽屉 */
const drawerVisible = ref(false)

/** 未读消息数（与消息页共享同一份状态，标记已读后红点立即变化） */
const notificationStore = useNotificationStore()
const unreadCount = computed(() => notificationStore.unreadCount)

function refreshUnread() {
  if (!userStore.isLoggedIn) {
    notificationStore.reset()
    return
  }
  notificationStore.refresh()
}

/** 路由变化时刷新未读数（读完消息返回就能看到数字减少） */
watch(() => route.fullPath, refreshUnread)

/**
 * 平台名称是异步加载的，而 router 的 afterEach 在导航时就会写 document.title，
 * 那一刻 store 可能还没数据，标签页会停在默认名。
 * 这里在名称到位后补一次，保证首次进站时标题也是对的。
 */
watch(
  () => siteStore.name,
  (name) => {
    document.title = route.meta?.title ? `${route.meta.title} - ${name}` : name
  },
)

watch(drawerVisible, (open) => {
  // 抽屉打开时锁滚动，关闭时恢复
  document.body.style.overflow = open ? 'hidden' : ''
})

function go(path) {
  drawerVisible.value = false
  router.push(path)
}

async function handleLogout() {
  try {
    await ElMessageBox.confirm('确定要退出登录吗？', '退出登录', {
      confirmButtonText: '退出',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  drawerVisible.value = false
  userStore.logout()
  notificationStore.reset()
  router.push('/')
}

onMounted(() => {
  refreshUnread()
  // 平台名称等信息只需拉一次，供顶栏品牌与页脚使用
  siteStore.fetchSiteInfo()
})
</script>

<template>
  <div class="app-shell">
    <header class="app-header">
      <div class="app-header__inner">
        <!-- 品牌：松石深青星轨实底徽标 + 清晰标题 -->
        <RouterLink to="/" class="brand">
          <span class="brand__mark" aria-hidden="true">
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none">
              <circle cx="12" cy="12" r="8.5" stroke="currentColor" stroke-width="1.5" stroke-opacity="0.85" />
              <ellipse
                cx="12"
                cy="12"
                rx="9"
                ry="3.8"
                stroke="currentColor"
                stroke-width="1.4"
                transform="rotate(-28 12 12)"
              />
              <circle cx="12" cy="12" r="2.3" fill="#f0a868" />
            </svg>
          </span>
          <span class="brand__text">
            <strong :title="siteStore.name">{{ siteStore.name }}</strong>
          </span>
        </RouterLink>

        <!-- 桌面端主导航 -->
        <nav class="app-nav">
          <RouterLink
            v-for="item in primaryNav"
            :key="item.to"
            :to="item.to"
            class="app-nav__item"
            :class="{ 'app-nav__item--active': isActive(item.to) }"
          >
            {{ item.label }}
          </RouterLink>
        </nav>

        <!-- 右侧操作区：统一现代图标与胶囊视觉语言 -->
        <div class="app-actions">
          <template v-if="userStore.isLoggedIn">
            <RouterLink
              v-if="workbenchPath"
              :to="workbenchPath"
              class="app-actions__workspace"
              :class="{ 'app-actions__workspace--active': route.path.startsWith(workbenchBase) }"
            >
              <svg viewBox="0 0 16 16" width="14" height="14" fill="none" aria-hidden="true">
                <rect x="2" y="2" width="5" height="5" rx="1.2" stroke="currentColor" stroke-width="1.4" />
                <rect x="9" y="2" width="5" height="5" rx="1.2" stroke="currentColor" stroke-width="1.4" />
                <rect x="2" y="9" width="5" height="5" rx="1.2" stroke="currentColor" stroke-width="1.4" />
                <rect x="9" y="9" width="5" height="5" rx="1.2" stroke="currentColor" stroke-width="1.4" />
              </svg>
              <span>工作台</span>
            </RouterLink>
            <RouterLink
              v-else
              to="/creator/works"
              class="app-actions__workspace"
              :class="{ 'app-actions__workspace--active': route.path.startsWith('/creator') }"
            >
              <svg viewBox="0 0 16 16" width="14" height="14" fill="none" aria-hidden="true">
                <path
                  d="M11.3 2.4a1.4 1.4 0 0 1 2 2L5.6 12.1 2.5 13l.9-3.1 7.9-7.5Z"
                  stroke="currentColor"
                  stroke-width="1.4"
                  stroke-linejoin="round"
                />
              </svg>
              <span>创作者中心</span>
            </RouterLink>

            <!-- 消息铃铛图标按钮 -->
            <RouterLink
              to="/notifications"
              class="app-actions__bell-btn"
              :class="{ 'app-actions__bell-btn--active': route.path.startsWith('/notifications') }"
              title="站内消息"
              aria-label="站内消息"
            >
              <svg viewBox="0 0 18 18" width="17" height="17" fill="none" aria-hidden="true">
                <path
                  d="M9 2.5a4.5 4.5 0 0 0-4.5 4.5v2.4c0 .7-.3 1.4-.8 1.9l-.7.7h12l-.7-.7c-.5-.5-.8-1.2-.8-1.9V7A4.5 4.5 0 0 0 9 2.5Z"
                  stroke="currentColor"
                  stroke-width="1.45"
                  stroke-linejoin="round"
                />
                <path
                  d="M7.3 13.8a1.8 1.8 0 0 0 3.4 0"
                  stroke="currentColor"
                  stroke-width="1.45"
                  stroke-linecap="round"
                />
              </svg>
              <span v-if="unreadCount > 0" class="app-actions__dot">
                {{ unreadCount > 99 ? '99+' : unreadCount }}
              </span>
            </RouterLink>

            <!-- 一体化用户胶囊菜单 -->
            <el-dropdown trigger="click" placement="bottom-end">
              <span class="app-user__trigger">
                <el-avatar
                  :size="26"
                  :src="userStore.profile?.avatar || undefined"
                  class="app-user__avatar"
                >
                  {{ userStore.profile?.nickname?.charAt(0) || '?' }}
                </el-avatar>
                <span class="app-user__name">{{ userStore.profile?.nickname }}</span>
                <span v-if="primaryRoleLabel" class="app-user__role">{{ primaryRoleLabel }}</span>
                <svg class="app-user__chevron" viewBox="0 0 12 12" width="11" height="11" fill="none" aria-hidden="true">
                  <path d="M3 4.5 6 7.5l3-3" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round" />
                </svg>
              </span>
              <template #dropdown>
                <el-dropdown-menu>
                  <li class="app-menu__group">{{ primaryRoleLabel }}</li>
                  <el-dropdown-item
                    v-for="item in personalItems"
                    :key="item.to"
                    @click="go(item.to)"
                  >
                    {{ item.label }}
                    <el-badge
                      v-if="item.badge"
                      :value="item.badge"
                      :max="99"
                      class="app-menu__badge"
                    />
                  </el-dropdown-item>
                  <el-dropdown-item divided @click="handleLogout">退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>

          <template v-else>
            <RouterLink to="/login" class="app-actions__link">登录</RouterLink>
            <RouterLink to="/register" class="app-actions__link app-actions__link--primary">
              注册
            </RouterLink>
          </template>

          <!-- 移动端菜单按钮 -->
          <button
            type="button"
            class="app-actions__burger"
            aria-label="打开菜单"
            @click="drawerVisible = true"
          >
            <span />
            <span />
            <span />
          </button>
        </div>
      </div>
    </header>

    <main class="app-main">
      <RouterView />
    </main>

    <footer class="app-footer">
      <p>
        本科毕业设计 · 基于 Spring Boot + Vue 的{{ siteStore.name }}的设计与实现
        <template v-if="siteStore.contact">
          <span class="app-footer__sep">·</span>
          <span>联系邮箱：{{ siteStore.contact }}</span>
        </template>
      </p>
    </footer>

    <!-- 移动端抽屉菜单：把桌面端的全部入口按分组列出来 -->
    <el-drawer
      v-model="drawerVisible"
      direction="rtl"
      size="min(78%, 320px)"
      :with-header="false"
      class="mobile-drawer"
    >
      <div class="drawer">
        <div class="drawer__head">
          <el-avatar :size="30" :src="userStore.profile?.avatar || undefined">
            {{ userStore.profile?.nickname?.charAt(0) || '?' }}
          </el-avatar>
          <div class="drawer__user">
            <strong>{{ userStore.profile?.nickname || '未登录' }}</strong>
            <small>{{ primaryRoleLabel }}</small>
          </div>
          <button type="button" class="drawer__close" aria-label="关闭" @click="drawerVisible = false">
            ×
          </button>
        </div>

        <nav class="drawer__group">
          <p class="drawer__label">浏览</p>
          <button
            v-for="item in primaryNav"
            :key="item.to"
            type="button"
            class="drawer__item"
            :class="{ 'drawer__item--active': isActive(item.to) }"
            @click="go(item.to)"
          >
            {{ item.label }}
          </button>
        </nav>

        <nav v-if="workspaceItems.length" class="drawer__group">
          <p class="drawer__label">工作台</p>
          <button
            v-for="item in workspaceItems"
            :key="item.to"
            type="button"
            class="drawer__item"
            :class="{ 'drawer__item--active': isActive(item.to) }"
            @click="go(item.to)"
          >
            {{ item.label }}
          </button>
        </nav>

        <nav v-if="personalItems.length" class="drawer__group">
          <p class="drawer__label">我的</p>
          <button
            v-for="item in personalItems"
            :key="item.to"
            type="button"
            class="drawer__item"
            :class="{ 'drawer__item--active': isActive(item.to) }"
            @click="go(item.to)"
          >
            {{ item.label }}
            <span v-if="item.badge" class="drawer__badge">{{ item.badge }}</span>
          </button>
        </nav>

        <div class="drawer__foot">
          <button
            v-if="userStore.isLoggedIn"
            type="button"
            class="drawer__logout"
            @click="handleLogout"
          >
            退出登录
          </button>
          <template v-else>
            <button type="button" class="drawer__item" @click="go('/login')">登录</button>
            <button type="button" class="drawer__item drawer__item--primary" @click="go('/register')">
              注册
            </button>
          </template>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.app-shell {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
}

/* ---------- 顶栏：纯净暖白玻璃 + 顶部松石细眉线 + 现代分段导航 ---------- */

.app-header {
  position: sticky;
  top: 0;
  z-index: 20;
  background: rgba(255, 255, 255, 0.94);
  backdrop-filter: blur(16px);
  border-top: 2.5px solid var(--sp-primary);
  border-bottom: 1px solid var(--sp-border);
  box-shadow: 0 2px 10px rgba(25, 28, 30, 0.04);
}

.app-header__inner {
  width: 100%;
  margin: 0 auto;
  padding: 0 36px;
  height: var(--sp-header-height);
  display: flex;
  align-items: center;
  gap: 36px;
}

/* ---------- 品牌 ---------- */

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  text-decoration: none;
  color: var(--sp-text-strong);
  flex-shrink: 0;
}

.brand__mark {
  width: 30px;
  height: 30px;
  border-radius: 7px;
  background: linear-gradient(145deg, var(--sp-primary) 0%, var(--sp-primary-dark) 100%);
  color: #f7f4ee;
  display: grid;
  place-items: center;
  flex-shrink: 0;
  box-shadow: 0 2px 6px rgba(20, 89, 92, 0.24);
  transition: transform var(--sp-transition), box-shadow var(--sp-transition);
}

.brand:hover .brand__mark {
  transform: translateY(-1px);
  box-shadow: 0 4px 10px rgba(20, 89, 92, 0.3);
}

.brand__text {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}

.brand__text strong {
  font-family: var(--sp-font-serif);
  font-size: 15.5px;
  font-weight: 700;
  letter-spacing: 0.2px;
  color: var(--sp-text-strong);
  white-space: nowrap;
  display: block;
  max-width: 320px;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* ---------- 主导航：精致轻胶囊选中态，紧贴文字不悬空 ---------- */

.app-nav {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: 1;
  min-width: 0;
  overflow: hidden;
}

.app-nav__item {
  position: relative;
  display: inline-flex;
  align-items: center;
  height: 34px;
  padding: 0 14px;
  border-radius: 6px;
  font-size: 14px;
  font-weight: 500;
  color: var(--sp-text-muted);
  text-decoration: none;
  white-space: nowrap;
  transition:
    background var(--sp-transition),
    color var(--sp-transition);
}

.app-nav__item:hover {
  background: var(--sp-bg);
  color: var(--sp-text-strong);
}

.app-nav__item--active {
  background: var(--sp-primary-soft);
  color: var(--sp-primary-dark);
  font-weight: 600;
}

.app-nav__item--active:hover {
  background: var(--sp-primary-soft);
  color: var(--sp-primary-dark);
}

/* ---------- 右侧操作区 ---------- */

.app-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
  margin-left: auto;
}

.app-actions__workspace {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 34px;
  padding: 0 12px;
  border: 1px solid rgba(20, 89, 92, 0.2);
  border-radius: 6px;
  background: var(--sp-primary-softer);
  font-size: 13px;
  font-weight: 600;
  color: var(--sp-primary-dark);
  cursor: pointer;
  text-decoration: none;
  transition: all var(--sp-transition);
}

.app-actions__workspace:hover {
  background: var(--sp-primary-soft);
  border-color: var(--sp-primary);
}

.app-actions__workspace--active {
  background: var(--sp-primary);
  border-color: var(--sp-primary);
  color: #fff;
}

.app-actions__workspace--active:hover {
  background: var(--sp-primary-dark);
  border-color: var(--sp-primary-dark);
  color: #fff;
}

.app-actions__bell-btn {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: 6px;
  border: 1px solid transparent;
  color: var(--sp-text-muted);
  text-decoration: none;
  transition: all var(--sp-transition);
}

.app-actions__bell-btn:hover,
.app-actions__bell-btn--active {
  background: var(--sp-bg);
  border-color: var(--sp-border);
  color: var(--sp-primary-dark);
}

.app-actions__dot {
  position: absolute;
  top: 2px;
  right: 1px;
  min-width: 15px;
  height: 15px;
  padding: 0 4px;
  border-radius: 999px;
  background: var(--sp-accent);
  color: #fff;
  font-family: var(--sp-font-mono);
  font-size: 10px;
  font-weight: 700;
  line-height: 15px;
  text-align: center;
  box-shadow: 0 0 0 1.5px #fff;
}

.app-user__trigger {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 34px;
  cursor: pointer;
  outline: none;
  padding: 0 10px 0 4px;
  border-radius: 999px;
  border: 1px solid var(--sp-border);
  background: var(--sp-bg);
  transition: all var(--sp-transition);
}

.app-user__trigger:hover {
  border-color: var(--sp-border-strong);
  background: var(--sp-bg-warm);
}

.app-user__avatar {
  background: linear-gradient(135deg, var(--sp-primary) 0%, #24787c 100%) !important;
  color: #fff !important;
  font-size: 12px !important;
  font-weight: 600;
  flex-shrink: 0;
}

.app-user__name {
  font-size: 13px;
  font-weight: 600;
  color: var(--sp-text-strong);
  max-width: 84px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.app-user__role {
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--sp-surface);
  border: 1px solid var(--sp-border);
  font-size: 10.5px;
  font-weight: 500;
  color: var(--sp-text-muted);
  line-height: 1.4;
}

.app-user__chevron {
  color: var(--sp-text-faint);
  flex-shrink: 0;
}

.app-actions__link {
  display: inline-flex;
  align-items: center;
  height: 34px;
  padding: 0 14px;
  border-radius: 6px;
  font-size: 13px;
  font-weight: 500;
  color: var(--sp-text-strong);
  text-decoration: none;
  border: 1px solid var(--sp-border);
  background: var(--sp-surface);
  transition: all var(--sp-transition);
}

.app-actions__link:hover {
  border-color: var(--sp-primary);
  color: var(--sp-primary-dark);
}

.app-actions__link--primary {
  background: var(--sp-primary);
  border-color: var(--sp-primary);
  color: #fff;
}

.app-actions__link--primary:hover {
  background: var(--sp-primary-dark);
  border-color: var(--sp-primary-dark);
  color: #fff;
}

/* 汉堡按钮：桌面端隐藏 */
.app-actions__burger {
  display: none;
  flex-direction: column;
  justify-content: center;
  gap: 4px;
  width: 34px;
  height: 34px;
  padding: 0;
  border: 1px solid var(--sp-border);
  border-radius: var(--sp-radius-sm);
  background: #fff;
  cursor: pointer;
}

.app-actions__burger span {
  display: block;
  width: 15px;
  height: 1.5px;
  margin: 0 auto;
  background: var(--sp-text);
  border-radius: 1px;
}

/* 下拉菜单内的小组标题 */
.app-menu__group {
  display: block;
  padding: 8px 16px 4px;
  margin: 0;
  font-size: 11px;
  font-weight: 600;
  line-height: 1.4;
  letter-spacing: 0.6px;
  color: var(--sp-text-faint);
  cursor: default;
  user-select: none;
  list-style: none;
}

/* 分组之间加一条细分隔，替代原来「多一个灰项」的做法 */
.app-menu__group + li:not(.app-menu__group) {
  margin-top: 0;
}

.app-menu__badge {
  margin-left: 6px;
}

/* ---------- 主体与页脚 ---------- */

.app-main {
  flex: 1;
  width: 100%;
}

.app-footer {
  border-top: 1px solid var(--sp-border-strong);
  padding: 28px 24px 32px;
  text-align: center;
  font-size: 12px;
  color: var(--sp-text-muted);
  background: var(--sp-bg-warm);
}

.app-footer p {
  margin: 0;
}

.app-footer__sep {
  margin: 0 6px;
}

/* ---------- 移动端抽屉 ---------- */

.drawer {
  display: flex;
  flex-direction: column;
  height: 100%;
  gap: 4px;
  /* 菜单项多于一屏时可滚动，避免「退出登录」被挤出可视区 */
  overflow-y: auto;
  overscroll-behavior: contain;
}

.drawer__head {
  display: flex;
  align-items: center;
  gap: 10px;
  padding-bottom: 14px;
  margin-bottom: 6px;
  border-bottom: 1px solid var(--sp-border);
  /* 菜单滚动时头部（含关闭按钮）保持可见，否则滚到底部就找不到关闭入口 */
  position: sticky;
  top: 0;
  z-index: 1;
  background: var(--sp-surface);
}

.drawer__user {
  display: flex;
  flex-direction: column;
  line-height: 1.3;
  min-width: 0;
}

.drawer__user strong {
  font-size: 14px;
  color: var(--sp-text-strong);
}

.drawer__user small {
  font-size: 11px;
  color: var(--sp-text-faint);
}

.drawer__close {
  margin-left: auto;
  width: 30px;
  height: 30px;
  border: none;
  border-radius: 50%;
  background: transparent;
  font-size: 20px;
  line-height: 1;
  color: var(--sp-text-muted);
  cursor: pointer;
}

.drawer__close:hover {
  background: var(--sp-primary-soft);
}

.drawer__group {
  padding: 6px 0;
}

.drawer__label {
  margin: 0 0 4px;
  padding-left: 2px;
  font-size: 11px;
  letter-spacing: 0.8px;
  color: var(--sp-text-faint);
}

.drawer__item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 11px 10px;
  border: none;
  border-radius: var(--sp-radius-sm);
  background: transparent;
  font-size: 14px;
  color: var(--sp-text);
  text-align: left;
  cursor: pointer;
}

.drawer__item:hover,
.drawer__item:active {
  background: var(--sp-primary-soft);
  color: var(--sp-primary-dark);
}

.drawer__item--active {
  background: var(--sp-primary-soft);
  color: var(--sp-primary-dark);
  font-weight: 600;
}

.drawer__item--primary {
  justify-content: center;
  background: var(--sp-primary);
  color: #fff;
}

.drawer__item--primary:hover {
  background: var(--sp-primary-dark);
  color: #fff;
}

.drawer__badge {
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 9px;
  background: #f56c6c;
  color: #fff;
  font-size: 11px;
  line-height: 18px;
  text-align: center;
}

.drawer__foot {
  margin-top: auto;
  padding-top: 14px;
  border-top: 1px solid var(--sp-border);
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.drawer__logout {
  width: 100%;
  padding: 11px;
  border: 1px solid var(--sp-border);
  border-radius: var(--sp-radius-sm);
  background: #fff;
  font-size: 14px;
  color: #e5534b;
  cursor: pointer;
}

/* ==========================================================================
   响应式：窄屏收起主导航，改用抽屉
   ========================================================================== */

@media (max-width: 1024px) {
  .brand__text strong {
    max-width: 170px;
  }

  .app-nav__item {
    padding: 0 9px;
    font-size: 13px;
  }

  .app-user__role {
    display: none;
  }
}

@media (max-width: 860px) {
  .app-nav {
    display: none;
  }

  .brand {
    min-width: 0;
    flex: 1;
  }

  .brand__text {
    min-width: 0;
  }

  .brand__text strong {
    max-width: 100%;
  }

  .app-actions__workspace,
  .app-user__name,
  .app-user__role,
  .app-user__chevron {
    display: none;
  }

  .app-user__trigger {
    padding: 3px;
  }

  .app-actions__burger {
    display: flex;
  }

  .app-header__inner {
    gap: 12px;
    padding: 0 16px;
  }
}

@media (max-width: 375px) {
  .app-header__inner {
    padding: 0 12px;
  }

  .brand__text strong {
    font-size: 14px;
  }
}
</style>
