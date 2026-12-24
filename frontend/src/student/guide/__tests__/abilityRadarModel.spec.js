import { describe, it, expect } from 'vitest'
import {
  buildAbilityRadarDims,
  buildRadarDisplay,
  radarMode,
  weightedAverage
} from '../abilityRadarModel'

const baseInputs = () => ({
  abilityPoints: [{ abilityPointId: 'A1', name: '序列操作', description: '切片与索引' }],
  mappings: [
    { abilityPointId: 'A1', knowledgePointId: '101' },
    { abilityPointId: 'A1', knowledgePointId: '102' },
    { abilityPointId: 'A1', knowledgePointId: '103' }
  ],
  knowledgePoints: [
    { knowledgePointId: '101', name: '索引', importance: 3 },
    { knowledgePointId: '102', name: '列表切片', importance: 3 },
    { knowledgePointId: '103', name: '列表推导式', importance: 2 }
  ],
  masteryRows: [
    { knowledgePointId: '101', masteryScore: 90 },
    { knowledgePointId: '102', masteryScore: 55 }
  ],
  abilityRadar: null,
  nodeMode: false
})

describe('abilityRadarModel', () => {
  it('90 与 55 已评估、103 未知时加权平均 72.5，覆盖 2/3', () => {
    const dims = buildAbilityRadarDims(baseInputs())
    expect(dims).toHaveLength(1)
    expect(dims[0].value).toBe(72.5)
    expect(dims[0].coverage).toMatchObject({ covered: 2, total: 3, text: '2/3' })
    expect(dims[0].source).toBe('fallback')
    expect(dims[0].knowledgePoints.find(k => k.id === '103').masteryLabel).toBe('未评估')
    expect(dims[0].value).not.toBe(0)
  })

  it('映射权重优先于 importance，其次默认 1', () => {
    const withWeight = baseInputs()
    withWeight.mappings[0].weight = 3
    withWeight.mappings[1].weight = 1
    const dims = buildAbilityRadarDims(withWeight)
    expect(dims[0].value).toBe(81.3) // (90*3 + 55*1) / 4 = 81.25 -> 81.3
    expect(dims[0].knowledgePoints[0].weight).toBe(3)

    const noImportance = baseInputs()
    noImportance.knowledgePoints = [{ knowledgePointId: '101', name: '索引' }, { knowledgePointId: '102', name: '切片' }]
    noImportance.mappings = [
      { abilityPointId: 'A1', knowledgePointId: '101' },
      { abilityPointId: 'A1', knowledgePointId: '102' }
    ]
    const dims2 = buildAbilityRadarDims(noImportance)
    expect(dims2[0].value).toBe(72.5) // 等权 1:1
  })

  it('无任何证据时保持未评估，不显示 0', () => {
    const input = baseInputs()
    input.masteryRows = []
    const dims = buildAbilityRadarDims(input)
    expect(dims[0].value).toBeNull()
    const display = buildRadarDisplay(dims)
    expect(display.rows[0].valueLabel).toBe('未评估')
    expect(display.useBars).toBe(true)
    expect(display.useChart).toBe(false)
  })

  it('节点模式使用后端前后快照，不拿当前累计掌握度相减', () => {
    const input = baseInputs()
    input.nodeMode = true
    input.abilityRadar = {
      mode: 'node',
      dimensions: [{ abilityPointId: 'A1', name: '序列操作', beforeScore: 80, afterScore: 88.8, delta: 8.8 }]
    }
    const dims = buildAbilityRadarDims(input)
    expect(dims[0].source).toBe('backend')
    expect(dims[0].value).toBe(88.8)
    expect(dims[0].beforeValue).toBe(80)
    expect(dims[0].delta).toBe(8.8)
    expect(dims[0].value).not.toBe(72.5)
  })

  it('节点模式缺少后端节点快照时显示未评估而不是当前累计分', () => {
    const input = baseInputs()
    input.nodeMode = true
    input.abilityRadar = { mode: 'current', dimensions: [{ abilityPointId: 'A1', afterScore: 72.5 }] }
    const dims = buildAbilityRadarDims(input)
    expect(dims[0].value).toBeNull()
    expect(dims[0].source).toBe('none')
  })

  it('后端真实字段 evidenceKnowledgeCount/totalKnowledgeCount 归一化为覆盖数', () => {
    const input = baseInputs()
    input.abilityRadar = {
      mode: 'current',
      dimensions: [{
        abilityPointId: 'A1',
        name: '序列操作',
        beforeScore: 72.5,
        afterScore: 72.5,
        delta: 0,
        evidenceKnowledgeCount: 2,
        totalKnowledgeCount: 3,
        coverageRate: 67,
        hasEvidence: true,
        formulaVersion: 'knowledge_mastery_weighted_v1',
        reason: '本次无有效分数变化'
      }]
    }
    const dims = buildAbilityRadarDims(input)
    expect(dims[0].source).toBe('backend')
    expect(dims[0].value).toBe(72.5)
    expect(dims[0].coverage).toMatchObject({ covered: 2, total: 3, text: '2/3' })
    expect(dims[0].coverage).not.toBeNull()
    expect(buildRadarDisplay(dims).rows[0].coverageLabel).toBe('2/3')
  })

  it('兼容 snake_case 与旧覆盖字段', () => {
    const snake = baseInputs()
    snake.abilityRadar = {
      mode: 'current',
      dimensions: [{
        abilityPointId: 'A1',
        afterScore: 72.5,
        evidence_knowledge_count: 2,
        total_knowledge_count: 3
      }]
    }
    expect(buildAbilityRadarDims(snake)[0].coverage).toMatchObject({ covered: 2, total: 3, text: '2/3' })

    const legacy = baseInputs()
    legacy.abilityRadar = {
      mode: 'current',
      dimensions: [{
        abilityPointId: 'A1',
        afterScore: 72.5,
        evidencedCount: 2,
        totalCount: 3
      }]
    }
    expect(buildAbilityRadarDims(legacy)[0].coverage).toMatchObject({ covered: 2, total: 3, text: '2/3' })
  })

  it('3 个有效维度用雷达图，少于 3 个改横条列表', () => {
    const three = [
      { value: 80 }, { value: 60 }, { value: null }
    ]
    expect(radarMode(three).useBars).toBe(true)
    expect(radarMode([{ value: 80 }, { value: 60 }, { value: 90 }]).useChart).toBe(true)
    expect(weightedAverage([{ mastery: 90, weight: 3 }, { mastery: 55, weight: 3 }])).toBe(72.5)
    expect(weightedAverage([{ mastery: null, weight: 3 }])).toBeNull()
  })
})
