<script setup>
import { onBeforeUnmount, onMounted } from 'vue'
import { RouterView, useRoute, useRouter } from 'vue-router'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { useUserStore } from '@/stores/user'
import { useNotificationStore } from '@/stores/notification'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const notificationStore = useNotificationStore()

let syncing = false

async function syncAuthAcrossTabs() {
  if (syncing) return
  syncing = true
  try {
    const { changed, loggedIn } = await userStore.syncFromStorage()
    if (!changed) return

    if (loggedIn) {
      notificationStore.refresh()
      if (route.meta?.guestOnly) {
        router.replace('/')
      } else if (
        Array.isArray(route.meta?.roles) &&
        route.meta.roles.length > 0 &&
        !userStore.hasAnyRole(route.meta.roles)
      ) {
        router.replace('/')
      }
    } else {
      notificationStore.reset()
      if (route.meta?.requiresAuth) {
        router.replace({ path: '/login', query: { redirect: route.fullPath } })
      }
    }
  } finally {
    syncing = false
  }
}

function handleStorage(event) {
  if (event.key === null || event.key === 'token') {
    syncAuthAcrossTabs()
  }
}

function handleVisibilityChange() {
  if (document.visibilityState === 'visible') {
    syncAuthAcrossTabs()
  }
}

onMounted(() => {
  window.addEventListener('storage', handleStorage)
  document.addEventListener('visibilitychange', handleVisibilityChange)
})

onBeforeUnmount(() => {
  window.removeEventListener('storage', handleStorage)
  document.removeEventListener('visibilitychange', handleVisibilityChange)
})
</script>

<template>
  <el-config-provider :locale="zhCn">
    <RouterView />
  </el-config-provider>
</template>
