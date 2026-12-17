import { tokenizeBashLine, type BashToken } from './bashHighlight'

export type Inline =
  | string
  | { tag: 'code'; text: string }
  | { tag: 'strong' | 'em'; children: Inline[] }
  | { tag: 'a'; href: string; children: Inline[] }
  | { tag: 'img'; src: string; alt: string }

export type Block =
  | { kind: 'text'; tag: Heading | 'p' | 'blockquote'; children: Inline[] }
  | { kind: 'list'; tag: 'ul' | 'ol'; start?: number; items: Inline[][] }
  | { kind: 'code'; lines: BashToken[][] }

const headings = ['h1', 'h2', 'h3', 'h4', 'h5', 'h6'] as const
type Heading = (typeof headings)[number]

// 图片只认上传接口生成的站内路径。排除协议、反斜杠、编码分隔符及目录跳转。
export function isUpload(url: string) {
  return /^\/uploads\/(?:[\w-]+\/)*[\w-]+\.(?:png|jpe?g|gif|webp)$/i.test(url)
}

export function isSafeLink(url: string) {
  // 浏览器解析地址时会忽略部分控制字符，只放行明确的网页协议、站内路径和锚点。
  if (/[\s\\\u0000-\u001f\u007f]/.test(url)) return false
  if (/^(?:\/(?!\/)|[#?]|\.\.?\/|[\p{L}\p{N}_.~-]+(?=[/?#]|$))/u.test(url)) return true
  if (!/^https?:\/\/[^/]/i.test(url)) return false
  try {
    const parsed = new URL(url)
    return !!parsed.hostname && !parsed.username && !parsed.password
  } catch {
    return false
  }
}

const tokens = [
  /`(?<code>[^`\n]+)`/,
  /(?<image>!?)\[(?<label>[^\[\]\n]*)\]\((?<url>(?:[^()\s]|\([^()\s]*\))+)\)/,
  /(?<both>\*\*\*|___)(?<emStrong>[^\n]+?)\k<both>/,
  /(?<bold>\*\*|__)(?<strong>[^\n]+?)\k<bold>/,
  /\*(?<italic>[^*\n]+)\*/,
  /(?<!\w)_(?<em>[^_\n]+)_(?!\w)/,
]
const inlinePattern = new RegExp(tokens.map(part => part.source).join('|'), 'g')

function inlineToken(match: RegExpMatchArray, depth: number): Inline {
  const { code, image, label, url, emStrong, strong, italic, em } = match.groups!
  if (code !== undefined) return { tag: 'code', text: code }
  if (image) return isUpload(url) ? { tag: 'img', src: url, alt: label } : label
  if (url) return isSafeLink(url) ? { tag: 'a', href: url, children: parseInline(label, depth + 1) } : label
  if (emStrong) return { tag: 'strong', children: [{ tag: 'em', children: parseInline(emStrong, depth + 2) }] }
  const children = parseInline(strong ?? italic ?? em, depth + 1)
  return { tag: strong ? 'strong' : 'em', children }
}

export function parseInline(source: string, depth = 0): Inline[] {
  if (depth >= 8) return [source]
  const result: Inline[] = []
  let start = 0
  for (const match of source.matchAll(inlinePattern)) {
    if (match.index! > start) result.push(source.slice(start, match.index))
    result.push(inlineToken(match, depth))
    start = match.index! + match[0].length
  }
  if (start < source.length) result.push(source.slice(start))
  return result
}

const heading = /^(#{1,6})\s+(.+)$/
const fence = /^ {0,3}(`{3,}|~{3,})\s*([^\s]*)/
const quote = /^ {0,3}>\s?/
const unordered = /^ {0,3}[-*+]\s+/
const ordered = /^ {0,3}(\d{1,9})[.)]\s+/

function textBlock(line: string) {
  if (unordered.test(line)) return { tag: 'ul', prefix: unordered } as const
  if (ordered.test(line)) return { tag: 'ol', prefix: ordered } as const
  if (quote.test(line)) return { tag: 'blockquote', prefix: quote } as const
  return { tag: 'p', prefix: /^/ } as const
}

function readCode(lines: string[], start: number, marker: string, language: string) {
  const highlight = /^(?:bash|shell|sh|zsh)?$/i.test(language)
  const end = new RegExp('^ {0,3}' + marker[0] + '{' + marker.length + ',}\\s*$')
  const body: BashToken[][] = []
  let i = start + 1
  while (i < lines.length && !end.test(lines[i])) {
    const text = lines[i++]
    body.push(highlight ? tokenizeBashLine(text) : [{ kind: 'plain', text }])
  }
  return { block: { kind: 'code', lines: body } as const, next: i + 1 }
}

function readText(lines: string[], start: number) {
  const { tag, prefix } = textBlock(lines[start])
  const body: string[] = []
  let i = start
  while (i < lines.length && lines[i].trim() && textBlock(lines[i]).tag === tag) {
    if (heading.test(lines[i]) || fence.test(lines[i])) break
    body.push(lines[i++].replace(prefix, ''))
  }
  if (tag === 'ol' || tag === 'ul') {
    const number = Number(lines[start].match(ordered)?.[1] ?? 1)
    const startAt = tag === 'ol' && number !== 1 ? number : undefined
    return { block: { kind: 'list', tag, start: startAt, items: body.map(line => parseInline(line)) } as const, next: i }
  }
  return { block: { kind: 'text', tag, children: parseInline(body.join('\n')) } as const, next: i }
}

// 只把语法变成固定种类的数据节点，原始 HTML 始终留在文本中，由 Vue 统一转义。
export function parseMarkdown(source: string): Block[] {
  const lines = source.split(/\r\n?|\n/)
  const blocks: Block[] = []
  let i = 0
  while (i < lines.length) {
    const line = lines[i]
    if (!line.trim()) {
      i++
      continue
    }
    const title = line.match(heading)
    if (title) {
      blocks.push({ kind: 'text', tag: headings[title[1].length - 1], children: parseInline(title[2]) })
      i++
      continue
    }
    const open = line.match(fence)
    const result = open ? readCode(lines, i, open[1], open[2]) : readText(lines, i)
    blocks.push(result.block)
    i = result.next
  }
  return blocks
}
