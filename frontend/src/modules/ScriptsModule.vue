<script setup lang="ts">
import type { ScriptCard } from '../api'
import ScriptDetail from '../components/ScriptDetail.vue'

defineProps<{ scripts: ScriptCard[]; selected: string }>()
defineEmits<{ select: [slug: string] }>()
</script>

<template>
  <section class="py-2 space-y-5">
    <h2 class="sr-only">脚本列表</h2>
    <div class="flex flex-wrap items-center gap-x-6 gap-y-2 border-b border-line/60" role="group" aria-label="选择脚本">
      <button v-for="script in scripts" :key="script.slug" type="button" :aria-pressed="script.slug === selected"
        class="orbit-tab relative inline-flex items-center gap-2 pb-3 font-mono text-[13px] font-semibold transition-colors"
        :class="script.slug === selected ? 'is-active text-foreground' : 'text-muted hover:text-foreground'"
        @click="$emit('select', script.slug)">
        <span class="orbit-tab-dot" aria-hidden="true"></span>{{ script.slug }}
      </button>
    </div>
    <ScriptDetail v-if="selected" :key="selected" :slug="selected" />
    <p v-else class="text-sm text-muted">暂无脚本</p>
  </section>
</template>
