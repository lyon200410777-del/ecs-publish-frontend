<script setup lang="ts">
import { computed } from 'vue'
import type { ModuleId } from '../navigation'
import TopologyDiagram from './TopologyDiagram.vue'
import ModuleGalaxy from './ModuleGalaxy.vue'
import CelestialBody from './CelestialBody.vue'

const props = defineProps<{
  active: ModuleId
  version: string
  counts: { posts: number; scripts: number; repos: number }
  activeScript?: string
}>()
defineEmits<{
  selectScript: [slug: string]
  selectRepo: [name: string]
}>()

const titles: Record<ModuleId, string> = {
  posts: '文章',
  scripts: '脚本库',
  cicd: 'CI/CD',
  repos: '仓库',
}

const stat = computed(() => {
  if (props.active === 'cicd') return `线上 v${props.version}`
  const unit = props.active === 'posts' ? '篇' : '个'
  return `共 ${props.counts[props.active]} ${unit}`
})
</script>

<template>
  <section class="relative">
    <CelestialBody :key="active" :kind="active"
      class="banner-ghost pointer-events-none absolute -top-14 right-0 size-48 xl:-top-8 xl:size-40" />
    <!-- 宽屏下左侧轨道已有主天体，此处不再重复小图标，避免双天体并排 -->
    <div class="relative flex items-center gap-3.5">
      <CelestialBody :kind="active" class="banner-body size-10 shrink-0 xl:hidden" />
      <h1 class="text-orbit text-[28px] font-extrabold leading-none tracking-tight sm:text-[32px]">{{ titles[active] }}</h1>
      <span class="pill pill-orbit font-mono tabular-nums">{{ stat }}</span>
    </div>

    <div class="relative mt-5">
      <TopologyDiagram v-if="active === 'cicd'" />
      <ModuleGalaxy v-else :kind="active" :active-script="activeScript"
        @select-script="$emit('selectScript', $event)" @select-repo="$emit('selectRepo', $event)" />
    </div>
  </section>
</template>
