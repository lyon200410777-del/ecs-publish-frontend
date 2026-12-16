import { describe, expect, it } from 'vitest'
import { tokenizeBashLine } from '../src/utils/bashHighlight'

describe('tokenizeBashLine', () => {
  it('preserves whitespace, blank lines, angle brackets and potentially active markup as text', () => {
    for (const line of ['', '  \t ', '  echo "<img src=x onerror=alert(1)>" >&2', 'foo=bar#local', '中文 & < >']) {
      expect(tokenizeBashLine(line).map(t => t.text).join('')).toBe(line)
    }
  })

  it('keeps quotes, escapes and positional arguments distinct from comments', () => {
    const line = 'echo "# \\"x\\"" \'# literal\' $# $1 \\# word#part # 注释'
    const tokens = tokenizeBashLine(line).filter(t => t.kind !== 'plain')
    expect(tokens).toEqual([
      { kind: 'keyword', text: 'echo' },
      { kind: 'string', text: '"# \\"x\\""' },
      { kind: 'string', text: "'# literal'" },
      { kind: 'var', text: '$#' }, { kind: 'var', text: '$1' },
      { kind: 'comment', text: '# 注释' },
    ])
  })

  it('identifies flags, Bash parameter expansion and keywords at word boundaries', () => {
    const line = 'if [[ -n ${PAM_USER:-} ]]; then run --no-mail $name; fi'
    const tokens = tokenizeBashLine(line).filter(t => t.kind !== 'plain')
    expect(tokens.map(t => t.kind)).toEqual(['keyword', 'flag', 'var', 'keyword', 'flag', 'var', 'keyword'])
    expect(tokens.map(t => t.text)).toEqual(['if', '-n', '${PAM_USER:-}', 'then', '--no-mail', '$name', 'fi'])
  })

  it('retains the shebang and an unterminated string', () => {
    expect(tokenizeBashLine('#!/bin/bash -p')).toEqual([{ kind: 'comment', text: '#!/bin/bash -p' }])
    expect(tokenizeBashLine('echo "unfinished #')).toContainEqual({ kind: 'string', text: '"unfinished #' })
  })
})
