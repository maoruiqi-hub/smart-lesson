import { describe, it, expect } from 'vitest'
import {
  buildRadarOption,
  dimensionStatusText,
  formatPercent,
  formatScore,
  normalizeArchive,
  summarizeSources
} from '../archiveModel'

describe('archiveModel', () => {
  it('空对象/缺字段归一化不伪造分数', () => {
    const a = normalizeArchive(null)
    expect(a.role).toBeNull()
    expect(a.summary.overallScore).toBeNull()
    expect(a.summary.status).toBe('insufficient')
    expect(a.dimensions).toEqual([])
    expect(a.achievements).toEqual([])
    expect(a.timeline).toEqual([])
    expect(formatScore(a.summary.overallScore)).toBe('数据不足')
  })

  it('维度按固定顺序排列并保留 null 分与 unavailable 状态', () => {
    const a = normalizeArchive({
      dimensions: [
        { key: 'actualProficiency', label: '实际水平', kind: 'result', score: 65, weight: 0.2, subMetrics: [] },
        { key: 'selfDiscipline', label: '自律程度', kind: 'process', score: null, status: 'unavailable', weight: 0.3, reason: '暂无已到期任务', subMetrics: [{ key: 'onTimeSubmitRate', label: '按时提交率', score: null, raw: { total: 0 }, reason: '暂无已到期任务' }] },
        { key: 'engagement', label: '学习投入', kind: 'process', score: 43.3, weight: 0.25, subMetrics: [] }
      ],
      summary: { overallScore: 0, coverage: 0.75, processWeight: 0.5, status: 'available', effectiveWeights: { engagement: 0.25 } }
    })
    expect(a.dimensions.map(d => d.key)).toEqual(['selfDiscipline', 'engagement', 'actualProficiency'])
    expect(a.dimensions[0].score).toBeNull()
    expect(a.dimensions[0].subMetrics[0].score).toBeNull()
    expect(a.dimensions[0].subMetrics[0].display).toBe('—')
    expect(a.dimensions[0].kindLabel).toBe('过程')
    expect(a.dimensions[0].status).toBe('unavailable')
    expect(a.summary.overallScore).toBe(0)
    expect(a.summary.effectiveWeights).toEqual({ engagement: 0.25 })
  })

  it('雷达图仅在至少 3 个可用维度时绘制，避免缺失维度被画成 0', () => {
    const dims = normalizeArchive({
      dimensions: [
        { key: 'selfDiscipline', label: '自律程度', score: 80 },
        { key: 'engagement', label: '学习投入', score: 60 },
        { key: 'growthMomentum', label: '成长势头', score: null }
      ]
    }).dimensions
    expect(buildRadarOption(dims)).toBeNull()
    const option = buildRadarOption([
      { label: '自律程度', score: 80 },
      { label: '学习投入', score: 60 },
      { label: '成长势头', score: 50 },
      { label: '实际水平', score: 70 }
    ])
    expect(option.radar.indicator.map(i => i.name)).toEqual(['自律程度', '学习投入', '成长势头', '实际水平'])
    expect(option.series[0].data[0].value).toEqual([80, 60, 50, 70])
  })

  it('百分比、状态与来源文案正确', () => {
    expect(formatPercent(0.8)).toBe('80%')
    expect(formatPercent(0.555)).toBe('55.5%')
    expect(formatPercent(0.75)).toBe('75%')
    expect(formatPercent(null)).toBe('—')
    expect(dimensionStatusText('unavailable')).toBe('数据不足')
    expect(dimensionStatusText('partial')).toBe('部分可算')
    expect(dimensionStatusText('insufficient')).toBe('证据不足')
    const sources = summarizeSources([
      { source: 'profile', status: 'ok' },
      { source: 'assessment', status: 'stale', message: '缓存' },
      { source: 'legacy', status: 'ok' }
    ])
    expect(sources[0].label).toBe('角色档案')
    expect(sources[1].statusText).toBe('缓存数据')
    expect(sources[1].message).toBe('缓存')
    expect(sources[2].label).toBe('平台成绩')
  })
})
