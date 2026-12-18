<script setup lang="ts">
import type { Release } from '../api'

defineProps<{ releases: Release[] }>()

const steps = [
  {
    title: '推送版本标签',
    stage: 'GitHub',
    detail: '确认版本号一致后推送 release-v<版本号> 标签，触发自动校验与镜像构建。',
  },
  {
    title: '自动测试与冒烟',
    stage: 'GitHub Actions',
    detail: '先跑脚本换行检查、前后端测试与构建；再用真实 MySQL 8.0 起完整容器，验证登录、发文、上传、浏览量与备份导出。',
  },
  {
    title: '打包单容器镜像',
    stage: '阿里云 ACR',
    detail: '通过多阶段构建把前端静态资源、后端服务和部署脚本打进同一个镜像并推送，编译全在云端完成。',
  },
  {
    title: '内网拉取与切换',
    stage: '云效 Flow · ECS',
    detail: '走 VPC 内网拉取新镜像，从中提取最新部署脚本并原位替换（保留本机 .env 与上传目录），加锁防止并发发布后重启容器。',
  },
  {
    title: '三段探针与回滚',
    stage: 'deploy.sh',
    detail: '启动后依次确认存活、数据库就绪和版本号匹配（最多轮询 30 次）。全部通过才写入右侧发布记录并清理旧镜像；失败则自动切回上一版。',
  },
] as const

const principles = [
  { title: '构建与运行分离', detail: '编译与测试留在云端，ECS 只运行在线容器。' },
  { title: '配置与镜像分离', detail: '密钥和上传目录留在宿主机，发版只替换应用与脚本。' },
  { title: '发版可逆', detail: '上线前记录上一版镜像，异常自动回退，也支持手动回滚。' },
] as const

const statuses: Record<Release['status'], { label: string; tone: string }> = {
  live: { label: '当前线上', tone: 'pill-orbit' },
  ok: { label: '已发布', tone: 'pill-muted' },
  rolled_back: { label: '已回滚', tone: 'pill-warn' },
  failed: { label: '失败', tone: 'pill-error' },
}

const pad = (value: number) => String(value).padStart(2, '0')

function formatTime(value: string) {
  const date = new Date(value)
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

function describe(release: Release) {
  const note = release.note?.trim()
  if (note && note !== 'ECS deployment') return note
  return release.durationSec === 0 ? '初始版本记录' : '自动部署更新'
}

function metaLine(release: Release) {
  const time = formatTime(release.deployedAt)
  return release.durationSec ? `${time} · 耗时 ${release.durationSec}s` : time
}
</script>

<template>
  <div class="grid grid-cols-1 items-start gap-12 lg:grid-cols-[minmax(0,1.3fr)_minmax(0,1fr)] xl:gap-16">
    <section class="min-w-0 space-y-7" aria-label="CI/CD 发布流程">
      <h2 class="mb-4 text-xs font-medium tracking-[0.14em] text-muted">发布流程</h2>

      <ol>
        <li v-for="(step, index) in steps" :key="step.title"
          class="grid grid-cols-[28px_minmax(0,1fr)] gap-x-4 border-b border-line/45 py-4 first:pt-0 last:border-b-0 last:pb-0">
          <span class="pt-0.5 font-mono text-xs font-semibold text-link/80 tabular-nums" aria-hidden="true">{{ String(index + 1).padStart(2, '0') }}</span>
          <div class="min-w-0">
            <div class="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-1">
              <h3 class="text-[14.5px] font-bold tracking-tight">{{ step.title }}</h3>
              <span class="font-mono text-[11px] text-muted">{{ step.stage }}</span>
            </div>
            <p class="mt-1.5 text-[13.5px] leading-[1.75] text-muted">{{ step.detail }}</p>
          </div>
        </li>
      </ol>

      <div class="section-divider" aria-hidden="true"></div>

      <dl class="grid grid-cols-1 gap-x-8 gap-y-5 sm:grid-cols-3">
        <div v-for="(item, i) in principles" :key="item.title" class="min-w-0" :class="'tone-' + ((i + 2) % 4)">
          <dt class="inline-flex items-center gap-2 text-[13px] font-semibold text-code">
            <span class="tech-star-dot size-[6px]" aria-hidden="true"></span>
            {{ item.title }}
          </dt>
          <dd class="mt-1.5 text-xs leading-[1.7] text-muted">{{ item.detail }}</dd>
        </div>
      </dl>
    </section>

    <section class="min-w-0" aria-label="发布记录">
      <div class="mb-4 flex items-baseline justify-between gap-3">
        <h2 class="text-xs font-medium tracking-[0.14em] text-muted">发布记录</h2>
        <span v-if="releases.length" class="text-xs text-muted">最近 {{ releases.length }} 次</span>
      </div>
      <p v-if="!releases.length" class="text-sm text-muted">暂无发布记录</p>
      <ol v-else>
        <li v-for="(release, index) in releases" :key="release.id"
          class="relative grid grid-cols-[22px_minmax(0,1fr)] gap-x-3 pb-6 last:pb-0">
          <span v-if="index < releases.length - 1" class="meridian-line top-5 bottom-0" aria-hidden="true"></span>
          <span class="rel-dot mt-1.5 justify-self-center" :class="release.status" aria-hidden="true"></span>
          <div class="flex min-w-0 flex-wrap items-center gap-x-3 gap-y-1">
            <h3 class="font-mono text-[15px] font-bold">v{{ release.version }}</h3>
            <span class="pill" :class="statuses[release.status].tone">{{ statuses[release.status].label }}</span>
            <time class="font-mono text-xs text-muted sm:ml-auto" :datetime="release.deployedAt">{{ metaLine(release) }}</time>
            <p class="basis-full text-sm text-muted">{{ describe(release) }}</p>
          </div>
        </li>
      </ol>
    </section>
  </div>
</template>
