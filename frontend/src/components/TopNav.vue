<script setup lang="ts">
import { follow, githubUrl, modules, type ModuleId } from '../navigation'
import ThemeToggle from './ThemeToggle.vue'
import UiIcon from './UiIcon.vue'

defineProps<{ active: ModuleId; healthMs?: number; offline: boolean; busy: boolean }>()
defineEmits<{ probe: [] }>()

function home() {
  location.hash = 'posts'
  window.scrollTo(0, 0)
}
</script>

<template>
  <header class="topbar sticky top-0 z-20">
    <div class="mx-auto flex max-w-6xl flex-wrap items-center justify-between px-4 sm:px-6 lg:grid lg:grid-cols-[1fr_auto_1fr]">
      <div class="flex h-14 items-center">
        <button class="flex items-center gap-2.5 text-[17px] font-bold tracking-tight" @click="home">
          <span class="monogram grid size-8 place-items-center rounded-[10px] text-sm font-extrabold">LY</span>
          Lyon's Blog
        </button>
      </div>
      <nav aria-label="博客模块" class="module-tabs order-last flex w-full gap-1 overflow-x-auto pb-2 md:order-none md:w-auto md:rounded-full md:p-1">
        <a v-for="page in modules" :key="page.id" :href="'#' + page.id"
          class="tab-link flex flex-1 items-center justify-center gap-1.5 whitespace-nowrap rounded-full px-3 py-1.5 text-sm font-medium lg:px-4"
          :aria-current="active === page.id ? 'page' : undefined">
          <UiIcon :name="page.icon" class="size-4" />{{ page.label }}
        </a>
      </nav>
      <div class="flex items-center justify-end gap-1 sm:gap-2">
        <button class="pill probe-pill font-mono" :class="offline ? 'pill-error' : 'pill-ok'"
          :disabled="busy" :aria-busy="busy" title="探测 ECS 延迟" @click="$emit('probe')">
          <span class="pulse-dot"></span>
          <span v-if="offline">ECS · 离线</span>
          <span v-else-if="healthMs !== undefined">ECS · {{ Math.round(healthMs) }}ms</span>
          <span v-else>ECS · …</span>
        </button>
        <ThemeToggle />
        <a class="icon-button max-sm:hidden" :href="githubUrl" target="_blank" rel="noopener noreferrer" aria-label="GitHub">
          <UiIcon name="github" class="size-5" />
        </a>
        <a href="/admin" class="whitespace-nowrap px-1 py-2 text-xs text-muted hover:text-link" @click="follow">管理</a>
      </div>
    </div>
  </header>
</template>
