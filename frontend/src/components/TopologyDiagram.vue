<script lang="ts">
let seq = 0
const githubMark = 'M12 2a10 10 0 0 0-3.16 19.49c.5.09.68-.22.68-.48v-1.88c-2.78.6-3.37-1.18-3.37-1.18-.45-1.16-1.11-1.47-1.11-1.47-.91-.62.07-.61.07-.61 1 .07 1.53 1.03 1.53 1.03.89 1.53 2.34 1.09 2.91.84.09-.65.35-1.09.64-1.34-2.22-.25-4.55-1.11-4.55-4.94 0-1.09.39-1.98 1.03-2.68-.1-.25-.45-1.27.1-2.65 0 0 .84-.27 2.75 1.02A9.53 9.53 0 0 1 12 6.82a9.66 9.66 0 0 1 2.5.33c1.9-1.29 2.74-1.02 2.74-1.02.55 1.38.2 2.4.1 2.65.64.7 1.03 1.59 1.03 2.68 0 3.84-2.34 4.68-4.57 4.93.36.31.68.92.68 1.86V21c0 .27.18.58.69.48A10 10 0 0 0 12 2Z'
</script>

<script setup lang="ts">
// 星系版部署拓扑：源码行星 → ACR 中转站 → ECS 恒星系。
// ECS 轨道圆心 (815, 205)、半径 125；Nginx / 应用 / MySQL 分别位于 -80° / 110° / 40°。
import StarRoute from './StarRoute.vue'
const id = `topo${++seq}`
const url = (suffix: string) => `url(#${id}-${suffix})`
const tone = (n: number) => `var(--chart-${n})`

const planets = [
  { x: 130, y: 190, r: 36, tone: 4 },
  { x: 94, y: 139, r: 12, tone: 1 },
  { x: 380, y: 190, r: 32, tone: 3 },
  { x: 837, y: 82, r: 22, tone: 2 },
  { x: 772, y: 322, r: 30, tone: 1 },
  { x: 911, y: 285, r: 22, tone: 4 },
]
const labels = [
  { x: 94, y: 104, anchor: 'middle', tone: 1, title: 'GitHub Actions', detail: '版本校验 · 自动测试' },
  { x: 130, y: 282, anchor: 'middle', tone: 4, title: 'GitHub', detail: '推送 release-v<版本号>' },
  { x: 380, y: 118, anchor: 'middle', tone: 3, title: '阿里云 ACR', detail: '构建镜像 · 版本标签' },
  { x: 867, y: 78, anchor: 'start', tone: 2, title: '宿主机 Nginx', detail: 'HTTPS · 反代 · 限流' },
  { x: 772, y: 374, anchor: 'middle', tone: 1, title: 'Spring Boot + Vue 3', detail: '单镜像 · 只读容器' },
  { x: 911, y: 338, anchor: 'middle', tone: 4, title: '宿主机 MySQL 8.0', detail: '每日备份 · 保留 7 天' },
]
const nebulae = [
  { x: 130, y: 190, r: 140, tone: 4 },
  { x: 380, y: 190, r: 100, tone: 3 },
  { x: 815, y: 205, r: 200, tone: 2 },
]
</script>

<template>
  <div class="max-w-full overflow-x-auto" tabindex="0" role="region" aria-label="部署星图，可横向滚动">
    <svg class="topo-galaxy block w-full min-w-[760px]" viewBox="0 0 1040 410" fill="none" role="img"
      aria-label="推送版本标签后，GitHub Actions 测试代码，阿里云 ACR 构建镜像；ECS 通过 VPC 内网拉取镜像并切换到新版本。访客经 Nginx 访问应用，应用读写宿主机 MySQL，部署失败时只回滚应用镜像。">
      <defs>
        <radialGradient v-for="n in 4" :id="`${id}-p${n}`" :key="'p' + n" cx="35%" cy="30%" r="75%">
          <stop offset="0" :style="{ stopColor: `color-mix(in srgb, #fff 55%, ${tone(n)})` }" />
          <stop offset=".5" :style="{ stopColor: tone(n) }" />
          <stop offset="1" :style="{ stopColor: `color-mix(in srgb, #000 55%, ${tone(n)})` }" />
        </radialGradient>
        <radialGradient v-for="n in 4" :id="`${id}-n${n}`" :key="'n' + n">
          <stop offset="0" :style="{ stopColor: tone(n), stopOpacity: 0.16 }" />
          <stop offset="1" :style="{ stopColor: tone(n), stopOpacity: 0 }" />
        </radialGradient>
        <radialGradient :id="`${id}-shade`" cx="30%" cy="25%" r="90%">
          <stop offset=".45" stop-color="#000" stop-opacity="0" />
          <stop offset=".7" stop-color="#000" stop-opacity=".45" />
          <stop offset="1" stop-color="#000" stop-opacity=".85" />
        </radialGradient>
        <linearGradient :id="`${id}-rim`" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stop-color="#fff" stop-opacity=".75" />
          <stop offset=".45" stop-color="#fff" stop-opacity="0" />
        </linearGradient>
        <linearGradient :id="`${id}-sv`" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stop-color="#fff" stop-opacity="0" />
          <stop offset=".5" stop-color="#fff" />
          <stop offset="1" stop-color="#fff" stop-opacity="0" />
        </linearGradient>
        <linearGradient :id="`${id}-sh`" x1="0" y1="0" x2="1" y2="0">
          <stop offset="0" stop-color="#fff" stop-opacity="0" />
          <stop offset=".5" stop-color="#fff" />
          <stop offset="1" stop-color="#fff" stop-opacity="0" />
        </linearGradient>
        <!-- 气态行星的条带纹理：横向拉长的分形噪声 -->
        <filter :id="`${id}-tex`" x="0" y="0" width="100%" height="100%">
          <feTurbulence type="fractalNoise" baseFrequency="0.012 0.11" numOctaves="3" seed="5" />
          <feColorMatrix type="matrix" values="0 0 0 0 1  0 0 0 0 1  0 0 0 0 1  2.4 0 0 0 -1" />
          <feComposite in2="SourceGraphic" operator="in" />
        </filter>
        <radialGradient :id="`${id}-star`" cx="40%" cy="38%" r="65%">
          <stop offset="0" stop-color="#ffffff" />
          <stop offset=".45" :style="{ stopColor: `color-mix(in srgb, #fff 45%, ${tone(2)})` }" />
          <stop offset="1" :style="{ stopColor: tone(2) }" />
        </radialGradient>
        <marker v-for="n in 4" :id="`${id}-a${n}`" :key="'a' + n" viewBox="0 0 10 10" refX="7.5" refY="5"
          markerWidth="7" markerHeight="7" orient="auto">
          <path d="M0 1.8L8.8 5L0 8.2L2.8 5Z" :fill="tone(n)" fill-opacity=".85" />
        </marker>
      </defs>

      <!-- 星云底色 -->
      <circle v-for="(n, i) in nebulae" :key="'neb' + i" :cx="n.x" :cy="n.y" :r="n.r" :fill="url('n' + n.tone)" />

      <!-- 轨道 -->
      <circle cx="130" cy="190" r="62" :stroke="tone(1)" stroke-opacity=".4" stroke-dasharray="2 5" />
      <circle cx="815" cy="205" r="125" :stroke="tone(2)" stroke-opacity=".35" stroke-dasharray="3 6" />
      <circle cx="911" cy="285" r="34" :stroke="tone(4)" stroke-opacity=".4" stroke-dasharray="2 4" />

      <!-- 星流航线 -->
      <StarRoute d="M168 182Q255 128 346 180" :color="tone(4)" :marker="url('a4')" :delay="0" />
      <StarRoute d="M414 192C520 196 640 300 744 306" :color="tone(1)" :marker="url('a1')" :delay="-0.8" />
      <StarRoute d="M837 8V54" :color="tone(2)" :marker="url('a2')" :delay="-0.3" :count="1" />
      <StarRoute d="M837 82A125 125 0 0 0 772 322" :color="tone(2)" :delay="-1.1" />
      <StarRoute d="M772 322A125 125 0 0 0 911 285" :color="tone(4)" :delay="-1.9" :count="1" />
      <StarRoute d="M748 338C650 365 480 372 404 222" :color="tone(3)" :marker="url('a3')" slow :delay="-2.6" :count="1" />

      <!-- ECS 恒星 -->
      <circle cx="815" cy="205" r="64" :fill="url('n2')" />
      <circle cx="815" cy="205" r="36" :fill="url('n2')" />
      <g opacity=".85">
        <path d="M815 160L816.4 205L815 250L813.6 205Z" :fill="url('sv')" />
        <path d="M745 205L815 206.4L885 205L815 203.6Z" :fill="url('sh')" />
        <g transform="rotate(45 815 205)" opacity=".5">
          <path d="M815 170L815.8 205L815 240L814.2 205Z" :fill="url('sv')" />
          <path d="M780 205L815 205.8L850 205L815 204.2Z" :fill="url('sh')" />
        </g>
      </g>
      <circle cx="815" cy="205" r="14" :fill="url('star')" />
      <text x="815" y="252" text-anchor="middle" :fill="tone(2)" font-size="15" font-weight="700">ECS 2C2G</text>
      <text x="815" y="269" text-anchor="middle" class="font-mono" fill="var(--muted-foreground)" font-size="12">阿里云 · 北京</text>

      <!-- ACR 光环（后半圈） -->
      <ellipse cx="380" cy="190" rx="58" ry="13" transform="rotate(-15 380 190)" :stroke="tone(3)" stroke-opacity=".45" stroke-width="3" />

      <!-- 行星 -->
      <g v-for="(p, i) in planets" :key="'pl' + i">
        <circle :cx="p.x" :cy="p.y" :r="p.r + 5" :stroke="tone(p.tone)" stroke-opacity=".22" stroke-width="5" />
        <circle :cx="p.x" :cy="p.y" :r="p.r" :fill="url('p' + p.tone)" />
        <circle :cx="p.x" :cy="p.y" :r="p.r" fill="#fff" opacity=".3" :filter="url('tex')" />
        <circle :cx="p.x" :cy="p.y" :r="p.r" :fill="url('shade')" />
        <circle :cx="p.x" :cy="p.y" :r="p.r - .6" :stroke="url('rim')" stroke-width="1.4" />
      </g>
      <path :d="githubMark" transform="translate(116 176) scale(1.1667)" fill="#fff" fill-opacity=".92" />

      <!-- ACR 光环（前半圈） -->
      <path d="M322 190A58 13 0 0 0 438 190" transform="rotate(-15 380 190)" :stroke="tone(3)" stroke-width="3" />

      <!-- 备份卫星绕 MySQL 公转 -->
      <g class="topo-spin" style="transform-origin: 911px 285px">
        <circle cx="945" cy="285" r="6" fill="#d7dbe6" />
      </g>

      <!-- 文字 -->
      <g v-for="label in labels" :key="label.title" :text-anchor="label.anchor">
        <text :x="label.x" :y="label.y" :fill="tone(label.tone)" font-size="15" font-weight="700">{{ label.title }}</text>
        <text :x="label.x" :y="label.y + 17" class="font-mono" fill="var(--code-foreground)" font-size="12.5">{{ label.detail }}</text>
      </g>
      <g class="font-mono" font-size="12.5" font-weight="600">
        <text x="827" y="26" text-anchor="end" :fill="tone(2)">访客 · HTTPS</text>
        <text x="446" y="184" :fill="tone(1)">VPC 内网拉取</text>
        <text x="565" y="376" text-anchor="middle" :fill="tone(3)">↺ 失败自动回滚 · 只换应用镜像</text>
      </g>
    </svg>
  </div>
</template>
