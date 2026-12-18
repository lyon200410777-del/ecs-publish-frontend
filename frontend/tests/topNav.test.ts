import { h } from 'vue'
import { renderToString } from 'vue/server-renderer'
import { afterEach, expect, it, vi } from 'vitest'

afterEach(() => vi.unstubAllGlobals())

it.each([
  ['http://example.org:80/', false],
  ['https://example.org:443/', false],
  ['https://example.org:9443/', true],
])('shows the management link only on a separate port (%s)', async (url, visible) => {
  vi.stubGlobal('location', new URL(url))
  vi.stubGlobal('document', { documentElement: { dataset: {} } })
  const { default: TopNav } = await import('../src/components/TopNav.vue')
  const html = await renderToString(h(TopNav, { active: 'posts' }))
  expect(html).not.toMatch(/ECS|探测|healthz/)
  expect(html.includes('href="/admin"')).toBe(visible)
  expect(html).toContain('href="#posts"')
})
