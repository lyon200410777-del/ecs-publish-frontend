<script setup lang="ts">
import { fetchScript } from '../api'
import { useResource } from '../useResource'
import ScriptPanel from './ScriptPanel.vue'

const props = defineProps<{ slug: string; inline?: boolean }>()
const { data, error, load } = useResource(() => fetchScript(props.slug))
</script>

<template>
  <ScriptPanel v-if="data" :script="data" :inline="inline" />
  <div v-else class="p-5 text-sm text-muted" :class="inline ? 'sub-card' : 'card'" role="status">
    <template v-if="error">
      脚本 {{ slug }} 暂时不可用
      <button class="ml-2 text-link" @click="load">重试</button>
    </template>
    <span v-else>正在加载 {{ slug }}…</span>
  </div>
</template>
