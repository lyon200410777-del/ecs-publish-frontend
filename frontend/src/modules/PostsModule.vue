<script setup lang="ts">
import { computed } from 'vue'
import type { Post, PostCard } from '../api'
import { computeWeightedSpans, spanClasses, type Tier } from '../utils/bento'
import CoverArt from '../components/CoverArt.vue'
import PostMeta from '../components/PostMeta.vue'
import PostReader from '../components/PostReader.vue'

const props = defineProps<{ posts: PostCard[]; slug?: string; version: string }>()
defineEmits<{ visited: [post: Post] }>()
const tiles = computed(() => computeWeightedSpans(props.posts))
const coverClasses: Record<Tier, string> = {
  hero: 'h-44 sm:col-span-5 sm:h-full sm:min-h-56',
  wide: 'h-36 sm:col-span-5 sm:h-full sm:min-h-44',
  major: 'h-40',
  compact: 'h-32',
  balanced: 'h-32',
}
</script>

<template>
  <PostReader v-if="slug" :key="slug" :slug="slug" :version="version" @visited="$emit('visited', $event)" />

  <section v-else class="grid grid-cols-1 gap-4 sm:grid-cols-12">
    <h1 class="sr-only">文章</h1>
    <p v-if="!tiles.length" class="card p-6 text-muted sm:col-span-12">暂无文章</p>
    <a v-for="{ item: post, span, tier } in tiles" :key="post.slug" :href="'#posts/' + encodeURIComponent(post.slug)"
      class="card post-card group min-w-0 overflow-hidden" :aria-label="post.title"
      :class="[spanClasses[span], { 'sm:grid sm:grid-cols-12': span === 12 }]">
      <CoverArt :cover-key="post.coverKey" :class="coverClasses[tier]" />
      <div class="flex min-w-0 flex-col justify-center gap-2.5 p-5" :class="{ 'sm:col-span-7 sm:p-6': span === 12 }">
        <PostMeta :post="post" :pinned="tier === 'hero'" />
        <h2 class="font-bold leading-[1.48] tracking-tight transition-colors group-hover:text-link"
          :class="tier === 'hero' ? 'text-xl text-balance sm:text-[22px]' : 'text-[17px] text-pretty'">{{ post.title }}</h2>
        <p class="text-[13px] leading-[1.8] text-muted" :class="{ 'line-clamp-3': span !== 12 }">{{ post.excerpt }}</p>
      </div>
    </a>
  </section>
</template>
