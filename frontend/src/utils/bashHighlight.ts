export interface BashToken {
  text: string
  kind: 'plain' | 'comment' | 'string' | 'var' | 'keyword' | 'flag'
}

// 优先识别引号、转义和参数展开，避免把字符串内的 # 或 $# 当成注释。
const parts = [
  /(?<comment>(?<![^\s;|&()])#.*)/,
  /(?<string>'[^']*'?|"(?:\\.|[^"\\])*"?)/,
  /(?<var>\$(?:\{[^}]*\}|[a-zA-Z_]\w*|[\d?#@!$*-]))/,
  /(?<flag>(?<![^\s;|&()])--?[\w-]+)/,
  /(?<keyword>(?<![\w./-])(?:if|then|elif|else|fi|for|in|do|done|while|until|case|esac|function|return|exit|export|local|readonly|set|source|echo|printf|exec|trap|break|continue|unset|shift|true|false)(?![\w./-]))/,
  /(?<plain>\\.)/,
]
const pattern = new RegExp(parts.map(part => part.source).join('|'), 'g')

export function tokenizeBashLine(line: string): BashToken[] {
  // 只返回原文和颜色类别；让 Vue 按文本插值转义，脚本中的标签不会变成 DOM。
  const tokens: BashToken[] = []
  let start = 0
  for (const match of line.matchAll(pattern)) {
    const index = match.index!
    if (index > start) tokens.push({ kind: 'plain', text: line.slice(start, index) })
    const kind = Object.keys(match.groups!).find(key => match.groups![key] !== undefined)
    tokens.push({ kind: kind as BashToken['kind'], text: match[0] })
    start = index + match[0].length
  }
  if (start < line.length) tokens.push({ kind: 'plain', text: line.slice(start) })
  return tokens
}
