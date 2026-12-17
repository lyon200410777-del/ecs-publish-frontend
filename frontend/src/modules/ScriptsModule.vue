<script setup lang="ts">
import { ref } from 'vue'
import type { ScriptCard } from '../api'
import ScriptDetail from '../components/ScriptDetail.vue'

const props = defineProps<{ scripts: ScriptCard[] }>()
const selected = ref(props.scripts[0]?.slug)
</script>

<template>
  <section class="space-y-4">
    <h1 class="sr-only">脚本库</h1>
    <div class="flex flex-wrap gap-2" role="group" aria-label="选择脚本">
      <button v-for="script in scripts" :key="script.slug" :aria-pressed="script.slug === selected"
        class="tab-link rounded-full border border-line px-3.5 py-2 font-mono text-[13px] font-semibold"
        @click="selected = script.slug">{{ script.slug }}</button>
    </div>
    <ScriptDetail v-if="selected" :key="selected" :slug="selected" />
    <p v-else class="card p-6 text-muted">暂无脚本</p>
  </section>
</template>
