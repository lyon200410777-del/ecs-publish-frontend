<script setup lang="ts">
const tone = defineModel<string>({ required: true })
const colors = [
  ['pill-c1', '蓝色'], ['pill-c2', '青色'], ['pill-c3', '橙色'], ['pill-c4', '紫色'],
  ['pill-ok', '绿色'], ['pill-warn', '黄色'], ['pill-error', '红色'], ['pill-muted', '灰色'],
]
</script>

<template>
  <label class="field">
    <span>标签颜色 <span class="pill ml-1" :class="tone || 'pill-muted'">示例</span></span>
    <select v-model="tone">
      <option v-if="!colors.some(item => item[0] === tone)" :value="tone">{{ tone || '默认' }}</option>
      <option v-for="[value, label] in colors" :key="value" :value="value">{{ label }}</option>
    </select>
  </label>
</template>
