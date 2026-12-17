<script setup lang="ts">
import { computed } from 'vue'
import type { Runtime } from '../api'
import { githubUrl } from '../navigation'
import UiIcon from './UiIcon.vue'

const props = defineProps<{
  healthMs?: number
  runtime?: Runtime
  history: number[]
  offline: boolean
  probing: boolean
}>()
defineEmits<{ probe: [] }>()

const stack = ['Docker', 'Bash', 'Nginx', 'Spring Boot', 'MySQL 8', 'Vue 3']
// 概览接口没有提交统计。这组色阶仅用于示意，不对应具体提交次数。
const activity = [
  0, 2, 0, 3, 1, 0, 2, 1, 3, 0, 2, 4,
  1, 0, 3, 4, 2, 1, 0, 3, 4, 2, 1, 3,
  0, 1, 2, 0, 3, 4, 1, 2, 1, 3, 4, 2,
  2, 0, 1, 2, 0, 2, 3, 0, 2, 4, 2, 1,
]

const points = computed(() => {
  const samples = props.history
  const max = Math.max(...samples, 1)
  const step = 250 / Math.max(samples.length - 1, 1)
  return samples.map((ms, index) => ({ x: 5 + step * index, y: 47 - ms / max * 40 }))
})
const line = computed(() => points.value.map(p => p.x + ',' + p.y).join(' '))
const lastPoint = computed(() => points.value.at(-1))
</script>

<template>
  <section class="card min-w-0 overflow-hidden">
    <div class="profile-cover h-20 px-4 py-3 flex items-start justify-end">
      <span class="pill font-mono tracking-wider" :class="offline ? 'pill-error' : 'pill-ok'">
        <span class="pulse-dot"></span>{{ offline ? 'OFFLINE' : 'ONLINE' }}
      </span>
    </div>
    <div class="px-4 pb-4">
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
      <ul class="mt-3 flex flex-wrap gap-1.5">
        <li v-for="tech in stack" :key="tech" class="pill pill-muted">{{ tech }}</li>
      </ul>
    </div>
  </section>

  <section class="card flex min-w-0 flex-col p-4">
    <div class="flex items-center justify-between gap-1">
      <h2 class="flex items-center gap-2 text-sm font-semibold">
        <UiIcon name="pulse" class="size-[18px] shrink-0 text-link" />ECS 2C2G 实时监控
      </h2>
      <button class="pill pill-c1 shrink-0" :aria-busy="probing" :disabled="probing" @click="$emit('probe')">
        {{ probing ? '探测中' : '探测' }}
      </button>
    </div>
    <div class="my-3 flex flex-1 items-center">
      <svg class="h-14 w-full text-link" role="img" aria-label="最近的请求延迟" viewBox="0 0 260 54" preserveAspectRatio="none">
        <defs>
          <linearGradient id="latency-fill" x1="0" y1="0" x2="0" y2="1">
            <stop stop-color="currentColor" stop-opacity=".24" />
            <stop offset="1" stop-color="currentColor" stop-opacity="0" />
          </linearGradient>
        </defs>
        <path d="M0 7H260M0 27H260M0 47H260" stroke="var(--border)" stroke-dasharray="3 4" />
        <template v-if="lastPoint">
          <polygon :points="'5,54 ' + line + ' ' + lastPoint.x + ',54'" fill="url(#latency-fill)" />
          <polyline :points="line" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round" />
          <circle :cx="lastPoint.x" :cy="lastPoint.y" r="5" fill="currentColor" opacity=".2" />
          <circle :cx="lastPoint.x" :cy="lastPoint.y" r="2.8" fill="currentColor" />
        </template>
      </svg>
    </div>
    <div class="flex flex-wrap justify-between gap-x-2 gap-y-1 font-mono text-[11px] text-muted">
      <span>/healthz <b>{{ healthMs === undefined ? '—' : Math.round(healthMs) + 'ms' }}</b></span>
      <span>MySQL <b>{{ runtime ? runtime.latencyMs.toFixed(2) + 'ms' : '—' }}</b></span>
      <span v-if="runtime">JVM 堆 <b>{{ runtime.memUsedMb.toFixed(1) }}/{{ runtime.memLimitMb }} MB</b></span>
      <span v-else-if="offline" class="text-error">探测失败</span>
    </div>
  </section>

  <section class="card min-w-0 p-4">
    <div class="flex items-center justify-between">
      <h2 class="text-sm font-semibold">提交活跃度</h2>
      <span class="text-xs text-muted">近 12 周</span>
    </div>
    <div class="mt-4 grid grid-cols-12 gap-1.5" role="img" aria-label="近 12 周提交活跃度示意图" title="提交活跃度示意图">
      <span v-for="(level, i) in activity" :key="i" class="aspect-square rounded-[4px]" :class="'heat-' + level"></span>
    </div>
  </section>
</template>
