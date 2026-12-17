<script setup lang="ts">
import { useResource } from '../useResource'
import { follow } from '../navigation'
import { admin, formatTime, type Dashboard } from './client'

const captions = {
  posts: '文章总数', publishedPosts: '已发布', views: '总浏览量',
  scripts: '脚本', repos: '仓库', releases: '发布记录',
} as const

const { data, loading, error, load } = useResource(() => admin<Dashboard>('/dashboard'))
const counts = new Intl.NumberFormat('zh-CN')

function uptime(seconds: number) {
  const hours = Math.floor(seconds / 3600)
  const minutes = Math.floor(seconds % 3600 / 60)
  if (hours) return hours + ' 小时 ' + minutes + ' 分钟'
  if (minutes) return minutes + ' 分钟'
  return seconds + ' 秒'
}
</script>

<template>
  <div class="heading">
    <h1>概览</h1>
    <button class="secondary" :disabled="loading" @click="load">刷新</button>
  </div>
  <div v-if="error" class="card flex items-center justify-between gap-3 p-5 text-sm text-error" role="alert">
    {{ error }} <button class="primary-button" @click="load">重试</button>
  </div>
  <p v-else-if="loading" class="card p-5 text-sm text-muted" role="status">正在加载概览…</p>
  <div v-else-if="data" class="space-y-5">
    <dl class="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
      <div v-for="(caption, key) in captions" :key="key" class="card min-w-0 p-4">
        <dt class="text-sm text-muted">{{ caption }}</dt>
        <dd class="mt-1 font-mono text-xl font-bold">{{ counts.format(data.stats[key]) }}</dd>
      </div>
    </dl>
    <div class="grid items-start gap-5 lg:grid-cols-[2fr_3fr]">
      <section class="card p-5">
        <div class="mb-4 flex items-center justify-between gap-2">
          <h2 class="font-semibold">运行状态</h2>
          <span class="pill" :class="data.runtime.ok ? 'pill-ok' : 'pill-error'">{{ data.runtime.ok ? '正常' : '异常' }}</span>
        </div>
        <dl class="space-y-2 text-sm">
          <div class="sub-card flex justify-between gap-2 p-3"><dt class="text-muted">JVM 堆</dt><dd>{{ data.runtime.memUsedMb.toFixed(1) }} / {{ data.runtime.memLimitMb }} MB</dd></div>
          <div class="sub-card flex justify-between gap-2 p-3"><dt class="text-muted">MySQL 探测</dt><dd>{{ data.runtime.latencyMs.toFixed(2) }} ms</dd></div>
          <div class="sub-card flex justify-between gap-2 p-3"><dt class="text-muted">运行时长</dt><dd>{{ uptime(data.runtime.uptimeSec) }}</dd></div>
        </dl>
      </section>
      <section class="card p-5">
        <div class="heading mb-4">
          <h2>最近操作</h2>
          <a href="/admin/ops" class="text-xs text-link" @click="follow">查看审计日志 →</a>
        </div>
        <p v-if="!data.auditLogs.length" class="text-sm text-muted">暂无操作记录</p>
        <ul v-else class="divide-y divide-line">
          <li v-for="log in data.auditLogs" :key="log.id" class="flex flex-wrap items-start justify-between gap-2 py-2.5 first:pt-0 last:pb-0">
            <p class="text-sm">{{ log.summary }} <code class="ml-1 text-xs text-link">{{ log.action }}</code></p>
            <time class="text-xs text-muted" :datetime="log.createdAt">{{ formatTime(log.createdAt) }}</time>
          </li>
        </ul>
      </section>
    </div>
  </div>
</template>
