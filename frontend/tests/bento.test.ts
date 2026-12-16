import { describe, expect, it } from 'vitest'
import { computeWeightedSpans } from '../src/utils/bento'

function layout(...weights: number[]) {
  const items = weights.map(displayWeight => ({ displayWeight }))
  return computeWeightedSpans(items).map(({ item, span, tier }) => [item.displayWeight, span, tier])
}

describe('computeWeightedSpans', () => {
  it('handles an empty feed and a lone non-flagship item', () => {
    expect(layout()).toEqual([])
    expect(layout(89)).toEqual([[89, 12, 'wide']])
  })

  it('reserves a full row for every flagship, including the boundary', () => {
    expect(layout(90, 89, 100, 88)).toEqual([
      [100, 12, 'hero'], [90, 12, 'hero'], [89, 6, 'balanced'], [88, 6, 'balanced'],
    ])
  })

  it('uses the inclusive 0.56 cut-off and fills an odd last row', () => {
    expect(layout(22, 44, 56, 40, 39)).toEqual([
      [56, 7, 'major'], [44, 5, 'compact'],
      [40, 6, 'balanced'], [39, 6, 'balanced'], [22, 12, 'wide'],
    ])
  })

  it('sorts stably without changing the original array or losing fields', () => {
    const items = [{ id: 'a', displayWeight: 12 }, { id: 'b', displayWeight: 80 }, { id: 'c', displayWeight: 80 }]
    expect(computeWeightedSpans(items).map(tile => tile.item.id)).toEqual(['b', 'c', 'a'])
    expect(items.map(item => item.id)).toEqual(['a', 'b', 'c'])
  })
})
