export const modules = [
  { id: 'posts', label: '文章', icon: 'article' },
  { id: 'scripts', label: '脚本库', icon: 'terminal' },
  { id: 'cicd', label: 'CI/CD', icon: 'workflow' },
  { id: 'repos', label: '仓库', icon: 'repo' },
] as const

export type ModuleId = (typeof modules)[number]['id']
export const githubUrl = 'https://github.com/lyon200410777-del'

export function currentRoute() {
  const [id, slug] = location.hash.slice(1).split('/')
  const page = modules.find(item => item.id === id) ?? modules[0]
  return { page, slug }
}
