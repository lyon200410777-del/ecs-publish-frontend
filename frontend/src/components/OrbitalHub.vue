<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { githubUrl, modules, serverNodes, type ModuleId } from '../navigation'
import CelestialBody from './CelestialBody.vue'
import SpaceStation from './SpaceStation.vue'
import UiIcon from './UiIcon.vue'

const props = defineProps<{
  active: ModuleId
  counts: { posts: number; scripts: number; repos: number }
}>()

// 左上角 1/4 圆星盘：圆心贴合 (0, 0)、核心半径 256、模块行星弧轨半径 316、天体基准半径 42。
const ORBIT_R = 316
const SAT_R = 42
const DEG = Math.PI / 180
const slots = [
  { angle: 13, scale: 0.98 },
  { angle: 35, scale: 0.72 },
  { angle: 57, scale: 0.72 },
  { angle: 79, scale: 0.72 },
]
const bio = ['记录服务器部署与运维脚本，', '顺带留一份后端日常。'] as const
const stack = ['Linux', 'Bash', 'Docker', 'Nginx', 'Java 21', 'Spring Boot', 'MySQL 8', 'Vue 3']

// 静止的 8 颗技术栈星点：错落排在四颗模块行星外侧空档，不公转也不随鼠标乱跑。
const techStars = [
  { name: 'Nginx', x: 312, y: 168, size: 7, tone: 2 },
  { name: 'Docker', x: 318, y: 214, size: 8, tone: 1 },
  { name: 'Java 21', x: 232, y: 258, size: 9, tone: 0 },
  { name: 'Spring Boot', x: 298, y: 294, size: 8, tone: 3 },
  { name: 'Linux', x: 222, y: 304, size: 9, tone: 0 },
  { name: 'Bash', x: 116, y: 344, size: 8, tone: 1 },
  { name: 'MySQL 8', x: 192, y: 348, size: 8, tone: 2 },
  { name: 'Vue 3', x: 288, y: 344, size: 7, tone: 3 },
] as const

const activeIndex = computed(() => Math.max(0, modules.findIndex(page => page.id === props.active)))
const stats = computed(() => [
  { label: '文章', value: props.counts.posts },
  { label: '脚本', value: props.counts.scripts },
  { label: '仓库', value: props.counts.repos },
])

// 直接驱动 4 颗模块行星的 transform/opacity，避免每帧触发 Vue 重渲染。
const satEls = ref<HTMLElement[]>([])
const satBodyEls = ref<HTMLElement[]>([])
const satTagEls = ref<HTMLElement[]>([])

const satStates = modules.map((_, i) => {
  const slot = (i - activeIndex.value + modules.length) % modules.length
  return {
    angle: slots[slot].angle,
    vel: 0,
    target: slots[slot].angle,
    scale: slots[slot].scale,
    sVel: 0,
    stiff: [62, 50, 44, 39][slot],
    hover: false,
    swayA: 0.42 + i * 0.13,
    swayR: 0.51 + i * 0.15,
  }
})

function slotOf(index: number) {
  return (index - activeIndex.value + modules.length) % modules.length
}

function clamp(v: number, lo: number, hi: number) {
  return v < lo ? lo : v > hi ? hi : v
}

function renderStatic() {
  satStates.forEach((s, i) => {
    const slot = slotOf(i)
    s.angle = s.target = slots[slot].angle
    s.vel = s.sVel = 0
    s.scale = slots[slot].scale
    const rad = s.angle * DEG
    const x = ORBIT_R * Math.cos(rad)
    const y = ORBIT_R * Math.sin(rad)
    const visR = SAT_R * s.scale
    const el = satEls.value[i]
    const body = satBodyEls.value[i]
    const tag = satTagEls.value[i]
    if (el) { el.style.transform = `translate3d(${x}px, ${y}px, 0)`; el.style.opacity = '1'; el.style.zIndex = slot === 0 ? '30' : '15' }
    if (body) body.style.transform = `scale(${s.scale})`
    if (tag) tag.style.transform = `translate3d(-50%, ${visR + 5}px, 0)`
  })
}

watch(activeIndex, () => {
  satStates.forEach((s, i) => {
    const slot = slotOf(i)
    s.target = slots[slot].angle
    s.stiff = [64, 50, 44, 39][slot]
  })
  if (typeof matchMedia === 'function' && (matchMedia('(prefers-reduced-motion: reduce)').matches || !matchMedia('(min-width: 80rem)').matches)) {
    renderStatic()
  }
})

let raf = 0
let last = 0
let elapsed = 0

function tick(now: number) {
  raf = requestAnimationFrame(tick)
  const dt = last ? Math.min(0.05, (now - last) / 1000) : 0.016
  last = now
  elapsed += dt
  const wave = clamp(elapsed / 1.2, 0, 1)

  satStates.forEach((s, i) => {
    const slot = slotOf(i)
    const primary = slot === 0
    const acc = (s.target - s.angle) * s.stiff - s.vel * 11.6
    s.vel += acc * dt
    s.angle += s.vel * dt

    const wantScale = primary ? 0.98 : (s.hover ? 0.82 : 0.72)
    const sAcc = (wantScale - s.scale) * 85 - s.sVel * 13
    s.sVel += sAcc * dt
    s.scale += s.sVel * dt

    const speedFrac = clamp(Math.abs(s.vel) / 180, 0, 1)
    const sling = primary ? speedFrac * 14 : -speedFrac * 12
    const hoverLift = !primary && s.hover ? 6 : 0
    const swayAngle = Math.sin(elapsed * s.swayA + i * 1.7) * 0.55 * wave
    const swayRadius = Math.cos(elapsed * s.swayR + i * 2.3) * 1.8 * wave
    const rad = (s.angle + swayAngle) * DEG
    const r = ORBIT_R + sling + hoverLift + swayRadius
    const x = r * Math.cos(rad)
    const y = r * Math.sin(rad)
    const visR = SAT_R * s.scale

    const el = satEls.value[i]
    const body = satBodyEls.value[i]
    const tag = satTagEls.value[i]
    if (el) {
      el.style.transform = `translate3d(${x}px, ${y}px, 0)`
      el.style.opacity = String(primary ? 1 : 1 - speedFrac * 0.22)
      el.style.zIndex = primary ? '30' : (speedFrac > 0.25 ? '8' : '15')
    }
    if (body) body.style.transform = `scale(${s.scale})`
    if (tag) tag.style.transform = `translate3d(-50%, ${visR + 5}px, 0)`
  })
}

let mqReduce: MediaQueryList | undefined
let mqWide: MediaQueryList | undefined
let initialized = false

function syncLoop() {
  cancelAnimationFrame(raf)
  raf = 0
  last = 0
  if (mqReduce?.matches || !mqWide?.matches) {
    renderStatic()
    initialized = true
    return
  }
  if (!initialized) {
    renderStatic()
    initialized = true
  }
  if (document.hidden) return
  raf = requestAnimationFrame(tick)
}

onMounted(() => {
  mqReduce = matchMedia('(prefers-reduced-motion: reduce)')
  mqWide = matchMedia('(min-width: 80rem)')
  syncLoop()
  mqReduce.addEventListener('change', syncLoop)
  mqWide.addEventListener('change', syncLoop)
  document.addEventListener('visibilitychange', syncLoop)
})

onUnmounted(() => {
  cancelAnimationFrame(raf)
  mqReduce?.removeEventListener('change', syncLoop)
  mqWide?.removeEventListener('change', syncLoop)
  document.removeEventListener('visibilitychange', syncLoop)
})
</script>

<template>
  <section aria-label="个人简介与模块导航" class="min-w-0">
    <div class="relative hidden h-[378px] w-[384px] select-none xl:block">
      <svg class="pointer-events-none absolute inset-0 overflow-visible" width="384" height="378" viewBox="0 0 384 378" fill="none"
        aria-hidden="true">
        <defs>
          <linearGradient id="hub-rim" x1="1" y1="0" x2="0" y2="1">
            <stop offset="0" style="stop-color: var(--orbit-1); stop-opacity: 0.75" />
            <stop offset="0.52" style="stop-color: var(--orbit-2); stop-opacity: 0.2" />
            <stop offset="1" style="stop-color: var(--orbit-2); stop-opacity: 0.7" />
          </linearGradient>
          <linearGradient id="hub-orbit" x1="1" y1="0" x2="0" y2="1">
            <stop offset="0" style="stop-color: var(--orbit-1); stop-opacity: 0.68" />
            <stop offset="1" style="stop-color: var(--orbit-2); stop-opacity: 0.18" />
          </linearGradient>
        </defs>
        <path d="M263 0A263 263 0 0 1 0 263" stroke="url(#hub-rim)" stroke-width="1.5" />
        <path d="M316 0A316 316 0 0 1 0 316" stroke="url(#hub-orbit)" stroke-width="1.4" stroke-dasharray="4 6" />
        <path class="hub-comet" d="M316 0A316 316 0 0 1 0 316" pathLength="100" stroke="var(--orbit-1)"
          stroke-width="2.2" stroke-linecap="round" style="filter: drop-shadow(0 0 4px var(--orbit-1))" />
      </svg>

      <div class="hub-quad absolute left-0 top-0 z-10 flex size-[256px] flex-col items-start rounded-br-full pl-6 pt-7">
        <a href="#posts" class="text-orbit rounded-md font-mono text-[13px] font-bold tracking-[0.04em] transition-opacity hover:opacity-85 focus-visible:outline-offset-4" aria-label="返回首页">
          Linux 运维 · Java 后端
        </a>
        <p class="hub-bio mt-4 text-[12px] leading-[1.75]">
          <span v-for="line in bio" :key="line" class="block">{{ line }}</span>
        </p>
        <dl class="mt-4 flex items-baseline text-[11.5px] text-muted">
          <div v-for="stat in stats" :key="stat.label" class="hub-stat flex items-baseline gap-1">
            <dt class="order-last">{{ stat.label }}</dt>
            <dd class="text-orbit text-[14px] font-bold tabular-nums">{{ stat.value }}</dd>
          </div>
        </dl>
        <a :href="githubUrl" target="_blank" rel="noopener noreferrer"
          class="hub-github mt-4 inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-[11px] font-semibold">
          <UiIcon name="github" class="size-3" />GitHub
        </a>
      </div>

      <nav aria-label="博客模块">
        <a v-for="(page, i) in modules" :key="page.id" :ref="el => { if (el) satEls[i] = el as HTMLElement }"
          :href="'#' + page.id" class="sat" :class="['sat-' + page.id, { 'is-primary': activeIndex === i }]"
          :aria-current="activeIndex === i ? 'page' : undefined" :aria-label="page.label"
          @pointerenter="satStates[i].hover = true" @pointerleave="satStates[i].hover = false">
          <span :ref="el => { if (el) satBodyEls[i] = el as HTMLElement }" class="sat-body">
            <CelestialBody :kind="page.id" />
          </span>
          <span :ref="el => { if (el) satTagEls[i] = el as HTMLElement }" class="sat-tag" aria-hidden="true">{{ page.label }}</span>
        </a>
      </nav>

      <ul aria-label="技术栈">
        <li v-for="tech in techStars" :key="tech.name"
          class="tech-star" :class="'tone-' + tech.tone"
          :style="{ left: tech.x + 'px', top: tech.y + 'px' }">
          <span class="tech-star-dot" :style="{ width: tech.size + 'px', height: tech.size + 'px' }" aria-hidden="true"></span>
          <span>{{ tech.name }}</span>
        </li>
      </ul>
    </div>

    <div class="card compact-glow p-5 xl:hidden">
      <div class="flex items-center justify-between gap-3">
        <h2 class="text-orbit font-mono text-[15px] font-bold tracking-[0.03em]">Linux 运维 · Java 后端</h2>
        <a :href="githubUrl" target="_blank" rel="noopener noreferrer" class="primary-button shrink-0">
          <UiIcon name="github" class="size-3.5" />GitHub
        </a>
      </div>
      <p class="mt-3 text-[13.5px] leading-[1.7] text-code">{{ bio.join('') }}</p>
      <dl class="mt-3.5 flex gap-6">
        <div v-for="stat in stats" :key="stat.label" class="flex items-baseline gap-1.5">
          <dt class="order-last text-xs text-muted">{{ stat.label }}</dt>
          <dd class="text-orbit text-base font-bold tabular-nums">{{ stat.value }}</dd>
        </div>
      </dl>
      <ul class="mt-3 flex flex-wrap items-center gap-x-4 gap-y-1.5 text-xs text-muted" aria-label="服务器节点">
        <li v-for="st in serverNodes" :key="st.name" class="inline-flex items-center gap-1.5 font-mono"
          :class="'tone-' + st.tone" style="color: var(--tone)">
          <SpaceStation class="h-3.5 w-[26px] shrink-0" /><span>{{ st.name }}</span>
        </li>
      </ul>
      <ul class="mt-3 flex flex-wrap gap-1.5">
        <li v-for="(tech, i) in stack" :key="tech" class="pill" :class="'tone-' + (i % 4)">{{ tech }}</li>
      </ul>
    </div>
  </section>
</template>
