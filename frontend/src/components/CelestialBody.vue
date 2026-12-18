<script lang="ts">
let seq = 0
</script>

<script setup lang="ts">
// 日 / 地 / 星 / 月：用分形噪声做表面纹理，配合临边昏暗、晨昏线和大气辉光，尽量接近真实天体。
// 带滤镜的图层全部静止，动效只放在不含滤镜的衍射星芒上，避免每帧重算噪声。
import type { ModuleId } from '../navigation'

defineProps<{ kind: ModuleId }>()
const id = `cb${++seq}`
const paint = (suffix: string) => `url(#${id}${suffix})`
const craters = [
  { x: -15, y: -12, r: 6.5 },
  { x: 12, y: 10, r: 4.5 },
  { x: -4, y: 22, r: 3.6 },
  { x: 20, y: -20, r: 2.6 },
  { x: -27, y: 9, r: 2.8 },
]
</script>

<template>
  <svg viewBox="-50 -50 100 100" overflow="visible" aria-hidden="true" class="celestial">
    <!-- 日：日冕 + 米粒组织 + 临边昏暗 -->
    <template v-if="kind === 'posts'">
      <defs>
        <radialGradient :id="id + 'glow'">
          <stop offset=".5" stop-color="#fff1c2" stop-opacity=".9" />
          <stop offset=".62" stop-color="#ffb347" stop-opacity=".45" />
          <stop offset=".8" stop-color="#ff7a1a" stop-opacity=".14" />
          <stop offset="1" stop-color="#ff5a00" stop-opacity="0" />
        </radialGradient>
        <radialGradient :id="id + 'photo'">
          <stop offset="0" stop-color="#fffdf0" />
          <stop offset=".45" stop-color="#ffe49a" />
          <stop offset=".78" stop-color="#ffae3c" />
          <stop offset=".94" stop-color="#ef7418" />
          <stop offset="1" stop-color="#c94a0c" />
        </radialGradient>
        <filter :id="id + 'corona'" x="-40%" y="-40%" width="180%" height="180%">
          <feTurbulence type="fractalNoise" baseFrequency="0.07" numOctaves="3" seed="4" result="n" />
          <feDisplacementMap in="SourceGraphic" in2="n" scale="16" xChannelSelector="R" yChannelSelector="G" result="d" />
          <feGaussianBlur in="d" stdDeviation="1.4" />
        </filter>
        <filter :id="id + 'gran'" x="0" y="0" width="100%" height="100%">
          <feTurbulence type="fractalNoise" baseFrequency="0.34" numOctaves="2" seed="9" />
          <feColorMatrix type="matrix" values="0 0 0 0 .6  0 0 0 0 .22  0 0 0 0 0  -1.8 0 0 0 1.15" />
          <feComposite in2="SourceGraphic" operator="in" />
        </filter>
      </defs>
      <circle r="50" :fill="paint('glow')" />
      <circle r="35" fill="#ffb347" opacity=".6" :filter="paint('corona')" />
      <circle r="31.5" fill="#ffe2a0" opacity=".55" :filter="paint('corona')" />
      <circle r="29" :fill="paint('photo')" />
      <circle r="29" fill="#000" opacity=".5" :filter="paint('gran')" />
    </template>

    <!-- 地：海洋 + 噪声大陆与高地 + 云层 + 夜面 + 大气边缘光 -->
    <template v-else-if="kind === 'scripts'">
      <defs>
        <radialGradient :id="id + 'atmo'">
          <stop offset=".84" stop-color="#4fb3ff" stop-opacity="0" />
          <stop offset=".9" stop-color="#6cc6ff" stop-opacity=".55" />
          <stop offset="1" stop-color="#6cc6ff" stop-opacity="0" />
        </radialGradient>
        <radialGradient :id="id + 'ocean'" cx="38%" cy="35%" r="70%">
          <stop offset="0" stop-color="#2f86de" />
          <stop offset=".5" stop-color="#1550a6" />
          <stop offset="1" stop-color="#061a3d" />
        </radialGradient>
        <radialGradient :id="id + 'night'" cx="28%" cy="26%" r="95%">
          <stop offset=".42" stop-color="#000410" stop-opacity="0" />
          <stop offset=".64" stop-color="#000410" stop-opacity=".6" />
          <stop offset="1" stop-color="#000410" stop-opacity=".94" />
        </radialGradient>
        <radialGradient :id="id + 'glint'">
          <stop offset="0" stop-color="#fff" stop-opacity=".3" />
          <stop offset="1" stop-color="#fff" stop-opacity="0" />
        </radialGradient>
        <linearGradient :id="id + 'rim'" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stop-color="#c6ecff" />
          <stop offset=".4" stop-color="#7cc8ff" stop-opacity=".6" />
          <stop offset=".7" stop-color="#7cc8ff" stop-opacity="0" />
        </linearGradient>
        <filter :id="id + 'land'" x="0" y="0" width="100%" height="100%">
          <feTurbulence type="fractalNoise" baseFrequency="0.045" numOctaves="5" seed="7" />
          <feColorMatrix type="matrix" values="0 0 0 0 .2  0 0 0 0 .42  0 0 0 0 .2  14 0 0 0 -7.2" />
          <feComposite in2="SourceGraphic" operator="in" />
        </filter>
        <filter :id="id + 'high'" x="0" y="0" width="100%" height="100%">
          <feTurbulence type="fractalNoise" baseFrequency="0.045" numOctaves="5" seed="7" />
          <feColorMatrix type="matrix" values="0 0 0 0 .6  0 0 0 0 .5  0 0 0 0 .32  10 0 0 0 -5.9" />
          <feComposite in2="SourceGraphic" operator="in" />
        </filter>
        <filter :id="id + 'cloud'" x="0" y="0" width="100%" height="100%">
          <feTurbulence type="fractalNoise" baseFrequency="0.04 0.11" numOctaves="4" seed="3" />
          <feColorMatrix type="matrix" values="0 0 0 0 1  0 0 0 0 1  0 0 0 0 1  6 0 0 0 -3.1" />
          <feComposite in2="SourceGraphic" operator="in" />
        </filter>
        <clipPath :id="id + 'k'"><circle r="42" /></clipPath>
      </defs>
      <circle r="48" :fill="paint('atmo')" />
      <circle r="42" :fill="paint('ocean')" />
      <g :clip-path="paint('k')">
        <rect x="-42" y="-42" width="84" height="84" fill="#fff" :filter="paint('land')" />
        <rect x="-42" y="-42" width="84" height="84" fill="#fff" :filter="paint('high')" />
        <circle cx="-14" cy="-14" r="16" :fill="paint('glint')" />
        <rect x="-42" y="-42" width="84" height="84" fill="#fff" opacity=".85" :filter="paint('cloud')" />
        <circle r="42" :fill="paint('night')" />
      </g>
      <circle r="42.6" fill="none" :stroke="paint('rim')" stroke-width="1.6" />
    </template>

    <!-- 星：主星辉光 + 衍射星芒 -->
    <template v-else-if="kind === 'cicd'">
      <defs>
        <radialGradient :id="id + 'glow'">
          <stop offset="0" stop-color="#ffffff" />
          <stop offset=".06" stop-color="#eef1ff" stop-opacity=".95" />
          <stop offset=".16" stop-color="#b8c4ff" stop-opacity=".5" />
          <stop offset=".36" stop-color="#8a7dff" stop-opacity=".16" />
          <stop offset="1" stop-color="#6b5cff" stop-opacity="0" />
        </radialGradient>
        <linearGradient :id="id + 'v'" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stop-color="#fff" stop-opacity="0" />
          <stop offset=".5" stop-color="#fff" />
          <stop offset="1" stop-color="#fff" stop-opacity="0" />
        </linearGradient>
        <linearGradient :id="id + 'h'" x1="0" y1="0" x2="1" y2="0">
          <stop offset="0" stop-color="#fff" stop-opacity="0" />
          <stop offset=".5" stop-color="#fff" />
          <stop offset="1" stop-color="#fff" stop-opacity="0" />
        </linearGradient>
        <filter :id="id + 'blur'" x="-100%" y="-100%" width="300%" height="300%">
          <feGaussianBlur stdDeviation="1.8" />
        </filter>
      </defs>
      <circle r="50" :fill="paint('glow')" />
      <g class="astra-twinkle">
        <path d="M0 -50L1 0L0 50L-1 0Z" :fill="paint('v')" />
        <path d="M-50 0L0 1L50 0L0 -1Z" :fill="paint('h')" />
        <g transform="rotate(45)" opacity=".5">
          <path d="M0 -26L.6 0L0 26L-.6 0Z" :fill="paint('v')" />
          <path d="M-26 0L0 .6L26 0L0 -.6Z" :fill="paint('h')" />
        </g>
      </g>
      <circle r="15" fill="none" stroke="#c7d0ff" stroke-opacity=".18" />
      <circle r="7" fill="#fff" opacity=".9" :filter="paint('blur')" />
      <circle r="3.2" fill="#fff" />
      <g fill="#dfe5ff">
        <circle cx="31" cy="-27" r=".9" />
        <circle cx="-35" cy="23" r=".7" />
        <circle cx="25" cy="31" r=".6" />
      </g>
    </template>

    <!-- 月：月海 + 颗粒 + 受光陨石坑 + 盈凸晨昏线 -->
    <template v-else>
      <defs>
        <radialGradient :id="id + 'halo'">
          <stop offset=".84" stop-color="#e2e8f0" stop-opacity="0" />
          <stop offset=".9" stop-color="#e2e8f0" stop-opacity=".22" />
          <stop offset="1" stop-color="#e2e8f0" stop-opacity="0" />
        </radialGradient>
        <radialGradient :id="id + 'base'" cx="35%" cy="32%" r="72%">
          <stop offset="0" stop-color="#f4f5f8" />
          <stop offset=".5" stop-color="#d2d5de" />
          <stop offset="1" stop-color="#8a8f9e" />
        </radialGradient>
        <linearGradient :id="id + 'term'" x1="0" y1="0" x2="1" y2="0">
          <stop offset=".5" stop-color="#060814" stop-opacity="0" />
          <stop offset=".78" stop-color="#060814" stop-opacity=".7" />
          <stop offset="1" stop-color="#060814" stop-opacity=".95" />
        </linearGradient>
        <filter :id="id + 'maria'" x="0" y="0" width="100%" height="100%">
          <feTurbulence type="fractalNoise" baseFrequency="0.05" numOctaves="4" seed="11" />
          <feColorMatrix type="matrix" values="0 0 0 0 .43  0 0 0 0 .45  0 0 0 0 .52  9 0 0 0 -4.8" />
          <feComposite in2="SourceGraphic" operator="in" />
        </filter>
        <filter :id="id + 'grain'" x="0" y="0" width="100%" height="100%">
          <feTurbulence type="fractalNoise" baseFrequency="0.55" numOctaves="2" seed="2" />
          <feColorMatrix type="matrix" values="0 0 0 0 .36  0 0 0 0 .38  0 0 0 0 .45  2.4 0 0 0 -1" />
          <feComposite in2="SourceGraphic" operator="in" />
        </filter>
        <clipPath :id="id + 'k'"><circle r="42" /></clipPath>
      </defs>
      <circle r="48" :fill="paint('halo')" />
      <circle r="42" :fill="paint('base')" />
      <g :clip-path="paint('k')">
        <rect x="-42" y="-42" width="84" height="84" fill="#fff" opacity=".55" :filter="paint('maria')" />
        <rect x="-42" y="-42" width="84" height="84" fill="#fff" opacity=".4" :filter="paint('grain')" />
        <g v-for="(c, i) in craters" :key="i">
          <circle :cx="c.x + .7" :cy="c.y + .7" :r="c.r" fill="#fff" opacity=".4" />
          <circle :cx="c.x" :cy="c.y" :r="c.r" fill="#767b8c" opacity=".55" />
        </g>
        <circle r="42" :fill="paint('term')" />
      </g>
    </template>
  </svg>
</template>
