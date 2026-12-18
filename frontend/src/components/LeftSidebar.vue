<script setup lang="ts">
import type { PostActivity } from '../api'
import { githubUrl } from '../navigation'
import UiIcon from './UiIcon.vue'
import ArticleActivity from './ArticleActivity.vue'

defineProps<{ activity: PostActivity }>()
const stack = ['Docker', 'Bash', 'Nginx', 'Spring Boot', 'MySQL 8', 'Vue 3']
</script>

<template>
  <section class="card min-w-0 overflow-hidden">
    <div class="profile-cover h-20"></div>
    <div class="@container px-4 pb-4">
      <div class="relative -mt-8 flex items-end justify-between">
        <div class="avatar-ring w-14 h-14">
          <span class="grid size-full place-items-center rounded-full text-lg font-extrabold tracking-tight">LY</span>
        </div>
        <a :href="githubUrl" target="_blank" rel="noopener noreferrer" class="primary-button translate-y-3">
          GitHub <UiIcon name="external" class="size-3.5" />
        </a>
      </div>
      <div class="mt-3 flex items-center gap-2">
        <h2 class="text-xl font-bold tracking-tight">Lyon</h2>
        <span class="pill pill-c1">Linux Ops</span>
      </div>
      <p class="mt-1 text-[13px] text-muted">@lyon200410777-del · Ubuntu 24.04</p>
      <ul class="mt-3 grid grid-cols-3 gap-1 @xs:flex @xs:flex-wrap">
        <li v-for="tech in stack" :key="tech" class="pill pill-muted px-1">{{ tech }}</li>
      </ul>
    </div>
  </section>

  <ArticleActivity :activity="activity" />
</template>
