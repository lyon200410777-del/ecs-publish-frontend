<script setup lang="ts">
import { computed, onUnmounted, watch } from 'vue'
import ThemeToggle from '../components/ThemeToggle.vue'
import UiIcon from '../components/UiIcon.vue'
import { follow, navigate, pathname } from '../navigation'
import { admin, endSession, loginPath, user, type User } from './client'
import { useAction } from './useAction'
import AdminLogin from './AdminLogin.vue'
import AdminDashboard from './AdminDashboard.vue'
import AdminPosts from './AdminPosts.vue'
import AdminScripts from './AdminScripts.vue'
import AdminRepos from './AdminRepos.vue'
import AdminMonitor from './AdminMonitor.vue'
import AdminOps from './AdminOps.vue'
import './admin.css'

const pages = [
  { path: '/admin', title: '概览', icon: 'pulse', view: AdminDashboard },
  { path: '/admin/posts', title: '文章', icon: 'article', view: AdminPosts },
  { path: '/admin/scripts', title: '脚本', icon: 'terminal', view: AdminScripts },
  { path: '/admin/repos', title: '仓库', icon: 'repo', view: AdminRepos },
  { path: '/admin/monitor', title: '监控日志', icon: 'eye', view: AdminMonitor },
  { path: '/admin/ops', title: '运维与安全', icon: 'lock', view: AdminOps },
] as const
const page = computed(() => pages.find(item => item.path === pathname.value))
const { busy, error, run } = useAction()
let disposed = false

function checkSession() {
  return run(async () => {
    const account = await admin<User>('/me')
    if (!disposed && pathname.value !== loginPath) user.value = account
  })
}

function logout() {
  return run(async () => {
    await admin('/logout', 'POST')
    endSession()
  })
}

watch(pathname, path => {
  if (path === loginPath || !/^\/admin(?:\/|$)/.test(path)) return
  if (!page.value) return navigate('/admin', true)
  // 路由切换后清掉上一次会话检查的错误，登录成功的页面不应再显示原先的 401。
  error.value = ''
  if (!user.value) void checkSession()
}, { immediate: true })
onUnmounted(() => {
  disposed = true
  user.value = undefined
})
</script>

<template>
  <div class="admin aurora-bg min-h-screen">
    <header class="topbar sticky top-0 z-20">
      <div class="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-x-3 px-4 sm:px-6">
        <a class="flex h-14 items-center gap-2.5 text-[17px] font-bold tracking-tight" href="/" @click="follow" title="返回博客">
          管理台
        </a>
        <nav v-if="page && user" aria-label="管理模块"
          class="module-tabs order-last flex w-full gap-1 overflow-x-auto pb-2 md:order-none md:w-auto md:rounded-full md:p-1">
          <a v-for="item in pages" :key="item.path" :href="item.path" :aria-current="item === page ? 'page' : undefined"
            class="tab-link flex flex-1 items-center justify-center gap-1.5 whitespace-nowrap rounded-full px-2.5 py-1.5 text-sm font-medium lg:px-4"
            @click="follow">
            <UiIcon :name="item.icon" class="hidden size-4 sm:block" />{{ item.title }}
          </a>
        </nav>
        <div class="flex items-center gap-2 text-xs text-muted sm:gap-3">
          <a href="/" class="hover:text-link" @click="follow">返回博客</a>
          <ThemeToggle />
          <template v-if="user && page">
            <span class="hidden max-w-24 truncate font-mono lg:block">{{ user.username }}</span>
            <button class="hover:text-link" :disabled="busy" @click="logout">退出</button>
          </template>
        </div>
      </div>
    </header>
    <main class="mx-auto max-w-6xl space-y-5 px-4 py-6 sm:px-6 sm:py-8">
      <AdminLogin v-if="pathname === loginPath" />
      <template v-else>
        <div v-if="error" class="card flex items-center justify-between gap-2 p-4 text-sm text-error" role="alert">
          {{ error }}
          <button class="secondary" @click="user ? logout() : checkSession()">重试</button>
        </div>
        <component :is="page.view" v-if="page && user" />
        <p v-else-if="busy" class="py-12 text-center text-sm text-muted" role="status">正在验证会话…</p>
      </template>
    </main>
  </div>
</template>
