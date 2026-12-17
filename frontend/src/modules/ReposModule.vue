<script setup lang="ts">
import { computed } from 'vue'
import type { Repo } from '../api'
import { computeWeightedSpans, spanClasses } from '../utils/bento'
import { isSafeLink } from '../utils/markdown'
import UiIcon from '../components/UiIcon.vue'

const props = defineProps<{ repos: Repo[] }>()
const tiles = computed(() => computeWeightedSpans(props.repos))

function hasLink(repo: Repo) {
  return repo.visibility === 'public' && /^https?:\/\//i.test(repo.publicUrl) && isSafeLink(repo.publicUrl)
}
</script>

<template>
  <section class="grid grid-cols-1 gap-4 sm:grid-cols-12">
    <h1 class="sr-only">仓库</h1>
    <p v-if="!tiles.length" class="card p-6 text-muted sm:col-span-12">暂无仓库</p>
    <article v-for="{ item: repo, span, tier } in tiles" :key="repo.name"
      class="card flex min-w-0 flex-col gap-3 p-5" :class="[spanClasses[span], { 'sm:p-6': tier === 'hero' }]">
      <div class="flex flex-wrap items-center justify-between gap-2">
        <h2 class="flex min-w-0 items-center gap-2 font-mono font-bold" :class="tier === 'hero' ? 'text-xl' : 'text-base'">
          <UiIcon name="repo" class="size-5 shrink-0 text-muted" />
          <a v-if="hasLink(repo)" :href="repo.publicUrl" target="_blank" rel="noopener noreferrer"
            class="inline-flex items-center gap-1 text-link hover:underline">
            {{ repo.name }}<UiIcon name="external" class="shrink-0" />
          </a>
          <span v-else>{{ repo.name }}</span>
        </h2>
        <span v-if="repo.visibility === 'private'" class="pill pill-muted">
          <UiIcon name="lock" class="size-3" />Private
        </span>
        <span v-else class="pill pill-ok">Public</span>
      </div>
      <div class="flex flex-wrap items-center gap-2">
        <span v-if="repo.language" class="pill max-w-full whitespace-normal" :class="repo.pillClass || 'pill-muted'">{{ repo.language }}</span>
        <span class="text-sm font-semibold">{{ repo.role }}</span>
      </div>
      <p class="mb-1 text-sm leading-6 text-muted">{{ repo.description }}</p>
      <div class="sub-card mt-auto px-3.5 py-3 font-mono text-xs leading-5 text-code">{{ repo.architecture }}</div>
    </article>
  </section>
</template>
