<script setup lang="ts">
import type { PostCard } from '../api'
import UiIcon from './UiIcon.vue'

defineProps<{ post: PostCard; pinned?: boolean }>()
</script>

<template>
  <div class="flex flex-wrap items-center gap-x-3 gap-y-1.5 text-xs text-muted">
    <span v-if="pinned" class="pill" :class="post.pillClass || 'pill-c1'">
      <UiIcon name="pin" class="size-3.5 rotate-45" />置顶
    </span>
    <time class="flex items-center gap-1.5" :datetime="post.publishedAt ?? post.createdAt">
      <UiIcon name="calendar" class="size-3.5" />{{ (post.publishedAt ?? post.createdAt).slice(0, 10) }}
    </time>
    <span class="flex items-center gap-1.5"><UiIcon name="eye" class="size-3.5" />{{ post.viewCount }} 次浏览</span>
  </div>
</template>
