<script setup lang="ts">
import type { Build, Release } from '../api'
import TopologyDiagram from '../components/TopologyDiagram.vue'
import UiIcon from '../components/UiIcon.vue'

defineProps<{ build: Build; releases: Release[] }>()

const statuses = {
  live: { label: 'LIVE', tone: 'pill-ok' },
  rolled_back: { label: 'ROLLED BACK', tone: 'pill-warn' },
  ok: { label: 'OK', tone: 'pill-c1' },
  failed: { label: 'FAILED', tone: 'pill-error' },
}
const timestamp = new Intl.DateTimeFormat('zh-CN', { dateStyle: 'medium', timeStyle: 'medium' })

function shortDigest(digest: string) {
  return digest.replace(/^sha256:/, '').slice(0, 12)
}
</script>

<template>
  <section class="space-y-6">
    <div class="card p-4 sm:p-5">
      <div class="mb-4 flex flex-wrap items-center justify-between gap-3">
        <h1 class="flex items-center gap-2 text-lg font-bold">
          <UiIcon name="workflow" class="size-5 text-link" />CI/CD 部署拓扑
        </h1>
        <span class="pill pill-ok font-mono"><span class="pulse-dot"></span>{{ build.version }}</span>
      </div>
      <TopologyDiagram />
    </div>
    <section>
      <h2 class="mb-3 text-base font-semibold">发布记录</h2>
      <!-- 发布记录按后端时间顺序展示，在线版本在同一行获得更多空间。 -->
      <div class="flex flex-wrap gap-4">
        <p v-if="!releases.length" class="card w-full p-6 text-muted">暂无发布记录</p>
        <article v-for="release in releases" :key="release.id" class="card flex min-w-0 flex-col gap-3 p-4"
          :class="release.status === 'live' ? 'flex-[1.5_1_18rem]' : 'flex-[1_1_15rem]'">
          <div class="flex flex-wrap items-center justify-between gap-2">
            <h3 class="font-mono font-bold">{{ release.version }}</h3>
            <span class="pill font-mono" :class="statuses[release.status].tone">{{ statuses[release.status].label }}</span>
          </div>
          <p v-if="release.note" class="text-sm leading-6 text-code">{{ release.note }}</p>
          <div class="mt-auto flex flex-wrap items-center gap-x-3 gap-y-1 font-mono text-xs text-muted">
            <span class="flex items-center gap-1"><UiIcon name="clock" class="size-3.5" />{{ release.durationSec }}s</span>
            <span v-if="release.imageDigest" :title="release.imageDigest">{{ shortDigest(release.imageDigest) }}</span>
            <time class="ml-auto" :datetime="release.deployedAt">{{ timestamp.format(new Date(release.deployedAt)) }}</time>
          </div>
        </article>
      </div>
    </section>
  </section>
</template>
