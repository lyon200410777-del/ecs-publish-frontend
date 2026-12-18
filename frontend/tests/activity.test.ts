import { h } from 'vue'
import { renderToString } from 'vue/server-renderer'
import { expect, it } from 'vitest'
import ArticleActivity from '../src/components/ArticleActivity.vue'

it('renders real daily totals from Monday to today, including a year boundary', async () => {
  const activity = {
    start: '2026-10-12', through: '2027-01-01',
    days: [{ activityDate: '2026-12-31', submissions: 7 }, { activityDate: '2027-01-01', submissions: 1 }],
  }
  const html = await renderToString(h(ArticleActivity, { activity }))
  expect(html).toContain('共 8 次提交')
  expect(html).toContain('2026-12-31 · 7 次提交')
  expect(html).toContain('2027-01-01 · 1 次提交')
  expect(html).toContain('>10月</span>')
  expect(html).toContain('>1月</span>')
  expect(html).toContain('2026-10-12 · 0 次提交')
  expect(html).not.toContain('2027-01-02')
  expect(html.match(/<button /g)).toHaveLength(82)
})

it('does not invent activity in an empty calendar', async () => {
  const activity = { start: '2026-09-28', through: '2026-12-18', days: [] }
  const html = await renderToString(h(ArticleActivity, { activity }))
  expect(html).toContain('共 0 次提交')
  expect(html).not.toMatch(/[少多]/)
  expect(html).toContain('aspect-square max-h-5 max-w-5 w-full')
  expect(html.match(/heat-0/g)).toHaveLength(82)
})

it('leaves the first label slot blank when the second Sunday starts a month', async () => {
  const activity = { start: '2026-10-19', through: '2027-01-08', days: [] }
  const html = await renderToString(h(ArticleActivity, { activity }))
  const labels = Array.from(html.matchAll(/<span class="h-4 whitespace-nowrap leading-4" aria-hidden="true">(.*?)<\/span>/g),
    match => match[1])
  expect(labels).toHaveLength(12)
  expect(labels.slice(0, 2)).toEqual(['', '11月'])
})
