import { h } from 'vue'
import { renderToString } from 'vue/server-renderer'
import { describe, expect, it } from 'vitest'
import MarkdownView from '../src/components/MarkdownView.vue'
import { isSafeLink, isUpload } from '../src/utils/markdown'

function render(source: string) {
  return renderToString(h(MarkdownView, { source }))
}

describe('MarkdownView', () => {
  it('renders headings, paragraphs, formatted links and inline text', async () => {
    const html = await render('# 标题\n\n## 小节\n正文 **粗体**、*斜体*、`<code>` [**查看**](https://example.org/a)')
    expect(html).toContain('<h1>标题</h1><h2>小节</h2><p>正文')
    expect(html).toContain('<strong>粗体</strong>、<em>斜体</em>、<code>&lt;code&gt;</code>')
    expect(html).toContain('href="https://example.org/a"')
    expect(html).toContain('<strong>查看</strong></a>')
  })

  it('separates adjacent lists and quotes and preserves line breaks', async () => {
    const html = await render('- a\r\n- **b**\r\n1. c\r\n2. d\r\n> 引用\r\n> _强调_')
    expect(html).toContain('<ul><li>a</li><li><strong>b</strong></li></ul>')
    expect(html).toContain('<ol><li>c</li><li>d</li></ol>')
    expect(html).toContain('<blockquote>引用\n<em>强调</em></blockquote>')
  })

  it('supports relative links, combined emphasis and an explicit list start', async () => {
    const html = await render('***备注*** [部署手册](../deploy/README.md)\n\n4. 首项\n5. 次项')
    expect(html).toContain('<strong><em>备注</em></strong>')
    expect(html).toContain('href="../deploy/README.md"')
    expect(html).toContain('<ol start="4"><li>首项</li><li>次项</li></ol>')
  })

  it('uses Bash tokens in fences and keeps HTML inert inside and outside code', async () => {
    const html = await render('<script>alert(1)</script>\n```bash\necho $USER\n\n# <img onerror=x>\n```\nend')
    expect(html).toContain('&lt;script&gt;alert(1)&lt;/script&gt;')
    expect(html).toContain('class="tok-keyword">echo</span>')
    expect(html).toContain('class="tok-var">$USER</span>\n\n')
    expect(html).toContain('class="tok-comment"># &lt;img onerror=x&gt;')
    expect(html).toContain('</code></pre><p>end</p>')
    expect(html).not.toMatch(/<(?:img|script)/)
  })

  it('renders uploaded images with escaped alt text and accepts site links', async () => {
    const html = await render('![图"例](/uploads/9ab-21.png) [文章](/#posts) [站点](http://example.org)')
    expect(html).toContain('src="/uploads/9ab-21.png" alt="图&quot;例"')
    expect(html).toContain('href="/#posts"')
    expect(html).toContain('href="http://example.org"')
  })

  it.each(['javascript:alert(1)', 'JaVaScRiPt:foo', 'data:text/html,evil', 'vbscript:x', '//evil.org/x',
    '/\\evil.org', 'java\tscript:foo', 'https://user@example.org'])('drops unsafe links %s', async url => {
    expect(isSafeLink(url)).toBe(false)
    expect(await render('[查看](' + url + ')')).not.toContain('<a ')
  })

  it.each(['https://evil.org/a.png', '//evil.org/a.jpg', '/assets/a.png', '/uploads/../evil.png',
    '/uploads/%2e%2e/a.png', '/uploads/a.svg', '/uploads/\\evil.jpg', 'data:image/png;base64,abc'])(
    'drops images outside the upload allowlist %s', async url => {
      expect(isUpload(url)).toBe(false)
      expect(await render('![图例](' + url + ')')).not.toContain('<img')
    },
  )
})
