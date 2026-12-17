<script setup lang="ts">
import { defineAsyncComponent, onUnmounted } from 'vue'
import PublicShowcase from './PublicShowcase.vue'
import { pathname, syncPath } from './navigation'

// 只有进入管理路径才调用加载器，前台首屏不预取后台组件和样式。
const AdminConsole = defineAsyncComponent(() => import('./admin/AdminConsole.vue'))
window.addEventListener('popstate', syncPath)
onUnmounted(() => window.removeEventListener('popstate', syncPath))
</script>

<template>
  <AdminConsole v-if="/^\/admin(?:\/|$)/.test(pathname)" />
  <PublicShowcase v-else />
</template>
