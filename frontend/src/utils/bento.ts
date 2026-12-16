export type Tier = 'hero' | 'wide' | 'major' | 'compact' | 'balanced'
export type Span = 12 | 7 | 6 | 5

export interface Tile<T> {
  item: T
  span: Span
  tier: Tier
}

// 把完整类名留给 Tailwind 扫描，窄屏时每项自然独占一行。
export const spanClasses: Record<Span, string> = {
  12: 'sm:col-span-12',
  7: 'sm:col-span-7',
  6: 'sm:col-span-6',
  5: 'sm:col-span-5',
}

export function computeWeightedSpans<T extends { displayWeight: number }>(items: T[]): Tile<T>[] {
  // 保留接口原始顺序，权重相同时沿用后端给出的次序。
  const sorted = [...items].sort((a, b) => b.displayWeight - a.displayWeight)
  const tiles: Tile<T>[] = []
  for (let i = 0; i < sorted.length; i++) {
    const cur = sorted[i]
    const next = sorted[i + 1]
    // 置顶和落单的尾项各占一行，其余两两配对，避免留下空列。
    if (cur.displayWeight >= 90 || !next) {
      tiles.push({ item: cur, span: 12, tier: cur.displayWeight >= 90 ? 'hero' : 'wide' })
      continue
    }
    const ratio = cur.displayWeight / (cur.displayWeight + next.displayWeight)
    if (ratio >= 0.56) {
      tiles.push({ item: cur, span: 7, tier: 'major' }, { item: next, span: 5, tier: 'compact' })
    } else {
      tiles.push({ item: cur, span: 6, tier: 'balanced' }, { item: next, span: 6, tier: 'balanced' })
    }
    i++
  }
  return tiles
}
