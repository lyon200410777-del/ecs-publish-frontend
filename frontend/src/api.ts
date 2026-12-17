export interface Build {
  version: string
  repository: string
  commit: string
  buildTime: string
  runtime: string
}

export interface Runtime {
  ok: boolean
  latencyMs: number
  memUsedMb: number
  memLimitMb: number
  uptimeSec: number
}

interface RecordInfo {
  id: number
  createdAt: string
  updatedAt: string
}

export interface PostCard extends RecordInfo {
  slug: string
  displayWeight: number
  coverKey: string
  pillClass: string
  publishedAt: string | null
  status: 'DRAFT' | 'PUBLISHED'
  viewCount: number
  title: string
  excerpt: string
  includeTopology: boolean
  scriptSlug: string
}

export interface Post extends PostCard {
  contentMd: string
}

export interface ScriptCard extends RecordInfo {
  slug: string
  displayWeight: number
  tagline: string
  flow: string
  sourcePath: string
  enabled: boolean
  lineCount: number
  sha256: string
}

export interface Script extends ScriptCard {
  content: string
}

export interface Repo extends RecordInfo {
  name: string
  displayWeight: number
  language: string
  pillClass: string
  visibility: 'private' | 'public'
  publicUrl: string
  role: string
  description: string
  architecture: string
  enabled: boolean
}

export interface Release {
  id: number
  version: string
  imageDigest: string
  status: 'live' | 'rolled_back' | 'ok' | 'failed'
  durationSec: number
  note: string
  deployedAt: string
}

export interface Overview {
  build: Build
  runtime: Runtime
  posts: PostCard[]
  scripts: ScriptCard[]
  repos: Repo[]
  releases: Release[]
}

interface ApiResponse<T> {
  code: number
  message: string
  data: T
  timestamp: string
}

export class ApiError extends Error {
  constructor(public code: number, message: string) {
    super(message)
  }
}

export function unwrap<T>(result: ApiResponse<T>): T {
  if (result.code !== 0) throw new ApiError(result.code, result.message)
  return result.data
}

function request(path: string, init: RequestInit = {}) {
  return fetch(path, {
    cache: 'no-store', signal: AbortSignal.timeout(8000), ...init, credentials: 'same-origin',
  })
}

export async function api<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await request('/api/v1' + path, init)
  // 业务错误也有响应体，先读 message，保留后端给出的脱敏失败原因。
  const result: ApiResponse<T> = await response.json().catch(() => {
    throw new ApiError(response.status, '无法读取服务响应（HTTP ' + response.status + '）')
  })
  return unwrap(result)
}

const scriptCache = new Map<string, Promise<Script>>()

export function fetchOverview() {
  scriptCache.clear()
  return api<Overview>('/overview')
}

export function fetchPost(slug: string) {
  // 访问详情会累加浏览量，每次进入阅读页都取最新值。
  return api<Post>('/posts/' + encodeURIComponent(slug))
}

export function fetchScript(slug: string) {
  // 文章和脚本库共用进行中的请求，失败后允许重试，重新进入前台时刷新缓存。
  const cached = scriptCache.get(slug)
  if (cached) return cached
  const detail = api<Script>('/scripts/' + encodeURIComponent(slug))
  scriptCache.set(slug, detail)
  detail.catch(() => {
    if (scriptCache.get(slug) === detail) scriptCache.delete(slug)
  })
  return detail
}

async function checkHealth() {
  // 浏览器计时包含网络往返，读完响应正文再停止；readyz 的 latencyMs 只代表数据库耗时。
  const start = performance.now()
  const response = await request('/healthz')
  if (!response.ok || (await response.text()).trim() !== 'ok') throw new Error('Invalid health response')
  return performance.now() - start
}

export async function fetchProbe() {
  const [healthMs, runtime] = await Promise.all([checkHealth(), api<Runtime>('/readyz')])
  if (!runtime.ok) throw new Error('Not ready')
  return { healthMs, runtime }
}
