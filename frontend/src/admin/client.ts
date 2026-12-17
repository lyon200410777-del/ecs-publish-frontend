import { shallowRef } from 'vue'
import { api, ApiError, type Post, type Repo, type Runtime, type Script } from '../api'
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
