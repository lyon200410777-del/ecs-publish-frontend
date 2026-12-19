<script setup lang="ts">
import { computed, ref } from 'vue'
import { useResource } from '../useResource'
import { admin, formatTime, formatUptime, type AccessEntry, type MonitorSnapshot } from './client'
import {
  buildAccessLogsPath,
  buildMonitorPath,
  formatBytes,
  formatLogTime,
  httpStatusTone,
  shortCommit,
  storageStatusMeta,
  tlsErrorLabel,
  tlsStatusMeta,
  usagePercent,
  type AccessLogKind,
} from './monitorFormat'

const forceTls = ref(false)
const monitor = useResource(() => admin<MonitorSnapshot>(buildMonitorPath(forceTls.value)))

const kind = ref<AccessLogKind>('all')
const query = ref('')
const limit = ref(50)
const logs = useResource(() => admin<AccessEntry[]>(buildAccessLogsPath(kind.value, query.value, limit.value)))

const counts = new Intl.NumberFormat('zh-CN')
const snapshot = computed(() => monitor.data.value)

const tlsMeta = computed(() => snapshot.value ? tlsStatusMeta(snapshot.value.tls.status) : { label: '', tone: 'pill-muted' })
const storageMeta = computed(() => snapshot.value ? storageStatusMeta(snapshot.value.storage.status) : { label: '', tone: 'pill-muted' })

const heapPct = computed(() => snapshot.value ? usagePercent(snapshot.value.jvm.heapUsedMb, snapshot.value.jvm.heapMaxMb) : 0)
const heapTone = computed(() => heapPct.value >= 85 ? 'meter-error' : heapPct.value >= 70 ? 'meter-warn' : '')

const diskStats = computed(() => {
  const storage = snapshot.value?.storage
  if (!storage || storage.filesystemTotalBytes == null || storage.filesystemUsableBytes == null) return null
  const usedBytes = Math.max(0, storage.filesystemTotalBytes - storage.filesystemUsableBytes)
  return { usedBytes, diskPct: usagePercent(usedBytes, storage.filesystemTotalBytes) }
})

function reload(force: boolean) {
  forceTls.value = force
  const monitorRequest = monitor.load()
  forceTls.value = false
  return Promise.all([monitorRequest, logs.load()])
}

function selectKind(next: AccessLogKind) {
  kind.value = next
  void logs.load()
}

function clearQuery() {
  query.value = ''
  void logs.load()
}
</script>

<template>
  <div class="space-y-5">
    <div class="heading">
      <h1>监控日志</h1>
      <div class="tools">
        <button class="secondary" :disabled="monitor.loading.value || logs.loading.value" @click="reload(false)">刷新</button>
        <button class="primary-button" :disabled="monitor.loading.value || logs.loading.value" @click="reload(true)">重新探测 TLS</button>
      </div>
    </div>

    <div v-if="monitor.error.value" class="card flex items-center justify-between gap-3 p-5 text-sm text-error" role="alert">
      {{ monitor.error.value }} <button class="primary-button" @click="reload(false)">重试</button>
    </div>
    <p v-if="!snapshot && monitor.loading.value" class="card p-5 text-sm text-muted" role="status">正在加载监控数据…</p>
    <template v-else-if="snapshot">
      <div class="grid items-start gap-5 lg:grid-cols-2">
        <section class="card space-y-4 p-5 sm:p-6">
          <div class="heading">
            <h2>Nginx 与 TLS 证书</h2>
            <div class="tools">
              <span v-if="snapshot.tls.stale" class="pill pill-warn">旧缓存</span>
              <span class="pill" :class="tlsMeta.tone">{{ tlsMeta.label }}</span>
            </div>
          </div>
          <p v-if="snapshot.tls.status === 'disabled'" class="sub-card p-3 text-sm text-muted">
            当前环境未启用 TLS 探测（本地调试默认关闭，生产容器通过宿主机 443 探测）。
          </p>
          <dl v-else class="space-y-2">
            <div v-if="snapshot.tls.errorCode" class="sub-card flex flex-wrap items-center justify-between gap-3 p-3 text-sm text-error">
              <dt>{{ tlsErrorLabel(snapshot.tls.errorCode) }}</dt>
              <dd><code class="font-mono text-xs">{{ snapshot.tls.errorCode }}</code></dd>
            </div>
            <div class="sub-card flex justify-between gap-3 p-3 text-sm">
              <dt class="text-muted">剩余有效期</dt>
              <dd>{{ snapshot.tls.daysRemaining != null ? snapshot.tls.daysRemaining + ' 天' : '—' }}</dd>
            </div>
            <div class="sub-card flex justify-between gap-3 p-3 text-sm">
              <dt class="text-muted">证书到期</dt>
              <dd>{{ snapshot.tls.notAfter ? formatTime(snapshot.tls.notAfter) : '—' }}</dd>
            </div>
            <div class="sub-card flex justify-between gap-3 p-3 text-sm">
              <dt class="shrink-0 text-muted">覆盖域名</dt>
              <dd class="text-right">{{ snapshot.tls.dnsNames.length ? snapshot.tls.dnsNames.join(' · ') : (snapshot.tls.subject || '—') }}</dd>
            </div>
            <div class="sub-card flex justify-between gap-3 p-3 text-sm">
              <dt class="text-muted">签发机构</dt>
              <dd class="text-right">{{ snapshot.tls.issuer || '—' }}</dd>
            </div>
            <div class="sub-card flex justify-between gap-3 p-3 text-sm">
              <dt class="text-muted">探测耗时</dt>
              <dd>
                {{ snapshot.tls.handshakeMs != null ? snapshot.tls.handshakeMs + ' ms' : '—' }}
                <span v-if="snapshot.tls.checkedAt" class="text-xs text-muted">（{{ formatTime(snapshot.tls.checkedAt) }}）</span>
              </dd>
            </div>
          </dl>
        </section>

        <section class="card space-y-4 p-5 sm:p-6">
          <div class="heading">
            <h2>数据库</h2>
            <span class="pill" :class="snapshot.database.ok ? 'pill-ok' : 'pill-error'">{{ snapshot.database.ok ? '正常' : '异常' }}</span>
          </div>
          <dl class="space-y-2">
            <div class="sub-card flex justify-between gap-3 p-3 text-sm">
              <dt class="text-muted">数据库引擎</dt>
              <dd class="text-right">{{ [snapshot.database.product, snapshot.database.version].filter(Boolean).join(' ') || '—' }}</dd>
            </div>
            <div class="sub-card flex justify-between gap-3 p-3 text-sm">
              <dt class="text-muted">探针延迟</dt>
              <dd>{{ snapshot.database.ok ? snapshot.database.latencyMs.toFixed(2) + ' ms' : '—' }}</dd>
            </div>
            <div class="sub-card flex justify-between gap-3 p-3 text-sm">
              <dt class="shrink-0 text-muted">连接池</dt>
              <dd class="text-right">
                {{ snapshot.database.maxConnections != null
                  ? (snapshot.database.activeConnections ?? 0) + ' 活跃 / ' + (snapshot.database.idleConnections ?? 0) + ' 空闲 / 共 ' + (snapshot.database.totalConnections ?? 0) + '（上限 ' + snapshot.database.maxConnections + '）'
                  : '—' }}
              </dd>
            </div>
            <div class="sub-card flex justify-between gap-3 p-3 text-sm">
              <dt class="text-muted">等待连接线程</dt>
              <dd>{{ snapshot.database.waitingThreads != null ? String(snapshot.database.waitingThreads) : '—' }}</dd>
            </div>
          </dl>
        </section>

        <section class="card space-y-4 p-5 sm:p-6">
          <div class="heading">
            <h2>应用与 JVM</h2>
            <span class="pill pill-c1 font-mono">v{{ snapshot.build.version }}</span>
          </div>
          <div class="sub-card p-3 space-y-2">
            <div class="flex items-center justify-between gap-3 text-sm">
              <span class="text-muted">JVM 堆内存</span>
              <span>{{ snapshot.jvm.heapUsedMb.toFixed(1) }} / {{ snapshot.jvm.heapMaxMb }} MB ({{ heapPct }}%)</span>
            </div>
            <div class="meter-track" role="progressbar" :aria-valuenow="heapPct" aria-valuemin="0" aria-valuemax="100" aria-label="JVM 堆内存使用率">
              <div class="meter-fill" :class="heapTone" :style="{ width: heapPct + '%' }"></div>
            </div>
          </div>
          <dl class="space-y-2">
            <div class="sub-card flex justify-between gap-3 p-3 text-sm">
              <dt class="text-muted">非堆与线程</dt>
              <dd>{{ snapshot.jvm.nonHeapUsedMb.toFixed(1) }} MB · {{ snapshot.jvm.liveThreads }} 线程 · {{ snapshot.jvm.processors }} 核</dd>
            </div>
            <div class="sub-card flex justify-between gap-3 p-3 text-sm">
              <dt class="text-muted">GC 累计</dt>
              <dd>{{ snapshot.jvm.gcCount }} 次 · {{ snapshot.jvm.gcTimeMs }} ms</dd>
            </div>
            <div class="sub-card flex justify-between gap-3 p-3 text-sm">
              <dt class="text-muted">运行时长</dt>
              <dd>{{ formatUptime(snapshot.jvm.uptimeSec) }}</dd>
            </div>
            <div class="sub-card flex justify-between gap-3 p-3 text-sm">
              <dt class="text-muted">构建版本</dt>
              <dd>{{ shortCommit(snapshot.build.commit) }} · {{ snapshot.build.runtime }}</dd>
            </div>
          </dl>
        </section>

        <section class="card space-y-4 p-5 sm:p-6">
          <div class="heading">
            <h2>上传存储</h2>
            <span class="pill" :class="storageMeta.tone">{{ storageMeta.label }}</span>
          </div>
          <div v-if="diskStats" class="sub-card p-3 space-y-2">
            <div class="flex items-center justify-between gap-3 text-sm">
              <span class="text-muted">所在分区空间</span>
              <span>{{ formatBytes(snapshot.storage.filesystemUsableBytes) }} 可用 / 共 {{ formatBytes(snapshot.storage.filesystemTotalBytes) }} ({{ diskStats.diskPct }}% 已用)</span>
            </div>
            <div class="meter-track" role="progressbar" :aria-valuenow="diskStats.diskPct" aria-valuemin="0" aria-valuemax="100" aria-label="上传存储分区空间使用率">
              <div class="meter-fill" :style="{ width: diskStats.diskPct + '%' }"></div>
            </div>
          </div>
          <dl class="space-y-2">
            <div class="sub-card flex justify-between gap-3 p-3 text-sm">
              <dt class="text-muted">配图文件</dt>
              <dd>{{ snapshot.storage.files }} 个</dd>
            </div>
            <div class="sub-card flex justify-between gap-3 p-3 text-sm">
              <dt class="text-muted">配图体积</dt>
              <dd>{{ formatBytes(snapshot.storage.uploadBytes) }}</dd>
            </div>
            <div class="sub-card flex justify-between gap-3 p-3 text-sm">
              <dt class="text-muted">最近扫描</dt>
              <dd>{{ formatTime(snapshot.storage.scannedAt) }}</dd>
            </div>
          </dl>
        </section>
      </div>

      <section class="card p-5 space-y-4">
        <div class="heading">
          <h2>容器流量统计</h2>
          <span class="text-xs text-muted">自 {{ formatTime(snapshot.traffic.startedAt) }} 启动累计 · 容器重启后重置</span>
        </div>
        <div class="grid grid-cols-2 gap-3 sm:grid-cols-5">
          <div class="sub-card p-3">
            <p class="text-xs text-muted">总请求</p>
            <p class="mt-1 font-mono text-lg font-bold">{{ counts.format(snapshot.traffic.total) }}</p>
          </div>
          <div class="sub-card p-3">
            <p class="text-xs text-muted">2xx</p>
            <p class="mt-1 font-mono text-lg font-bold">{{ counts.format(snapshot.traffic.s2xx) }}</p>
          </div>
          <div class="sub-card p-3">
            <p class="text-xs text-muted">3xx</p>
            <p class="mt-1 font-mono text-lg font-bold">{{ counts.format(snapshot.traffic.s3xx) }}</p>
          </div>
          <div class="sub-card p-3">
            <p class="text-xs text-muted">4xx</p>
            <p class="mt-1 font-mono text-lg font-bold" :style="snapshot.traffic.s4xx > 0 ? { color: 'var(--warning)' } : undefined">
              {{ counts.format(snapshot.traffic.s4xx) }}
            </p>
          </div>
          <div class="sub-card p-3">
            <p class="text-xs text-muted">5xx</p>
            <p class="mt-1 font-mono text-lg font-bold" :class="snapshot.traffic.s5xx > 0 ? 'text-error' : ''">
              {{ counts.format(snapshot.traffic.s5xx) }}
            </p>
          </div>
        </div>
        <div class="grid gap-4 md:grid-cols-2">
          <div class="sub-card p-3">
            <h3 class="mb-2 text-sm font-semibold">热点路径（近似排行）</h3>
            <p v-if="!snapshot.traffic.topPaths.length" class="text-sm text-muted">暂无数据</p>
            <ul v-else class="space-y-1.5">
              <li v-for="item in snapshot.traffic.topPaths" :key="item.value" class="flex items-center justify-between gap-3 text-xs">
                <code class="min-w-0 truncate font-mono">{{ item.value }}</code>
                <span class="shrink-0 text-right font-mono text-muted">{{ counts.format(item.count) }}</span>
              </li>
            </ul>
          </div>
          <div class="sub-card p-3">
            <h3 class="mb-2 text-sm font-semibold">活跃来源 IP（近似排行）</h3>
            <p v-if="!snapshot.traffic.topIps.length" class="text-sm text-muted">暂无数据</p>
            <ul v-else class="space-y-1.5">
              <li v-for="item in snapshot.traffic.topIps" :key="item.value" class="flex items-center justify-between gap-3 text-xs">
                <code class="min-w-0 truncate font-mono">{{ item.value }}</code>
                <span class="shrink-0 text-right font-mono text-muted">{{ counts.format(item.count) }}</span>
              </li>
            </ul>
          </div>
        </div>
      </section>
    </template>

    <section class="card p-5 space-y-4">
      <div class="heading">
        <h2>访问与异常日志</h2>
        <div class="tools">
          <button type="button" class="tab-link rounded-full px-3 py-1 text-xs font-medium"
            :aria-pressed="kind === 'all'" @click="selectKind('all')">全部请求</button>
          <button type="button" class="tab-link rounded-full px-3 py-1 text-xs font-medium"
            :aria-pressed="kind === 'anomaly'" @click="selectKind('anomaly')">仅异常 (4xx/5xx)</button>
          <form class="tools" @submit.prevent="logs.load()">
            <input v-model.trim="query" class="inline-input" maxlength="64" placeholder="筛选路径 / IP / 方法 / UA" aria-label="日志关键词" />
            <select v-model.number="limit" class="inline-select" aria-label="显示条数" @change="logs.load()">
              <option :value="50">最近 50 条</option>
              <option :value="100">最近 100 条</option>
              <option :value="200">最近 200 条</option>
            </select>
            <button class="secondary" :disabled="logs.loading.value">筛选</button>
            <button v-if="query" type="button" class="secondary" :disabled="logs.loading.value" @click="clearQuery">清空</button>
          </form>
        </div>
      </div>
      <p class="hint">仅记录经 Nginx 转发进入应用容器的请求（内存保留最近 500 条访问与 200 条异常），不含公网 Nginx 直接 444 丢弃或 404 拦截的扫描。</p>
      <p v-if="logs.error.value" role="alert" class="text-sm text-error">
        {{ logs.error.value }} <button class="ml-2 text-link" @click="logs.load()">重试</button>
      </p>
      <p v-else-if="logs.loading.value && !logs.data.value?.length" role="status" class="text-sm text-muted">正在加载访问日志…</p>
      <p v-else-if="!logs.data.value?.length" class="empty">暂无访问日志</p>
      <div v-else class="overflow-x-auto">
        <table class="log-table">
          <thead>
            <tr>
              <th>时间</th>
              <th>状态</th>
              <th>方法</th>
              <th>路径</th>
              <th>耗时</th>
              <th>来源 IP</th>
              <th>User-Agent</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(entry, index) in logs.data.value" :key="entry.at + '|' + entry.ip + '|' + entry.path + '|' + index">
              <td class="whitespace-nowrap font-mono">{{ formatLogTime(entry.at) }}</td>
              <td><span class="pill" :class="httpStatusTone(entry.status)">{{ entry.status }}</span></td>
              <td class="font-mono">{{ entry.method }}</td>
              <td class="max-w-72 truncate font-mono" :title="entry.path">{{ entry.path }}</td>
              <td class="whitespace-nowrap font-mono">{{ entry.durationMs }} ms</td>
              <td class="font-mono">{{ entry.ip }}</td>
              <td class="max-w-56 truncate" :title="entry.userAgent">{{ entry.userAgent }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </div>
</template>
