<script setup lang="ts">
import { computed } from 'vue'
import type { Post, Script } from '../api'
import { computeWeightedSpans, spanClasses, type Tier } from '../utils/bento'
import CoverArt from '../components/CoverArt.vue'
import PostMeta from '../components/PostMeta.vue'
import ScriptPanel from '../components/ScriptPanel.vue'
import TopologyDiagram from '../components/TopologyDiagram.vue'

const props = defineProps<{ posts: Post[]; scripts: Script[]; slug?: string }>()
const tiles = computed(() => computeWeightedSpans(props.posts))
const article = computed(() => props.posts.find(p => encodeURIComponent(p.slug) === props.slug))
const linkedScript = computed(() => props.scripts.find(s => s.slug === article.value?.scriptSlug))
const coverClasses: Record<Tier, string> = {
  hero: 'h-44 sm:col-span-5 sm:h-full sm:min-h-56',
  wide: 'h-36 sm:col-span-5 sm:h-full sm:min-h-44',
  major: 'h-40',
  compact: 'h-32',
  balanced: 'h-32',
}
</script>

<template>
  <article v-if="article" class="card overflow-hidden">
    <CoverArt :cover-key="article.coverKey" class="h-44 sm:h-60" />
    <div class="space-y-6 p-5 sm:p-7">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <a href="#posts" class="text-sm font-semibold text-link hover:underline">← 返回文章</a>
        <PostMeta :post="article" />
      </div>
      <h1 class="text-2xl font-bold leading-snug tracking-tight text-balance sm:text-[28px]">{{ article.title }}</h1>
      <p class="text-[15px] leading-7 text-muted">{{ article.excerpt }}</p>
      <section v-for="section in article.sections" :key="section.heading" class="space-y-3">
        <h2 class="text-lg font-bold">{{ section.heading }}</h2>
        <p v-if="section.paragraph" class="text-[15px] leading-7 text-code">{{ section.paragraph }}</p>
        <ul v-if="section.bullets?.length" class="list-disc space-y-2 pl-5 text-[15px] leading-7 text-code marker:text-link">
          <li v-for="bullet in section.bullets" :key="bullet">{{ bullet }}</li>
        </ul>
      </section>
      <TopologyDiagram v-if="article.includeTopology" />
      <ScriptPanel v-if="linkedScript" :key="linkedScript.slug" :script="linkedScript" inline />
    </div>
  </article>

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
