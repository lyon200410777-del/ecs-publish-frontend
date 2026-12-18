<script setup lang="ts">
import { computed } from 'vue'
import type { Repo } from '../api'
import { computeWeightedSpans } from '../utils/bento'
import { isSafeLink } from '../utils/markdown'
import UiIcon from '../components/UiIcon.vue'

const props = defineProps<{ repos: Repo[] }>()
const tiles = computed(() => computeWeightedSpans(props.repos))

function hasLink(repo: Repo) {
  return repo.visibility === 'public' && /^https?:\/\//i.test(repo.publicUrl) && isSafeLink(repo.publicUrl)
}

function routeParts(architecture: string) {
  return architecture.split(/\s*(→|↔)\s*/).filter(Boolean)
}
</script>

<template>
  <section>
    <h2 class="mb-3 text-xs font-medium tracking-[0.14em] text-muted">仓库列表</h2>
    <p v-if="!tiles.length" class="text-sm text-muted">暂无仓库</p>
    <ol v-else>
      <li v-for="({ item: repo, tier }, index) in tiles" :id="'repo-' + repo.name" :key="repo.name"
        class="relative grid scroll-mt-24 grid-cols-[22px_minmax(0,1fr)] gap-x-4">
        <span v-if="index < tiles.length - 1" class="meridian-line" aria-hidden="true"></span>
        <span class="star-node mt-6 justify-self-center" :class="{ 'is-hero': tier === 'hero' }" aria-hidden="true"></span>
        <article class="cosmic-row flex min-w-0 flex-col gap-2.5 py-5 pr-3 pl-2 sm:pl-3"
          :class="{ 'is-last': index === tiles.length - 1 }">
          <div class="flex flex-wrap items-center gap-x-3 gap-y-1.5">
            <h3 class="flex min-w-0 items-center gap-2 font-mono font-bold tracking-tight"
              :class="tier === 'hero' ? 'text-xl' : 'text-[17px]'">
              <UiIcon name="repo" class="size-[18px] shrink-0 text-link" />
              <a v-if="hasLink(repo)" :href="repo.publicUrl" target="_blank" rel="noopener noreferrer"
                class="inline-flex items-center gap-1 text-link hover:underline">
                {{ repo.name }}<UiIcon name="external" class="size-3.5 shrink-0" />
              </a>
              <span v-else>{{ repo.name }}</span>
            </h3>
            <span v-if="repo.visibility === 'private'" class="pill pill-muted">
              <UiIcon name="lock" class="size-3" />Private
            </span>
            <span v-else class="pill pill-ok">Public</span>
            <span v-if="repo.language" class="pill max-w-full whitespace-normal" :class="repo.pillClass || 'pill-muted'">{{ repo.language }}</span>
            <span class="text-sm font-semibold text-code">{{ repo.role }}</span>
          </div>
          <p class="max-w-[72ch] text-sm leading-[1.75] text-muted">{{ repo.description }}</p>
          <p v-if="repo.architecture"
            class="mt-0.5 flex flex-wrap items-center gap-x-2 gap-y-1 border-l-2 border-line/80 pl-3 font-mono text-xs leading-6 text-code">
            <span v-for="(part, i) in routeParts(repo.architecture)" :key="i"
              :class="part === '→' || part === '↔' ? 'text-link/80' : ''">{{ part }}</span>
          </p>
        </article>
      </li>
    </ol>
  </section>
</template>
