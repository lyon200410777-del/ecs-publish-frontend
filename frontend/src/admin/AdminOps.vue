<script setup lang="ts">
import { ref } from 'vue'
import type { Release } from '../api'
import { useResource } from '../useResource'
import { admin, endSession, formatTime, type AuditLog, type Session } from './client'
import { useAction } from './useAction'

const releases = useResource(() => admin<Release[]>('/releases'))
const logs = useResource(() => admin<AuditLog[]>('/audit-logs'))
const sessions = useResource(() => admin<Session[]>('/sessions'))
const currentPassword = ref('')
const newPassword = ref('')
const { busy: revoking, error: sessionError, run: revokeAction } = useAction()
const { busy: changing, error: passwordError, run: passwordAction } = useAction()
const releaseTone = { live: 'pill-ok', ok: 'pill-c1', rolled_back: 'pill-warn', failed: 'pill-error' }
const releaseLabel: Record<Release['status'], string> = {
  live: '当前线上',
  ok: '已发布',
  rolled_back: '已回滚',
  failed: '失败',
}

function revoke(session: Session) {
  if (revoking.value || !window.confirm('注销这个会话？')) return
  void revokeAction(async () => {
    await admin('/sessions/' + session.id, 'DELETE')
    if (session.current) endSession(false, '当前会话已注销')
    else await Promise.all([sessions.load(), logs.load()])
  })
}

function changePassword() {
  void passwordAction(async () => {
    await admin('/password', 'PUT', {
      currentPassword: currentPassword.value, newPassword: newPassword.value,
    })
    endSession(false, '密码已更新，请重新登录')
  })
}
</script>

<template>
  <div class="heading"><h1>运维与安全</h1></div>
  <div class="grid items-start gap-5 lg:grid-cols-2">
    <section class="card p-5 sm:p-6">
      <h2 class="mb-4 font-semibold">发布记录</h2>
      <p v-if="releases.error.value" role="alert" class="text-sm text-error">
        {{ releases.error.value }} <button class="ml-2 text-link" @click="releases.load()">重试</button>
      </p>
      <p v-else-if="releases.loading.value" role="status" class="text-sm text-muted">正在加载发布记录…</p>
      <p v-else-if="!releases.data.value?.length" class="text-sm text-muted">暂无发布记录</p>
      <ul v-else class="max-h-80 divide-y divide-line overflow-y-auto pr-2">
        <li v-for="item in releases.data.value" :key="item.id" class="space-y-1 py-3 first:pt-0 last:pb-0">
          <div class="flex flex-wrap items-center gap-2">
            <strong class="font-mono text-sm">{{ item.version }}</strong>
            <span class="pill" :class="releaseTone[item.status]">{{ releaseLabel[item.status] ?? item.status }}</span>
          </div>
          <p class="text-sm text-code">{{ item.note }}</p>
          <div class="flex flex-wrap gap-x-3 text-xs text-muted">
            <time :datetime="item.deployedAt">{{ formatTime(item.deployedAt) }}</time>
            <span>{{ item.durationSec }}s</span>
            <code v-if="item.imageDigest" :title="item.imageDigest">{{ item.imageDigest.replace(/^sha256:/, '').slice(0, 12) }}</code>
          </div>
        </li>
      </ul>
    </section>

    <section class="card p-5 sm:p-6">
      <h2 class="mb-4 font-semibold">活跃会话</h2>
      <p v-if="sessionError" role="alert" class="mb-3 text-sm text-error">{{ sessionError }}</p>
      <p v-if="sessions.error.value" role="alert" class="text-sm text-error">
        {{ sessions.error.value }} <button class="ml-2 text-link" @click="sessions.load()">重试</button>
      </p>
      <p v-else-if="sessions.loading.value" role="status" class="text-sm text-muted">正在加载会话…</p>
      <p v-else-if="!sessions.data.value?.length" class="text-sm text-muted">暂无会话</p>
      <ul v-else class="max-h-80 divide-y divide-line overflow-y-auto pr-2">
        <li v-for="session in sessions.data.value" :key="session.id" class="flex items-start justify-between gap-3 py-3 first:pt-0 last:pb-0">
          <div class="min-w-0 space-y-1">
            <p class="font-mono text-sm">{{ session.ip }} <span v-if="session.current" class="pill pill-c1">当前会话</span></p>
            <p class="text-xs text-muted">{{ session.userAgent }}</p>
            <p class="text-xs text-muted">{{ formatTime(session.createdAt) }} 登录 · {{ formatTime(session.expiresAt) }} 到期</p>
          </div>
          <button class="pill pill-error shrink-0" :disabled="revoking" @click="revoke(session)">注销</button>
        </li>
      </ul>
    </section>

    <section class="card p-5 sm:p-6">
      <h2 class="mb-4 font-semibold">审计日志</h2>
      <p v-if="logs.error.value" role="alert" class="text-sm text-error">
        {{ logs.error.value }} <button class="ml-2 text-link" @click="logs.load()">重试</button>
      </p>
      <p v-else-if="logs.loading.value" role="status" class="text-sm text-muted">正在加载审计日志…</p>
      <p v-else-if="!logs.data.value?.length" class="text-sm text-muted">暂无审计日志</p>
      <ul v-else class="max-h-96 divide-y divide-line overflow-y-auto pr-2">
        <li v-for="log in logs.data.value" :key="log.id" class="space-y-1 py-3 first:pt-0 last:pb-0">
          <p class="text-sm">{{ log.summary }} <code class="ml-1 text-xs text-link">{{ log.action }}</code></p>
          <p class="text-xs text-muted">{{ log.targetType }} · {{ log.targetKey }} · {{ log.ip }} · {{ formatTime(log.createdAt) }}</p>
        </li>
      </ul>
    </section>

    <form class="card space-y-4 p-5 sm:p-6" @submit.prevent="changePassword">
      <h2 class="font-semibold">修改密码</h2>
      <p class="text-sm text-muted">保存后，所有会话会退出。</p>
      <label class="grid gap-1.5 text-sm">
        当前密码
        <input v-model="currentPassword" class="sub-card px-3 py-2" type="password" autocomplete="current-password" maxlength="72" required />
      </label>
      <label class="grid gap-1.5 text-sm">
        新密码
        <input v-model="newPassword" class="sub-card px-3 py-2" type="password" autocomplete="new-password" minlength="8" maxlength="72" required />
      </label>
      <p v-if="passwordError" role="alert" class="text-sm text-error">{{ passwordError }}</p>
      <button class="primary-button" :disabled="changing">{{ changing ? '保存中…' : '更新密码' }}</button>
    </form>
  </div>
</template>
