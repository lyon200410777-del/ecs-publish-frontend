<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{ coverKey: string }>()
const coverKey = computed(() => ['pam', 'check', 'sqlite'].includes(props.coverKey) ? props.coverKey : 'cicd')
</script>

<template>
  <!-- 底色和网格交给同源样式表铺满容器，SVG 用 meet 等比留白，宽窄封面都能保留完整线路。 -->
  <div class="cover-stage" :class="'cover-bg-' + coverKey" aria-hidden="true">
    <svg v-if="coverKey === 'cicd'" viewBox="0 0 480 230" preserveAspectRatio="xMidYMid meet">
      <g stroke="currentColor" stroke-width="2" fill="var(--content)">
        <rect x="36" y="78" width="88" height="52" rx="12" />
        <rect x="184" y="78" width="100" height="52" rx="12" />
        <rect x="342" y="78" width="108" height="52" rx="12" stroke="var(--chart-2)" />
      </g>
      <g fill="currentColor" text-anchor="middle" font-size="18">
        <text x="80" y="110">TAG</text>
        <text x="234" y="110">ACR ×1</text>
        <text x="396" y="110" fill="var(--chart-2)">ECS 2C2G</text>
      </g>
      <g fill="none" stroke="currentColor" stroke-width="2.5">
        <path class="flow-line" d="M 124 104 L 178 104" />
        <path class="flow-line" d="M 284 104 L 336 104" />
      </g>
      <path fill="currentColor" d="M174 98 184 104 174 110Z M332 98 342 104 332 110Z" />
      <g fill="var(--chart-3)">
        <path class="flow-line-slow" d="M 396 130 C 396 184, 234 184, 234 136" fill="none" stroke="var(--chart-3)" stroke-width="2" />
        <path d="M229 140 234 130 239 140Z" />
        <text x="315" y="196" font-size="16" text-anchor="middle">↺ rollback</text>
      </g>
    </svg>

    <svg v-else-if="coverKey === 'pam'" viewBox="0 0 480 190" preserveAspectRatio="xMidYMid meet">
      <g fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round">
        <path class="flow-line" d="M130 86H193M287 86H350" />
        <path d="m184 80 9 6-9 6m157-12 9 6-9 6" />
        <rect x="34" y="51" width="96" height="70" rx="10" fill="var(--content)" />
        <path d="M34 68h96M46 60h1m7 0h1m7 0h1M55 83l11 10-11 10m21 0h18" />
        <circle cx="240" cy="86" r="47" fill="currentColor" fill-opacity=".08" stroke-opacity=".24" />
        <path d="M240 47q12 10 30 13v22q0 24-30 40-30-16-30-40V60q18-3 30-13Z" fill="var(--content)" />
        <path d="m226 82 10 10 19-20" stroke-width="4" />
        <rect x="350" y="57" width="94" height="58" rx="10" fill="var(--content)" />
        <path d="m354 61 43 31 43-31m-86 50 28-29m58 29-28-29" />
      </g>
      <g fill="currentColor" text-anchor="middle" font-size="16">
        <text x="82" y="151">SSH</text><text x="240" y="151">PAM</text><text x="397" y="151">MAIL</text>
      </g>
    </svg>

    <svg v-else-if="coverKey === 'check'" viewBox="0 0 380 164" preserveAspectRatio="xMidYMid meet">
      <g fill="none" stroke="currentColor" stroke-linejoin="round" stroke-linecap="round">
        <rect x="32" y="24" width="316" height="116" rx="14" stroke-width="1.8" fill="var(--content)" fill-opacity=".7" />
        <path d="M52 85H328M52 55H328M52 115H328M92 38V126M142 38V126M192 38V126M242 38V126M292 38V126" stroke-opacity=".15" />
        <path d="M52 85H85L96 69 111 102 132 43 154 119 171 85H201L213 65 228 97 241 85H267" stroke-width="3.5" />
        <circle cx="299" cy="85" r="21" fill="currentColor" fill-opacity=".12" stroke-width="2" />
        <path d="m289 85 7 7 13-15" stroke-width="3" />
      </g>
    </svg>

    <svg v-else viewBox="0 0 480 210" preserveAspectRatio="xMidYMid meet">
      <g fill="var(--content)" stroke="currentColor" stroke-width="2.5" stroke-linejoin="round">
        <path d="M69 60v89a65 20 0 0 0 130 0V60" />
        <ellipse cx="134" cy="60" rx="65" ry="20" />
        <path d="M69 90a65 20 0 0 0 130 0m-130 30a65 20 0 0 0 130 0" fill="none" />
        <path class="flow-line" d="M199 105H284" />
        <path d="m274 98 10 7-10 7" fill="none" />
        <rect x="313" y="43" width="94" height="103" rx="10" />
        <rect x="302" y="54" width="94" height="103" rx="10" />
        <rect x="291" y="65" width="94" height="103" rx="10" />
        <path d="M311 121h54m-54 14h38" stroke-linecap="round" />
      </g>
      <text x="338" y="104" fill="currentColor" text-anchor="middle" font-size="21">SQL</text>
    </svg>
  </div>
</template>
