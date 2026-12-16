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
  journalMode: string
  schemaVersion: number
  memUsedMb: number
  memLimitMb: number
  uptimeSec: number
}

export interface Post {
  slug: string
  displayWeight: number
  coverKey: 'cicd' | 'pam' | 'check' | 'sqlite'
  pillClass: string
  publishedAt: string
  readTime: string
  title: string
  excerpt: string
  includeTopology: boolean
  scriptSlug: string
  sections: { heading: string; paragraph?: string; bullets?: string[] }[]
  updatedAt: string
}

export interface Script {
  slug: string
  displayWeight: number
  tagline: string
  flow: string
  sourcePath: string
  content: string
  lineCount: number
  sha256: string
  updatedAt: string
}

export interface Repo {
  name: string
  displayWeight: number
  language: string
  pillClass: string
  visibility: 'private' | 'public'
  publicUrl: string
  role: string
  description: string
  architecture: string
  updatedAt: string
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
  posts: Post[]
  scripts: Script[]
  repos: Repo[]
  releases: Release[]
}

async function request(path: string) {
  const response = await fetch(path, { cache: 'no-store', signal: AbortSignal.timeout(8000) })
  if (!response.ok) throw new Error(path + ' HTTP ' + response.status)
  return response
}

export async function fetchOverview(): Promise<Overview> {
  return (await request('/api/v1/overview')).json()
}

async function checkHealth() {
  // 浏览器计时包含网络往返，读完响应正文再停止；readyz 的 latencyMs 只代表数据库耗时。
  const start = performance.now()
  const body = await (await request('/healthz')).text()
  if (body.trim() !== 'ok') throw new Error('Invalid health response')
  return performance.now() - start
}

export async function fetchProbe() {
  const [healthMs, ready] = await Promise.all([checkHealth(), request('/api/v1/readyz')])
  const runtime: Runtime = await ready.json()
  if (!runtime.ok) throw new Error('Not ready')
  return { healthMs, runtime }
}
