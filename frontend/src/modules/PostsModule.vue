<script setup lang="ts">
import { computed } from 'vue'
import type { Post, PostActivity, PostCard } from '../api'
import { computeWeightedSpans } from '../utils/bento'
import PostMeta from '../components/PostMeta.vue'
import PostReader from '../components/PostReader.vue'
import ArticleActivity from '../components/ArticleActivity.vue'

const props = defineProps<{ posts: PostCard[]; slug?: string; version: string; activity: PostActivity }>()
defineEmits<{ visited: [post: Post] }>()
const tiles = computed(() => computeWeightedSpans(props.posts))
</script>

<template>
  <PostReader v-if="slug" :key="slug" :slug="slug" :version="version" @visited="$emit('visited', $event)" />

  <section v-else>
    <h2 class="mb-3 text-xs font-medium tracking-[0.14em] text-muted">全部文章</h2>
    <p v-if="!tiles.length" class="text-sm text-muted">暂无文章</p>
    <ol v-else>
      <li v-for="({ item: post, tier }, index) in tiles" :key="post.slug"
        class="relative grid grid-cols-[22px_minmax(0,1fr)] gap-x-4">
        <span v-if="index < tiles.length - 1" class="meridian-line" aria-hidden="true"></span>
        <span class="star-node mt-6 justify-self-center" :class="{ 'is-hero': tier === 'hero' }" aria-hidden="true"></span>
        <a :href="'#posts/' + encodeURIComponent(post.slug)"
          class="cosmic-row group flex min-w-0 flex-col gap-2.5 py-5 pr-3 pl-2 sm:pl-3"
          :class="{ 'is-last': index === tiles.length - 1 }">
          <div class="flex items-start justify-between gap-3">
            <PostMeta :post="post" :pinned="tier === 'hero'" />
            <span class="font-mono text-xs font-semibold text-muted/50 tabular-nums" aria-hidden="true">{{ String(index + 1).padStart(2, '0') }}</span>
          </div>
          <h3 class="font-bold leading-[1.42] tracking-tight transition-colors group-hover:text-link"
            :class="tier === 'hero' ? 'text-xl sm:text-[23px] text-balance' : 'text-lg sm:text-[19px] text-pretty'">{{ post.title }}</h3>
          <p class="max-w-[68ch] text-sm leading-[1.8] text-muted" :class="{ 'line-clamp-3': tier !== 'hero' }">{{ post.excerpt }}</p>
          <span class="inline-flex items-center gap-1 pt-0.5 text-xs font-semibold text-link opacity-80 transition-opacity group-hover:opacity-100">
            阅读全文 <span class="inline-block transition-transform group-hover:translate-x-1" aria-hidden="true">→</span>
          </span>
        </a>
      </li>
    </ol>

    <div class="hidden sm:block xl:hidden">
      <div class="section-divider mt-8 mb-7" aria-hidden="true"></div>
      <ArticleActivity class="activity-bare max-w-[380px]" :activity="activity" />
    </div>
  </section>
</template>
