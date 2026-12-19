import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { admin, formatUptime } from '../src/admin/client'
import {
  buildAccessLogsPath,
  buildMonitorPath,
  formatBytes,
  httpStatusTone,
  shortCommit,
  storageStatusMeta,
  tlsErrorLabel,
  tlsStatusMeta,
  usagePercent,
} from '../src/admin/monitorFormat'

vi.mock('../src/navigation', async () => {
  const { ref } = await import('vue')
  const path = ref('')
  return { pathname: path, navigate: (next: string) => { path.value = next } }
})

function success(data: unknown) {
  return Response.json({ code: 0, data, message: 'ok', timestamp: '2026-12-17T00:00:00Z' })
}

const fetchMock = vi.fn<typeof fetch>()

beforeEach(() => {
  vi.stubGlobal('fetch', fetchMock.mockReset())
})
afterEach(() => { vi.unstubAllGlobals() })

describe('formatUptime', () => {
  it('normalizes zero, negative and non-finite values', () => {
    expect(formatUptime(0)).toBe('0 秒')
    expect(formatUptime(-5)).toBe('0 秒')
    expect(formatUptime(Number.NaN)).toBe('0 秒')
    expect(formatUptime(Number.POSITIVE_INFINITY)).toBe('0 秒')
  })

  it('formats seconds, minutes, hours and days', () => {
    expect(formatUptime(45)).toBe('45 秒')
    expect(formatUptime(125)).toBe('2 分钟')
    expect(formatUptime(3720)).toBe('1 小时 2 分钟')
    expect(formatUptime(90060)).toBe('1 天 1 小时')
    expect(formatUptime(2 * 86400 + 5 * 3600 + 59)).toBe('2 天 5 小时')
  })
})

describe('formatBytes', () => {
  it('returns a placeholder for missing or invalid values', () => {
    expect(formatBytes(null)).toBe('—')
    expect(formatBytes(undefined)).toBe('—')
    expect(formatBytes(-1)).toBe('—')
    expect(formatBytes(Number.NaN)).toBe('—')
  })

  it('formats bytes across units', () => {
    expect(formatBytes(0)).toBe('0 B')
    expect(formatBytes(512)).toBe('512 B')
    expect(formatBytes(1536)).toBe('1.5 KB')
    expect(formatBytes(1024 * 1024 * 2.25)).toBe('2.3 MB')
    expect(formatBytes(1024 ** 3 * 1.5)).toBe('1.5 GB')
  })
})

describe('usagePercent and shortCommit', () => {
  it('clamps percentage and guards invalid values', () => {
    expect(usagePercent(50, 100)).toBe(50)
    expect(usagePercent(0, 100)).toBe(0)
    expect(usagePercent(150, 100)).toBe(100)
    expect(usagePercent(50, 0)).toBe(0)
    expect(usagePercent(Number.NaN, 100)).toBe(0)
  })

  it('shortens commits and falls back to dev', () => {
    expect(shortCommit('  abcdef1234567890  ')).toBe('abcdef1')
    expect(shortCommit('')).toBe('dev')
    expect(shortCommit(null)).toBe('dev')
    expect(shortCommit(undefined)).toBe('dev')
  })
})

describe('monitor paths', () => {
  it('builds monitor paths with and without TLS refresh', () => {
    expect(buildMonitorPath(false)).toBe('/monitor')
    expect(buildMonitorPath(true)).toBe('/monitor?refresh=true')
  })

  it('builds access log paths with kind, limit and trimmed encoded query', () => {
    expect(buildAccessLogsPath('all', '', 50)).toBe('/access-logs?kind=all&limit=50')
    expect(buildAccessLogsPath('anomaly', '   ', 100)).toBe('/access-logs?kind=anomaly&limit=100')
    expect(buildAccessLogsPath('anomaly', '  /admin?x=1  ', 50)).toBe('/access-logs?kind=anomaly&limit=50&q=%2Fadmin%3Fx%3D1')
    expect(buildAccessLogsPath('all', 'hello world', 200)).toBe('/access-logs?kind=all&limit=200&q=hello+world')
  })
})

describe('status formatting helpers', () => {
  it('maps TLS statuses and error codes', () => {
    expect(tlsStatusMeta('ok')).toEqual({ label: '证书正常', tone: 'pill-ok' })
    expect(tlsStatusMeta('expiring')).toEqual({ label: '即将到期', tone: 'pill-warn' })
    expect(tlsStatusMeta('expired')).toEqual({ label: '已过期', tone: 'pill-error' })
    expect(tlsStatusMeta('error')).toEqual({ label: '探测失败', tone: 'pill-error' })
    expect(tlsStatusMeta('disabled')).toEqual({ label: '未启用探测', tone: 'pill-muted' })

    expect(tlsErrorLabel('TIMEOUT')).toBe('连接或握手超时')
    expect(tlsErrorLabel('CONNECT_FAILED')).toBe('无法连接宿主机 443 端口')
    expect(tlsErrorLabel('CERT_EXPIRED')).toBe('证书已过期或尚未生效')
    expect(tlsErrorLabel('UNTRUSTED_CERT')).toBe('证书链不受 JVM 默认信任库信任')
    expect(tlsErrorLabel('HOSTNAME_MISMATCH')).toBe('证书域名与 SNI 不匹配')
    expect(tlsErrorLabel('INVALID_SNI')).toBe('未配置有效的 SNI 域名')
    expect(tlsErrorLabel('HANDSHAKE_FAILED')).toBe('TLS 握手失败')
    expect(tlsErrorLabel('SOMETHING_ELSE')).toBe('SOMETHING_ELSE')
    expect(tlsErrorLabel(null)).toBe('')
  })

  it('maps storage statuses and HTTP status tones', () => {
    expect(storageStatusMeta('ok')).toEqual({ label: '目录正常', tone: 'pill-ok' })
    expect(storageStatusMeta('missing')).toEqual({ label: '目录不存在', tone: 'pill-warn' })
    expect(storageStatusMeta('unreadable')).toEqual({ label: '无法读取', tone: 'pill-error' })

    expect(httpStatusTone(500)).toBe('pill-error')
    expect(httpStatusTone(503)).toBe('pill-error')
    expect(httpStatusTone(404)).toBe('pill-warn')
    expect(httpStatusTone(400)).toBe('pill-warn')
    expect(httpStatusTone(302)).toBe('pill-c1')
    expect(httpStatusTone(200)).toBe('pill-ok')
    expect(httpStatusTone(204)).toBe('pill-ok')
    expect(httpStatusTone(101)).toBe('pill-muted')
  })
})

describe('monitor requests', () => {
  it('requests a forced TLS probe and filtered access logs', async () => {
    fetchMock.mockResolvedValueOnce(success({ tls: {}, database: {} }))
      .mockResolvedValueOnce(success([]))
    await expect(admin(buildMonitorPath(true))).resolves.toEqual({ tls: {}, database: {} })
    expect(fetchMock).toHaveBeenLastCalledWith('/api/v1/admin/monitor?refresh=true', expect.objectContaining({
      credentials: 'same-origin',
    }))
    await expect(admin(buildAccessLogsPath('anomaly', '/admin?x=1', 50))).resolves.toEqual([])
    expect(fetchMock).toHaveBeenLastCalledWith('/api/v1/admin/access-logs?kind=anomaly&limit=50&q=%2Fadmin%3Fx%3D1', expect.objectContaining({
      credentials: 'same-origin',
    }))
  })
})
