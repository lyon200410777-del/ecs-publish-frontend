import { shallowRef } from 'vue'
import { api, ApiError, type Build, type Post, type Repo, type Runtime, type Script } from '../api'
import { navigate, pathname } from '../navigation'

export interface User { id: number; username: string }
export interface AuditLog {
  id: number
  userId: number | null
  action: string
  targetType: string
  targetKey: string
  summary: string
  ip: string
  createdAt: string
}

export interface Session {
  id: number
  ip: string
  userAgent: string
  createdAt: string
  expiresAt: string
  current: boolean
}

export interface Dashboard {
  stats: { posts: number; publishedPosts: number; views: number; scripts: number; repos: number; releases: number }
  runtime: Runtime
  auditLogs: AuditLog[]
}

export interface TlsInfo { status: 'ok' | 'expiring' | 'expired' | 'error' | 'disabled'; errorCode: string | null; stale: boolean; subject: string | null; issuer: string | null; dnsNames: string[]; notBefore: string | null; notAfter: string | null; daysRemaining: number | null; handshakeMs: number | null; checkedAt: string | null }
export interface DatabaseInfo { ok: boolean; latencyMs: number; product: string | null; version: string | null; activeConnections: number | null; idleConnections: number | null; totalConnections: number | null; maxConnections: number | null; waitingThreads: number | null }
export interface JvmInfo { heapUsedMb: number; heapMaxMb: number; nonHeapUsedMb: number; liveThreads: number; gcCount: number; gcTimeMs: number; uptimeSec: number; processors: number }
export interface StorageInfo { status: 'ok' | 'missing' | 'unreadable'; files: number; uploadBytes: number; filesystemTotalBytes: number | null; filesystemUsableBytes: number | null; scannedAt: string }
export interface TrafficCount { value: string; count: number }
export interface TrafficSummary { startedAt: string; total: number; s2xx: number; s3xx: number; s4xx: number; s5xx: number; topPaths: TrafficCount[]; topIps: TrafficCount[]; approximate: boolean }
export interface MonitorSnapshot { tls: TlsInfo; database: DatabaseInfo; jvm: JvmInfo; storage: StorageInfo; traffic: TrafficSummary; build: Build }
export interface AccessEntry { at: string; method: string; path: string; status: number; durationMs: number; ip: string; userAgent: string }

type ReadonlyFields = 'id' | 'createdAt' | 'updatedAt'
export type PostInput = Omit<Post, ReadonlyFields | 'viewCount'>
export type ScriptInput = Omit<Script, ReadonlyFields | 'lineCount' | 'sha256'>
export type RepoInput = Omit<Repo, ReadonlyFields>

export const user = shallowRef<User>()
export const loginPath = '/admin/login'
export const loginNotice = shallowRef('')
let returnPath = '/admin'

export function endSession(expired = false, notice = '') {
  user.value = undefined
  if (pathname.value === loginPath || !/^\/admin(?:\/|$)/.test(pathname.value)) return
  loginNotice.value = notice
  returnPath = expired ? pathname.value : '/admin'
  navigate(loginPath, true)
}

export async function login(username: string, password: string) {
  const account = await admin<User>('/login', 'POST', { username, password })
  if (pathname.value !== loginPath) return
  user.value = account
  loginNotice.value = ''
  navigate(returnPath, true)
  returnPath = '/admin'
}

export async function admin<T>(path: string, method = 'GET', data?: unknown) {
  const accountAtRequest = user.value
  const init: RequestInit = { method }
  if (data instanceof FormData) {
    // multipart 的分隔符必须由浏览器生成，手工添加 Content-Type 会丢失边界。
    init.body = data
    init.signal = AbortSignal.timeout(60_000)
  } else if (data !== undefined) {
    init.headers = { 'Content-Type': 'application/json' }
    init.body = JSON.stringify(data)
  }
  try {
    return await api<T>('/admin' + path, init)
  } catch (error) {
    // 登录前发出的请求可能在登录后才返回 401，不能据此清除新会话。
    if (error instanceof ApiError && error.code === 401 && path !== '/login' && user.value === accountAtRequest) {
      endSession(true)
    }
    throw error
  }
}

const dateFormat = new Intl.DateTimeFormat('zh-CN', { dateStyle: 'medium', timeStyle: 'short' })
export function formatTime(value: string) {
  return dateFormat.format(new Date(value))
}

export function formatUptime(seconds: number): string {
  const total = Number.isFinite(seconds) && seconds > 0 ? Math.floor(seconds) : 0
  const days = Math.floor(total / 86400)
  const hours = Math.floor((total % 86400) / 3600)
  const minutes = Math.floor((total % 3600) / 60)
  const secs = total % 60
  if (days > 0) return `${days} 天 ${hours} 小时`
  if (hours > 0) return `${hours} 小时 ${minutes} 分钟`
  if (minutes > 0) return `${minutes} 分钟`
  return `${secs} 秒`
}
