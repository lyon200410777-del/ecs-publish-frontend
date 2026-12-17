import { shallowRef } from 'vue'

export const modules = [
  { id: 'posts', label: '文章', icon: 'article' },
  { id: 'scripts', label: '脚本库', icon: 'terminal' },
  { id: 'cicd', label: 'CI/CD', icon: 'workflow' },
  { id: 'repos', label: '仓库', icon: 'repo' },
] as const

export type ModuleId = (typeof modules)[number]['id']
export const githubUrl = 'https://github.com/lyon200410777-del'

function routePath() {
  return location.pathname.replace(/\/+$/, '') || '/'
}

export const pathname = shallowRef(routePath())

export function syncPath() {
  pathname.value = routePath()
}

export function navigate(path: string, replace = false) {
  if (replace) history.replaceState(null, '', path)
  else history.pushState(null, '', path)
  syncPath()
  window.scrollTo(0, 0)
}

export function follow(event: MouseEvent) {
  if (event.button || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return
  event.preventDefault()
  const link = event.currentTarget as HTMLAnchorElement
  if (link.href !== location.href) navigate(link.pathname)
}

export function currentRoute() {
  const [id, slug] = location.hash.slice(1).split('/')
  const page = modules.find(item => item.id === id) ?? modules[0]
  return { page, slug }
}
