<script setup lang="ts">
import type { Post } from '../api'
import UiIcon from './UiIcon.vue'

defineProps<{ post: Post; pinned?: boolean }>()
</script>

<template>
  <div class="flex flex-wrap items-center gap-x-3 gap-y-1.5 text-xs text-muted">
    <span v-if="pinned" class="pill" :class="post.pillClass">
      <UiIcon name="pin" class="size-3.5 rotate-45" />置顶
    </span>
    <time class="flex items-center gap-1.5" :datetime="post.publishedAt">
      <UiIcon name="calendar" class="size-3.5" />{{ post.publishedAt }}
    </time>
    <span class="flex items-center gap-1.5"><UiIcon name="clock" class="size-3.5" />{{ post.readTime }}</span>
  </div>
</template>
