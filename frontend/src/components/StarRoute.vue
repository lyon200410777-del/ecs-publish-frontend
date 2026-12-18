<script setup lang="ts">
// 星流航线：以细光轨 + 双层错频星尘 + 滑行四芒星替代传统虚线箭头。
defineProps<{
  d: string
  color: string
  marker?: string
  slow?: boolean
  delay?: number
  count?: 1 | 2
}>()
</script>

<template>
  <g class="star-route" :class="{ 'is-slow': slow }" :style="{ color }">
    <!-- 柔和底光与极细星轨（保留末端细星芒指示方向，静止截屏也清晰） -->
    <path :d="d" stroke="currentColor" stroke-opacity=".08" stroke-width="4.5" stroke-linecap="round" />
    <path :d="d" stroke="currentColor" stroke-opacity=".24" stroke-width="1" stroke-linecap="round" :marker-end="marker" />

    <!-- 双层素数间距星尘点流，避免机械等距感 -->
    <path class="star-dust-a" :d="d" stroke="currentColor" stroke-opacity=".68" stroke-width="2"
      stroke-linecap="round" stroke-dasharray="0.1 14" :style="{ animationDelay: (delay ?? 0) + 's' }" />
    <path class="star-dust-b" :d="d" stroke-opacity=".75" stroke-width="1.35"
      stroke-linecap="round" stroke-dasharray="0.1 23" :style="{ animationDelay: ((delay ?? 0) - 0.9) + 's' }" />

    <!-- 滑行的微弱彗尾 -->
    <path class="star-streak" :d="d" pathLength="100" stroke="currentColor" stroke-opacity=".55" stroke-width="1.8"
      stroke-linecap="round" :style="{ animationDelay: (delay ?? 0) + 's' }" />

    <!-- 沿轨道飞行的四芒星 -->
    <g v-for="i in (count ?? 2)" :key="i" class="star-mote"
      :style="{ offsetPath: `path('${d}')`, animationDelay: ((delay ?? 0) - (i - 1) * (slow ? 2.6 : 1.55)) + 's' }">
      <circle r="5.5" fill="currentColor" fill-opacity=".28" />
      <path d="M0 -6.2L1.05 -1.05L6.2 0L1.05 1.05L0 6.2L-1.05 1.05L-6.2 0L-1.05 -1.05Z" fill="currentColor" />
      <path d="M0 -3.2L0.6 -0.6L3.2 0L0.6 0.6L0 3.2L-0.6 0.6L-3.2 0L-0.6 -0.6Z" class="star-mote-core" />
    </g>
  </g>
</template>
