<script setup lang="ts">
import { computed, onUnmounted, ref } from 'vue'
import type { Script } from '../api'
import { tokenizeBashLine } from '../utils/bashHighlight'
import UiIcon from './UiIcon.vue'

const props = defineProps<{ script: Script; inline?: boolean }>()
const lines = computed(() => props.script.content.split(/\r?\n/).slice(0, props.script.lineCount).map(tokenizeBashLine))
const flowParts = computed(() => props.script.flow.split(/\s*(→|↔)\s*/).filter(Boolean))
const toast = ref('')
let hideTimer: number

async function copyScript() {
  try {
    await navigator.clipboard.writeText(props.script.content)
    toast.value = '脚本已复制'
  } catch {
    toast.value = '无法访问剪贴板，请选中代码手动复制'
  }
  window.clearTimeout(hideTimer)
  hideTimer = window.setTimeout(() => { toast.value = '' }, 2200)
}
onUnmounted(() => window.clearTimeout(hideTimer))
</script>

<template>
  <section class="min-w-0" :class="inline ? 'pt-2' : ''">
    <div class="flex items-start justify-between gap-4 pb-4">
      <div class="min-w-0 space-y-1.5">
        <h3 class="flex items-center gap-2 font-mono text-base font-bold">
          <UiIcon name="terminal" class="size-[18px] shrink-0 text-link" />{{ script.slug }}
        </h3>
        <p class="text-sm text-code">{{ script.tagline }}</p>
        <p v-if="flowParts.length" class="flex flex-wrap items-center gap-x-1.5 gap-y-0.5 font-mono text-xs leading-5 text-muted">
          <span v-for="(part, i) in flowParts" :key="i"
            :class="part === '→' || part === '↔' ? 'text-link/80' : ''">{{ part }}</span>
        </p>
      </div>
      <button type="button" class="primary-button shrink-0" @click="copyScript">
        <UiIcon name="copy" class="size-3.5" />复制
      </button>
    </div>
    <pre class="code-well max-h-[60vh] overflow-auto py-3 font-mono text-[13px] leading-[1.85] text-code" tabindex="0"
      :aria-label="script.slug + ' 源码'"><code><span v-for="(line, index) in lines" :key="index" :data-line="index + 1" class="code-line"><span v-for="(tok, i) in line" :key="i" :class="'tok-' + tok.kind">{{ tok.text }}</span></span></code></pre>
    <div class="flex items-center justify-between gap-3 pt-3 font-mono text-xs text-muted">
      <span>{{ script.sourcePath }}</span><span class="shrink-0 tabular-nums">{{ script.lineCount }} 行</span>
    </div>
    <Teleport to="body">
      <div v-if="toast" role="status" class="card toast-pop fixed inset-x-0 bottom-6 z-30 mx-auto w-fit max-w-[90vw] px-5 py-3 text-sm shadow-lg">
        {{ toast }}
      </div>
    </Teleport>
  </section>
</template>

<style scoped>
.code-line {
  display: block;
  width: max-content;
  min-width: 100%;
  padding-right: 1rem;
}
.code-line::before {
  content: attr(data-line);
  display: inline-block;
  width: 3.25rem;
  padding-right: 1rem;
  margin-right: 1rem;
  border-right: 1px solid color-mix(in srgb, var(--border) 75%, transparent);
  text-align: right;
  color: var(--muted-foreground);
  user-select: none;
}
</style>
