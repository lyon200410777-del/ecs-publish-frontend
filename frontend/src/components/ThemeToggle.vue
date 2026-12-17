<script setup lang="ts">
import { ref } from 'vue'
import UiIcon from './UiIcon.vue'

const light = ref(document.documentElement.dataset.theme === 'light')

function toggleTheme() {
  light.value = !light.value
  const theme = light.value ? 'light' : 'dark'
  document.documentElement.dataset.theme = theme
  try {
    localStorage.setItem('theme', theme)
  } catch {
    // 隐私模式下保留当前页面的选择即可。
  }
}
</script>

<template>
  <button type="button" class="icon-button" :aria-label="light ? '切换深色模式' : '切换浅色模式'" @click="toggleTheme">
    <UiIcon :name="light ? 'moon' : 'sun'" class="size-[18px]" />
  </button>
</template>
