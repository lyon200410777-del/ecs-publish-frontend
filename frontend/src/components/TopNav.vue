<script setup lang="ts">
import { follow, modules, type ModuleId } from '../navigation'
import ThemeToggle from './ThemeToggle.vue'
import CelestialBody from './CelestialBody.vue'

defineProps<{ active: ModuleId }>()

// 浏览器把协议的默认端口表示为空串。管理接口的访问限制由公网 Nginx 执行。
const showAdmin = !['', '80', '443'].includes(location.port)
</script>

<template>
  <header class="topbar showcase-bar sticky top-0 z-20 xl:pointer-events-none xl:fixed xl:inset-x-0">
    <div class="mx-auto flex max-w-[1440px] items-center justify-between gap-2 px-3 sm:px-5 xl:max-w-none xl:justify-end xl:px-5 xl:pt-3">
      <nav aria-label="博客模块" class="module-tabs flex min-w-0 flex-1 items-center gap-1 overflow-x-auto py-1.5 xl:hidden">
        <a v-for="page in modules" :key="page.id" :href="'#' + page.id"
          class="flex flex-1 items-center justify-center gap-1.5 whitespace-nowrap border-b-2 px-2.5 py-2 text-sm font-medium transition-colors"
          :class="active === page.id ? 'border-[var(--orbit-1)] text-foreground' : 'border-transparent text-muted hover:text-foreground'"
          :aria-current="active === page.id ? 'page' : undefined">
          <CelestialBody :kind="page.id" class="size-[18px]" />{{ page.label }}
        </a>
      </nav>
      <div class="flex shrink-0 items-center gap-1.5 xl:pointer-events-auto">
        <ThemeToggle />
        <a v-if="showAdmin" href="/admin" class="whitespace-nowrap px-1.5 py-1.5 text-xs text-muted transition-colors hover:text-link" @click="follow">管理</a>
      </div>
    </div>
  </header>
</template>
