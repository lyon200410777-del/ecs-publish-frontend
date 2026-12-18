<script setup lang="ts">
import { watch } from 'vue'
import { fetchPost, type Post } from '../api'
import { useResource } from '../useResource'
import CoverArt from './CoverArt.vue'
import PostMeta from './PostMeta.vue'
import MarkdownView from './MarkdownView.vue'
import ScriptDetail from './ScriptDetail.vue'
import TopologyDiagram from './TopologyDiagram.vue'

const props = defineProps<{ slug: string; version: string }>()
const emit = defineEmits<{ visited: [post: Post] }>()
const { data: article, error, load } = useResource(() => fetchPost(props.slug))
watch(article, post => { if (post) emit('visited', post) })
</script>

<template>
  <article class="card overflow-hidden">
    <CoverArt v-if="article" :cover-key="article.coverKey" class="h-44 sm:h-60" />
    <div class="space-y-6 p-5 sm:p-7">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <a href="#posts" class="text-sm font-semibold text-link hover:underline">← 返回文章</a>
        <PostMeta v-if="article" :post="article" />
      </div>
      <template v-if="article">
        <h1 class="text-2xl font-bold leading-snug tracking-tight text-balance sm:text-[28px]">{{ article.title }}</h1>
        <p v-if="article.excerpt" class="text-[15px] leading-7 text-muted">{{ article.excerpt }}</p>
        <p v-if="article.includeTopology" class="flex flex-wrap items-center gap-x-2 gap-y-1 text-[13px] text-muted">
          本站构建版本的标签示例
          <code class="text-link">release-v{{ version }}</code>
          <span aria-label="对应镜像标签">→</span>
          <code class="text-code">{{ version }}</code>
        </p>
        <MarkdownView :source="article.contentMd" />
        <TopologyDiagram v-if="article.includeTopology" />
        <ScriptDetail v-if="article.scriptSlug" :key="article.scriptSlug" :slug="article.scriptSlug" inline />
      </template>
      <p v-else-if="error" role="alert" class="text-sm text-muted">
        文章暂时不可用 <button class="ml-2 text-link" @click="load">重试</button>
      </p>
      <p v-else role="status" class="text-sm text-muted">正在加载文章…</p>
    </div>
  </article>
</template>
