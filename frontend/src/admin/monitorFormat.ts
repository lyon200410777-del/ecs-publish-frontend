import type { StorageInfo, TlsInfo } from './client'

export type AccessLogKind = 'all' | 'anomaly'

export function buildMonitorPath(refresh: boolean): string {
  return refresh ? '/monitor?refresh=true' : '/monitor'
}

export function buildAccessLogsPath(kind: AccessLogKind, q: string, limit: number): string {
  const params = new URLSearchParams()
  params.set('kind', kind)
  params.set('limit', String(limit))
  const keyword = q.trim()
  if (keyword) params.set('q', keyword)
  return '/access-logs?' + params.toString()
}

export function formatBytes(bytes: number | null | undefined): string {
  if (bytes == null || !Number.isFinite(bytes) || bytes < 0) return '—'
  if (bytes < 1024) return `${Math.round(bytes)} B`
  const units = ['KB', 'MB', 'GB', 'TB']
  let value = bytes / 1024
  let index = 0
  while (value >= 1024 && index < units.length - 1) {
    value /= 1024
    index++
  }
  return `${value.toFixed(1)} ${units[index]}`
}

export function usagePercent(used: number, max: number): number {
  if (!Number.isFinite(used) || !Number.isFinite(max) || max <= 0) return 0
  return Math.min(100, Math.max(0, Math.round((used / max) * 100)))
}

export function shortCommit(commit: string | null | undefined): string {
  const trimmed = commit?.trim()
  return trimmed ? trimmed.slice(0, 7) : 'dev'
}

const tlsStatusMap: Record<TlsInfo['status'], { label: string; tone: string }> = {
  ok: { label: '证书正常', tone: 'pill-ok' },
  expiring: { label: '即将到期', tone: 'pill-warn' },
  expired: { label: '已过期', tone: 'pill-error' },
  error: { label: '探测失败', tone: 'pill-error' },
  disabled: { label: '未启用探测', tone: 'pill-muted' },
}

export function tlsStatusMeta(status: TlsInfo['status']): { label: string; tone: string } {
  return tlsStatusMap[status]
}

const tlsErrorLabels: Record<string, string> = {
  TIMEOUT: '连接或握手超时',
  CONNECT_FAILED: '无法连接宿主机 443 端口',
  CERT_EXPIRED: '证书已过期或尚未生效',
  UNTRUSTED_CERT: '证书链不受 JVM 默认信任库信任',
  HOSTNAME_MISMATCH: '证书域名与 SNI 不匹配',
  INVALID_SNI: '未配置有效的 SNI 域名',
  HANDSHAKE_FAILED: 'TLS 握手失败',
}

export function tlsErrorLabel(errorCode: string | null): string {
  if (errorCode == null) return ''
  return tlsErrorLabels[errorCode] ?? errorCode
}

const storageStatusMap: Record<StorageInfo['status'], { label: string; tone: string }> = {
  ok: { label: '目录正常', tone: 'pill-ok' },
  missing: { label: '目录不存在', tone: 'pill-warn' },
  unreadable: { label: '无法读取', tone: 'pill-error' },
}

export function storageStatusMeta(status: StorageInfo['status']): { label: string; tone: string } {
  return storageStatusMap[status]
}

export function httpStatusTone(status: number): string {
  if (status >= 500) return 'pill-error'
  if (status >= 400) return 'pill-warn'
  if (status >= 300) return 'pill-c1'
  if (status >= 200) return 'pill-ok'
  return 'pill-muted'
}

const logTimeFormat = new Intl.DateTimeFormat('zh-CN', {
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
  hour12: false,
})

export function formatLogTime(value: string): string {
  return logTimeFormat.format(new Date(value))
}
