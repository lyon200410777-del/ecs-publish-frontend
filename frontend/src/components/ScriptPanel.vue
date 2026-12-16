<script setup lang="ts">
import { computed, onUnmounted, ref } from 'vue'
import type { Script } from '../api'
import { tokenizeBashLine } from '../utils/bashHighlight'
import UiIcon from './UiIcon.vue'

const props = defineProps<{ script: Script; inline?: boolean }>()
const lines = computed(() => props.script.content.split(/\r?\n/).slice(0, props.script.lineCount).map(tokenizeBashLine))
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
  <section class="min-w-0 overflow-hidden" :class="inline ? 'sub-card' : 'card'">
    <div class="flex items-start justify-between gap-3 p-4 sm:p-5">
      <div class="min-w-0 space-y-2">
        <h2 class="flex items-center gap-2 font-mono font-bold">
          <UiIcon name="terminal" class="size-5 shrink-0 text-link" />{{ script.slug }}
        </h2>
        <p class="text-sm text-code">{{ script.tagline }}</p>
        <p class="font-mono text-xs leading-5 text-muted">{{ script.flow }}</p>
      </div>
      <button class="primary-button shrink-0" @click="copyScript">
        <UiIcon name="copy" class="size-3.5" />复制
      </button>
    </div>
    <pre class="max-h-[60vh] overflow-auto border-y border-line bg-content py-4 font-mono text-[13px] leading-[1.8] text-code" tabindex="0"
      :aria-label="script.slug + ' 源码'"><code><span v-for="(line, index) in lines" :key="index" :data-line="index + 1" class="code-line"><span v-for="(tok, i) in line" :key="i" :class="'tok-' + tok.kind">{{ tok.text }}</span></span></code></pre>
    <div class="flex items-center justify-between gap-3 px-4 py-3 font-mono text-xs text-muted sm:px-5">
      <span>{{ script.sourcePath }}</span><span class="shrink-0">{{ script.lineCount }} 行</span>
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
  border-right: 1px solid var(--border);
  text-align: right;
  color: var(--muted-foreground);
  user-select: none;
}
</style>
