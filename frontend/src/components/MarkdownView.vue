<script lang="ts">
import { defineComponent, h, type VNodeChild } from 'vue'
import { parseMarkdown, type Block, type Inline } from '../utils/markdown'

function renderInline(node: Inline): VNodeChild {
  if (typeof node === 'string') return node
  if (node.tag === 'code') return h('code', node.text)
  if (node.tag === 'img') return h('img', { src: node.src, alt: node.alt, loading: 'lazy' })
  const children = node.children.map(renderInline)
  if (node.tag === 'a') {
    const target = node.href.startsWith('#') ? undefined : '_blank'
    return h('a', { href: node.href, rel: 'noopener noreferrer', target }, children)
  }
  return h(node.tag, children)
}

function renderBlock(block: Block) {
  if (block.kind === 'text') return h(block.tag, block.children.map(renderInline))
  if (block.kind === 'list') {
    return h(block.tag, { start: block.start }, block.items.map(item => h('li', item.map(renderInline))))
  }
  const lines = block.lines.flatMap((line, index) => {
    const tokens = line.map(token => h('span', { class: 'tok-' + token.kind }, token.text))
    return index ? ['\n', ...tokens] : tokens
  })
  return h('pre', { tabindex: 0 }, [h('code', lines)])
}

// 阅读页与编辑器走同一条渲染路径，标签和属性由代码指定，文章只能提供文本和已校验的地址。
export default defineComponent({
  props: { source: { type: String, required: true } },
  setup(props) {
    return () => h('div', { class: 'markdown-body' }, parseMarkdown(props.source).map(renderBlock))
  },
})
</script>

<style>
.markdown-body {
  min-width: 0;
  color: var(--code-foreground);
  font-size: 0.9375rem;
  line-height: 1.85;
}
.markdown-body > * + * { margin-top: 0.85rem; }
.markdown-body :is(h1, h2, h3, h4, h5, h6) {
  color: var(--foreground);
  font-weight: 700;
  line-height: 1.5;
}
.markdown-body :is(h1, h2, h3):not(:first-child) { margin-top: 1.6rem; }
.markdown-body h1 { font-size: 1.35rem; }
.markdown-body h2 { font-size: 1.125rem; }
.markdown-body h3 { font-size: 1.04rem; }
.markdown-body :is(p, blockquote) { white-space: pre-line; }
.markdown-body a { color: var(--link); text-decoration: underline; text-underline-offset: 0.18em; }
.markdown-body :is(ul, ol) { padding-left: 1.3rem; }
.markdown-body ul { list-style: disc; }
.markdown-body ol { list-style: decimal; }
.markdown-body li::marker { color: var(--link); }
.markdown-body li + li { margin-top: 0.35rem; }
.markdown-body blockquote {
  border-left: 3px solid var(--chart-1);
  padding: 0.25rem 1rem;
  color: var(--muted-foreground);
}
.markdown-body pre, .markdown-body :not(pre) > code {
  background: var(--content);
  border: 1px solid var(--border);
  border-radius: 0.4rem;
  padding: 0.1em 0.35em;
  font-family: var(--font-mono);
  font-size: 0.875em;
}
.markdown-body pre { overflow: auto; padding: 1rem; border-radius: 0.875rem; }
.markdown-body img { display: block; margin: 0.75rem auto; max-width: 100%; border-radius: 0.875rem; }
</style>
