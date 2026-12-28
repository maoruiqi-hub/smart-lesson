import { describe, it, expect } from 'vitest'
import { formatSegmentClock, parseSegmentSeconds, resolveSegment } from '../videoSegment'

describe('videoSegment', () => {
  it('parseSegmentSeconds 只接受非负有限数字', () => {
    expect(parseSegmentSeconds('120')).toBe(120)
    expect(parseSegmentSeconds(0)).toBe(0)
    expect(parseSegmentSeconds('')).toBeNull()
    expect(parseSegmentSeconds('-3')).toBeNull()
    expect(parseSegmentSeconds('abc')).toBeNull()
    expect(parseSegmentSeconds(null)).toBeNull()
  })

  it('resolveSegment 忽略非法或倒序的 endSec', () => {
    expect(resolveSegment('120', '150')).toEqual({ start: 120, end: 150, hasSegment: true })
    expect(resolveSegment('150', '120')).toEqual({ start: 150, end: null, hasSegment: true })
    expect(resolveSegment('', '150')).toEqual({ start: null, end: 150, hasSegment: true })
    expect(resolveSegment('', '')).toEqual({ start: null, end: null, hasSegment: false })
    expect(resolveSegment('abc', 'xyz')).toEqual({ start: null, end: null, hasSegment: false })
  })

  it('formatSegmentClock 输出 mm:ss', () => {
    expect(formatSegmentClock(0)).toBe('00:00')
    expect(formatSegmentClock(120)).toBe('02:00')
    expect(formatSegmentClock(150)).toBe('02:30')
    expect(formatSegmentClock(3671)).toBe('61:11')
  })
})
