<script lang="ts">
let seq = 0
</script>

<script setup lang="ts">
// 文章 / 脚本库 / 仓库三套星系图，与 TopologyDiagram.vue 保持同一套写实行星与航线语言。
// 滤镜只贴在静止图层上，动效仅作用于不含滤镜的航线星流与小月亮公转。
import StarRoute from './StarRoute.vue'
defineProps<{
  kind: 'posts' | 'scripts' | 'repos'
  activeScript?: string
}>()
const emit = defineEmits<{
  selectScript: [slug: string]
  selectRepo: [name: string]
}>()

const id = `gal${++seq}`
const paint = (suffix: string) => `url(#${id}-${suffix})`
const tone = (n: number) => `var(--chart-${n})`

const scriptNodes = [
  { x: 108, y: 155, r: 16, tone: 1 },
  { x: 475, y: 236, r: 13, tone: 3 },
  { x: 845, y: 244, r: 17, tone: 4 },
]
const scriptPlanets = [
  { slug: '01_host_resource', x: 335, y: 155, r: 32, tone: 2, lx: 335, ly: 64, detail: '负载 · 内存 · 磁盘 · IO · 网络' },
  { slug: 'common', x: 625, y: 155, r: 34, tone: 2, lx: 625, ly: 64, detail: '冷却锁 · 恢复解除 · 封装' },
]
const repoPlanets = [
  { name: 'ecs-publish-frontend', x: 265, y: 158, r: 38, tone: 1, lx: 265, ly: 240, detail: 'Vue · Java · Docker' },
  { name: 'ops-scripts', x: 675, y: 100, r: 28, tone: 2, lx: 675, ly: 34, detail: 'Bash · 运维脚本' },
  { name: 'linux-ops-notes', x: 785, y: 210, r: 24, tone: 3, lx: 785, ly: 268, detail: 'Markdown · 排障复盘' },
]
const repoOrbits = [414, 523, 660]
const stars = [
  { x: 64, y: 38, r: 1.1 }, { x: 248, y: 42, r: 0.9 }, { x: 432, y: 26, r: 0.8 },
  { x: 658, y: 34, r: 1.2 }, { x: 814, y: 46, r: 0.9 }, { x: 984, y: 58, r: 1.1 },
  { x: 42, y: 176, r: 0.8 }, { x: 444, y: 186, r: 0.9 }, { x: 792, y: 212, r: 0.8 },
  { x: 996, y: 226, r: 1 },
]
</script>

<template>
  <div class="max-w-full overflow-x-auto" tabindex="0" role="region"
    :aria-label="kind === 'posts' ? '文章发布星图，可横向滚动' : kind === 'scripts' ? '脚本联动星图，可横向滚动' : '仓库星群图，可横向滚动'">
    <svg class="block w-full" :class="kind === 'posts' ? 'min-w-[660px]' : 'min-w-[760px]'"
      :viewBox="kind === 'posts' ? '0 0 1040 242' : '0 0 1040 310'" fill="none" role="img"
      :aria-label="kind === 'posts'
        ? '在后台编写 Markdown 与配图后写入 MySQL 8.0，再按权重呈现在站内列表与正文页，阅读计数批量写回数据库。'
        : kind === 'scripts'
          ? '定时触发 01_host_resource 巡检负载、内存、磁盘、IO 等待与网络，调用 common 加载 env.conf 配置，确认飞书返回 code == 0 后写删冷却锁，并双写本地日志。'
          : '以 ecs-publish-frontend 为主星，外围轨道分布 ops-scripts 与 linux-ops-notes 两个仓库。'">
      <defs>
        <radialGradient v-for="n in 4" :id="`${id}-p${n}`" :key="'p' + n" cx="35%" cy="30%" r="75%">
          <stop offset="0" :style="{ stopColor: `color-mix(in srgb, #fff 55%, ${tone(n)})` }" />
          <stop offset=".5" :style="{ stopColor: tone(n) }" />
          <stop offset="1" :style="{ stopColor: `color-mix(in srgb, #000 55%, ${tone(n)})` }" />
        </radialGradient>
        <radialGradient v-for="n in 4" :id="`${id}-n${n}`" :key="'n' + n">
          <stop offset="0" :style="{ stopColor: tone(n), stopOpacity: 0.17 }" />
          <stop offset="1" :style="{ stopColor: tone(n), stopOpacity: 0 }" />
        </radialGradient>
        <radialGradient :id="`${id}-shade`" cx="30%" cy="25%" r="90%">
          <stop offset=".45" stop-color="#000" stop-opacity="0" />
          <stop offset=".7" stop-color="#000" stop-opacity=".45" />
          <stop offset="1" stop-color="#000" stop-opacity=".86" />
        </radialGradient>
        <linearGradient :id="`${id}-rim`" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stop-color="#fff" stop-opacity=".75" />
          <stop offset=".45" stop-color="#fff" stop-opacity="0" />
        </linearGradient>
        <radialGradient :id="`${id}-star-sol`" cx="40%" cy="38%" r="65%">
          <stop offset="0" stop-color="#fffdf2" />
          <stop offset=".45" stop-color="#ffe194" />
          <stop offset="1" :style="{ stopColor: tone(3) }" />
        </radialGradient>
        <radialGradient :id="`${id}-star-terre`" cx="40%" cy="38%" r="65%">
          <stop offset="0" stop-color="#ffffff" />
          <stop offset=".45" :style="{ stopColor: `color-mix(in srgb, #fff 45%, ${tone(2)})` }" />
          <stop offset="1" :style="{ stopColor: tone(2) }" />
        </radialGradient>
        <linearGradient :id="`${id}-sv`" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" :style="{ stopColor: 'var(--orbit-1)', stopOpacity: 0 }" />
          <stop offset=".5" :style="{ stopColor: 'color-mix(in srgb, #fff 65%, var(--orbit-1))' }" />
          <stop offset="1" :style="{ stopColor: 'var(--orbit-1)', stopOpacity: 0 }" />
        </linearGradient>
        <linearGradient :id="`${id}-sh`" x1="0" y1="0" x2="1" y2="0">
          <stop offset="0" :style="{ stopColor: 'var(--orbit-1)', stopOpacity: 0 }" />
          <stop offset=".5" :style="{ stopColor: 'color-mix(in srgb, #fff 65%, var(--orbit-1))' }" />
          <stop offset="1" :style="{ stopColor: 'var(--orbit-1)', stopOpacity: 0 }" />
        </linearGradient>
        <filter :id="`${id}-tex`" x="0" y="0" width="100%" height="100%">
          <feTurbulence type="fractalNoise" baseFrequency="0.012 0.11" numOctaves="3" seed="8" />
          <feColorMatrix type="matrix" values="0 0 0 0 1  0 0 0 0 1  0 0 0 0 1  2.4 0 0 0 -1" />
          <feComposite in2="SourceGraphic" operator="in" />
        </filter>
        <marker v-for="n in 4" :id="`${id}-a${n}`" :key="'a' + n" viewBox="0 0 10 10" refX="7.5" refY="5"
          markerWidth="7" markerHeight="7" orient="auto">
          <path d="M0 1.8L8.8 5L0 8.2L2.8 5Z" :fill="tone(n)" fill-opacity=".85" />
        </marker>
        <linearGradient :id="`${id}-fade`" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stop-color="#000" />
          <stop offset=".12" stop-color="#fff" />
          <stop offset=".88" stop-color="#fff" />
          <stop offset="1" stop-color="#000" />
        </linearGradient>
        <mask :id="`${id}-vmask`">
          <rect x="0" y="0" width="1040" height="310" :fill="paint('fade')" />
        </mask>
      </defs>

      <!-- 背景微星 -->
      <g fill="var(--foreground)" fill-opacity=".28">
        <circle v-for="(s, i) in stars" :key="i" :cx="s.x" :cy="s.y" :r="s.r" />
      </g>

      <!-- 1. 文章：后台编写 → MySQL 8.0 → 站内阅读 -->
      <template v-if="kind === 'posts'">
        <circle cx="155" cy="126" r="115" :fill="paint('n3')" />
        <circle cx="515" cy="126" r="130" :fill="paint('n4')" />
        <circle cx="875" cy="126" r="135" :fill="paint('n3')" />

        <path d="M40 226Q520 -8 1000 226" stroke="var(--orbit-1)" stroke-opacity=".14" stroke-dasharray="3 8" />
        <circle cx="155" cy="126" r="44" :stroke="tone(3)" stroke-opacity=".35" stroke-dasharray="2 5" />
        <circle cx="875" cy="126" r="48" :stroke="tone(3)" stroke-opacity=".3" stroke-dasharray="3 6" />

        <StarRoute d="M188 116Q335 56 476 114" :color="tone(3)" :marker="paint('a3')" :delay="0" />
        <StarRoute d="M554 114Q696 56 842 116" :color="tone(3)" :marker="paint('a3')" :delay="-0.9" />
        <StarRoute d="M842 138Q696 198 552 142" :color="tone(4)" :marker="paint('a4')" slow :delay="-1.8" :count="1" />

        <!-- MySQL 后半圈光环 -->
        <ellipse cx="515" cy="126" rx="60" ry="13" transform="rotate(-14 515 126)" :stroke="tone(4)" stroke-opacity=".42" stroke-width="2.6" />

        <!-- 后台编写行星 -->
        <g>
          <circle cx="155" cy="126" r="32" :stroke="tone(3)" stroke-opacity=".22" stroke-width="5" />
          <circle cx="155" cy="126" r="27" :fill="paint('p3')" />
          <circle cx="155" cy="126" r="27" fill="#fff" opacity=".28" :filter="paint('tex')" />
          <circle cx="155" cy="126" r="27" :fill="paint('shade')" />
          <circle cx="155" cy="126" r="26.4" :stroke="paint('rim')" stroke-width="1.4" />
        </g>
        <g class="topo-spin" style="transform-origin: 155px 126px">
          <circle cx="199" cy="126" r="4.5" fill="#fde68a" />
        </g>

        <!-- MySQL 8.0 行星 -->
        <g>
          <circle cx="515" cy="126" r="37" :stroke="tone(4)" stroke-opacity=".22" stroke-width="5" />
          <circle cx="515" cy="126" r="32" :fill="paint('p4')" />
          <circle cx="515" cy="126" r="32" fill="#fff" opacity=".3" :filter="paint('tex')" />
          <circle cx="515" cy="126" r="32" :fill="paint('shade')" />
          <circle cx="515" cy="126" r="31.4" :stroke="paint('rim')" stroke-width="1.4" />
        </g>
        <path d="M455 126A60 13 0 0 0 575 126" transform="rotate(-14 515 126)" :stroke="tone(4)" stroke-width="2.6" />

        <!-- 站内阅读恒星 -->
        <circle cx="875" cy="126" r="64" :fill="paint('n3')" />
        <circle cx="875" cy="126" r="34" :fill="paint('n3')" />
        <g class="astra-twinkle">
          <path d="M875 82L876.4 126L875 170L873.6 126Z" :fill="paint('sv')" />
          <path d="M808 126L875 127.4L942 126L875 124.6Z" :fill="paint('sh')" />
          <g transform="rotate(45 875 126)" opacity=".5">
            <path d="M875 98L875.8 126L875 154L874.2 126Z" :fill="paint('sv')" />
            <path d="M847 126L875 126.8L903 126L875 125.2Z" :fill="paint('sh')" />
          </g>
        </g>
        <circle cx="875" cy="126" r="15" :fill="paint('star-sol')" />

        <g text-anchor="middle">
          <text x="155" y="196" :fill="tone(3)" font-size="15" font-weight="700">后台编写</text>
          <text x="155" y="214" class="font-mono" fill="var(--code-foreground)" font-size="12.5">Markdown · 配图</text>
          <text x="515" y="46" :fill="tone(4)" font-size="15" font-weight="700">MySQL 8.0</text>
          <text x="515" y="64" class="font-mono" fill="var(--code-foreground)" font-size="12.5">正文 · 活跃度 · 浏览量</text>
          <text x="875" y="198" :fill="tone(3)" font-size="15" font-weight="700">站内阅读</text>
          <text x="875" y="216" class="font-mono" fill="var(--code-foreground)" font-size="12.5">列表 · 正文页 · 置顶</text>
          <text x="334" y="70" class="font-mono" :fill="tone(3)" font-size="12" font-weight="600">发布入库</text>
          <text x="696" y="70" class="font-mono" :fill="tone(3)" font-size="12" font-weight="600">按权重渲染</text>
          <text x="696" y="196" class="font-mono" :fill="tone(4)" font-size="12" font-weight="600">↺ 浏览量批量写回</text>
        </g>
      </template>

      <!-- 2. 脚本库：定时触发 → 01_host_resource → common（读 env.conf）→ 飞书机器人 / 本地日志 -->
      <template v-else-if="kind === 'scripts'">
        <circle cx="108" cy="155" r="90" :fill="paint('n1')" />
        <circle cx="335" cy="155" r="135" :fill="paint('n2')" />
        <circle cx="475" cy="236" r="78" :fill="paint('n3')" />
        <circle cx="625" cy="155" r="150" :fill="paint('n2')" />
        <circle cx="918" cy="100" r="120" :fill="paint('n2')" />
        <circle cx="845" cy="244" r="92" :fill="paint('n4')" />

        <path d="M50 264Q520 26 990 120" stroke="var(--orbit-1)" stroke-opacity=".12" stroke-dasharray="3 8" />
        <circle cx="335" cy="155" r="50" :stroke="tone(2)" stroke-opacity=".28" stroke-dasharray="2 5" />
        <circle cx="625" cy="155" r="52" :stroke="tone(2)" stroke-opacity=".22" stroke-dasharray="2 6" />
        <circle cx="918" cy="100" r="42" :stroke="tone(2)" stroke-opacity=".28" stroke-dasharray="3 6" />

        <StarRoute d="M129 155Q214 126 296 153" :color="tone(1)" :marker="paint('a1')" :delay="0" :count="1" />
        <StarRoute d="M374 155Q480 118 584 152" :color="tone(2)" :marker="paint('a2')" :delay="-0.7" />
        <StarRoute d="M491 227Q550 218 594 182" :color="tone(3)" :marker="paint('a3')" slow :delay="-1.5" :count="1" />
        <StarRoute d="M664 142Q778 76 884 96" :color="tone(2)" :marker="paint('a2')" :delay="-1.3" />
        <StarRoute d="M884 114Q786 158 668 156" :color="tone(3)" :marker="paint('a3')" slow :delay="-2.4" :count="1" />
        <StarRoute d="M656 178Q736 236 822 242" :color="tone(4)" :marker="paint('a4')" slow :delay="-3.1" :count="1" />

        <!-- 辅助行星：定时触发 / env.conf / 本地日志 -->
        <g v-for="(p, i) in scriptNodes" :key="'n' + i">
          <circle :cx="p.x" :cy="p.y" :r="p.r + 4" :stroke="tone(p.tone)" stroke-opacity=".22" stroke-width="4" />
          <circle :cx="p.x" :cy="p.y" :r="p.r" :fill="paint('p' + p.tone)" />
          <circle :cx="p.x" :cy="p.y" :r="p.r" :fill="paint('shade')" />
          <circle :cx="p.x" :cy="p.y" :r="p.r - .5" :stroke="paint('rim')" stroke-width="1.2" />
        </g>

        <!-- common 后半圈光环 -->
        <ellipse cx="625" cy="155" rx="64" ry="14" transform="rotate(-14 625 155)" :stroke="tone(2)" stroke-opacity=".42" stroke-width="2.6" />

        <!-- 2 个可点击脚本行星 -->
        <g v-for="p in scriptPlanets" :key="p.slug" class="galaxy-node" :class="{ 'is-active': activeScript === p.slug }"
          role="button" tabindex="0" :aria-label="'查看脚本 ' + p.slug" :aria-pressed="activeScript === p.slug"
          @click="emit('selectScript', p.slug)" @keydown.enter.prevent="emit('selectScript', p.slug)"
          @keydown.space.prevent="emit('selectScript', p.slug)">
          <circle v-if="activeScript === p.slug" :cx="p.x" :cy="p.y" :r="p.r + 11" class="galaxy-ring-active" />
          <circle :cx="p.x" :cy="p.y" :r="p.r + 5" class="galaxy-halo" :stroke="tone(p.tone)" stroke-width="5" />
          <circle :cx="p.x" :cy="p.y" :r="p.r" :fill="paint('p' + p.tone)" />
          <circle :cx="p.x" :cy="p.y" :r="p.r" fill="#fff" opacity=".28" :filter="paint('tex')" />
          <circle :cx="p.x" :cy="p.y" :r="p.r" :fill="paint('shade')" />
          <circle :cx="p.x" :cy="p.y" :r="p.r - .6" :stroke="paint('rim')" stroke-width="1.4" />
          <text :x="p.lx" :y="p.ly" text-anchor="middle" class="font-mono"
            :fill="activeScript === p.slug ? 'var(--foreground)' : tone(p.tone)" font-size="15" font-weight="700">{{ p.slug }}</text>
          <text :x="p.lx" :y="p.ly + 17" text-anchor="middle" class="font-mono" fill="var(--code-foreground)" font-size="12">{{ p.detail }}</text>
        </g>

        <!-- 01_host_resource 伴随小卫星 -->
        <g class="topo-spin" style="transform-origin: 335px 155px">
          <circle cx="385" cy="155" r="4" fill="#6ee7b7" />
        </g>

        <!-- common 前半圈光环 -->
        <path class="pointer-events-none" d="M561 155A64 14 0 0 0 689 155" transform="rotate(-14 625 155)" :stroke="tone(2)" stroke-width="2.6" />

        <!-- 飞书机器人终点恒星 -->
        <circle cx="918" cy="100" r="58" :fill="paint('n2')" />
        <circle cx="918" cy="100" r="30" :fill="paint('n2')" />
        <g class="astra-twinkle">
          <path d="M918 60L919.4 100L918 140L916.6 100Z" :fill="paint('sv')" />
          <path d="M860 100L918 101.4L976 100L918 98.6Z" :fill="paint('sh')" />
          <g transform="rotate(45 918 100)" opacity=".5">
            <path d="M918 76L918.8 100L918 124L917.2 100Z" :fill="paint('sv')" />
            <path d="M894 100L918 100.8L942 100L918 99.2Z" :fill="paint('sh')" />
          </g>
        </g>
        <circle cx="918" cy="100" r="14" :fill="paint('star-terre')" />

        <g text-anchor="middle">
          <text x="108" y="198" :fill="tone(1)" font-size="14.5" font-weight="700">定时触发</text>
          <text x="108" y="215" class="font-mono" fill="var(--code-foreground)" font-size="12">周期巡检</text>
          <text x="475" y="272" class="font-mono" :fill="tone(3)" font-size="13.5" font-weight="700">env.conf</text>
          <text x="475" y="288" class="font-mono" fill="var(--code-foreground)" font-size="11.5">阈值 · Webhook</text>
          <text x="479" y="126" class="font-mono" :fill="tone(2)" font-size="12" font-weight="600">source / 判定</text>
          <text x="774" y="84" class="font-mono" :fill="tone(2)" font-size="12" font-weight="600">HTTPS 推送</text>
          <text x="782" y="156" class="font-mono" :fill="tone(3)" font-size="11.5" font-weight="600">↺ 确认后写/删锁</text>
          <text x="734" y="232" class="font-mono" :fill="tone(4)" font-size="12" font-weight="600">双写记录</text>
          <text x="918" y="166" :fill="tone(2)" font-size="15" font-weight="700">飞书机器人</text>
          <text x="918" y="183" class="font-mono" fill="var(--code-foreground)" font-size="12">IPv4 · code == 0</text>
        </g>
        <g text-anchor="start">
          <text x="874" y="241" :fill="tone(4)" font-size="14.5" font-weight="700">本地日志</text>
          <text x="874" y="258" class="font-mono" fill="var(--code-foreground)" font-size="12">alert.log · 域日志</text>
        </g>
        <text x="1024" y="298" text-anchor="end" class="font-mono" fill="var(--muted-foreground)" fill-opacity=".75" font-size="11.5">点击行星切换脚本</text>
      </template>

      <!-- 3. 仓库：主星 ecs-publish-frontend 与同心外轨上的伴星仓库 -->
      <template v-else>
        <circle cx="265" cy="158" r="165" :fill="paint('n1')" />
        <circle cx="675" cy="100" r="120" :fill="paint('n2')" />
        <circle cx="785" cy="210" r="110" :fill="paint('n3')" />

        <!-- 以主星为圆心的真实同心轨道，上下边缘渐隐避免硬切 -->
        <g :mask="paint('vmask')">
          <circle v-for="(r, i) in repoOrbits" :key="r" cx="265" cy="158" :r="r"
            stroke="var(--orbit-2)" :stroke-opacity="0.24 - i * 0.06" stroke-dasharray="3 7" />
        </g>
        <circle cx="265" cy="158" r="56" :stroke="tone(1)" stroke-opacity=".35" stroke-dasharray="2 5" />
        <circle cx="785" cy="210" r="36" :stroke="tone(3)" stroke-opacity=".32" stroke-dasharray="2 4" />

        <StarRoute d="M310 144Q480 76 641 98" :color="tone(2)" :marker="paint('a2')" slow :delay="0" />
        <StarRoute d="M310 172Q530 246 755 210" :color="tone(3)" :marker="paint('a3')" slow :delay="-1.6" />
        <StarRoute d="M696 124Q736 158 764 188" :color="tone(4)" :marker="paint('a4')" slow :delay="-2.8" :count="1" />

        <!-- 主星后半圈光环 -->
        <ellipse cx="265" cy="158" rx="70" ry="15" transform="rotate(-16 265 158)" :stroke="tone(1)" stroke-opacity=".42" stroke-width="2.8" />

        <!-- 3 颗仓库行星（可点击定位到下方详情） -->
        <g v-for="p in repoPlanets" :key="p.name" class="galaxy-node" role="button" tabindex="0"
          :aria-label="'定位到仓库 ' + p.name" @click="emit('selectRepo', p.name)"
          @keydown.enter.prevent="emit('selectRepo', p.name)" @keydown.space.prevent="emit('selectRepo', p.name)">
          <circle :cx="p.x" :cy="p.y" :r="p.r + 5" class="galaxy-halo" :stroke="tone(p.tone)" stroke-width="5" />
          <circle :cx="p.x" :cy="p.y" :r="p.r" :fill="paint('p' + p.tone)" />
          <circle :cx="p.x" :cy="p.y" :r="p.r" fill="#fff" opacity=".3" :filter="paint('tex')" />
          <circle :cx="p.x" :cy="p.y" :r="p.r" :fill="paint('shade')" />
          <circle :cx="p.x" :cy="p.y" :r="p.r - .6" :stroke="paint('rim')" stroke-width="1.4" />
          <text :x="p.lx" :y="p.ly" text-anchor="middle" class="font-mono" :fill="tone(p.tone)" font-size="14.5" font-weight="700">{{ p.name }}</text>
          <text :x="p.lx" :y="p.ly + 17" text-anchor="middle" class="font-mono" fill="var(--code-foreground)" font-size="12">{{ p.detail }}</text>
        </g>

        <!-- 主星前半圈光环 -->
        <path class="pointer-events-none" d="M195 158A70 15 0 0 0 335 158" transform="rotate(-16 265 158)" :stroke="tone(1)" stroke-width="2.8" />

        <!-- 伴随小卫星 -->
        <g class="topo-spin" style="transform-origin: 265px 158px">
          <circle cx="321" cy="158" r="4.5" fill="#e2e8f0" />
        </g>
        <g class="topo-spin" style="transform-origin: 785px 210px; animation-duration: 24s">
          <circle cx="821" cy="210" r="3.5" fill="#fde68a" />
        </g>

        <g class="font-mono" font-size="12" font-weight="600">
          <text x="478" y="86" text-anchor="middle" :fill="tone(2)">同机运维</text>
          <text x="531" y="236" text-anchor="middle" :fill="tone(3)">事故复盘</text>
          <text x="750" y="148" text-anchor="start" :fill="tone(4)">复盘沉淀</text>
        </g>
      </template>
    </svg>
  </div>
</template>
