import { describe, it, expect } from 'vitest'
import {
  buildMasteryScoreMap,
  deriveMasteryStatus,
  deriveNodeStatus,
  filterGraphByStatus,
  normalizeKnowledgeStatus
} from '../knowledgeGraphStatus'

describe('knowledgeGraphStatus', () => {
  it('deriveMasteryStatus 与后端证据阈值一致', () => {
    expect(deriveMasteryStatus(null)).toBe('unknown')
    expect(deriveMasteryStatus(undefined)).toBe('unknown')
    expect(deriveMasteryStatus('')).toBe('unknown')
    expect(deriveMasteryStatus('abc')).toBe('unknown')
    expect(deriveMasteryStatus(Infinity)).toBe('unknown')
    expect(deriveMasteryStatus(59.9)).toBe('weak')
    expect(deriveMasteryStatus(60)).toBe('learning')
    expect(deriveMasteryStatus('70')).toBe('learning')
    expect(deriveMasteryStatus(84.9)).toBe('learning')
    expect(deriveMasteryStatus(85)).toBe('mastered')
  })

  it('normalizeKnowledgeStatus 只接受已知状态并去除首尾空白', () => {
    expect(normalizeKnowledgeStatus(' weak ')).toBe('weak')
    expect(normalizeKnowledgeStatus('unknown')).toBe('unknown')
    expect(normalizeKnowledgeStatus('mastered ')).toBe('mastered')
    expect(normalizeKnowledgeStatus('bogus')).toBe('')
    expect(normalizeKnowledgeStatus(null)).toBe('')
  })

  it('buildMasteryScoreMap 支持驼峰/下划线字段与容错输入', () => {
    const map = buildMasteryScoreMap([
      { knowledgePointId: '101', masteryScore: 90 },
      { knowledge_point_id: '102', mastery_score: 55 },
      { kpId: 103, score: 70 },
      { knowledgePointId: '104' },
      { masteryScore: 80 },
      null
    ])
    expect(map.get('101')).toBe(90)
    expect(map.get('102')).toBe(55)
    expect(map.get('103')).toBe(70)
    expect(map.get('104')).toBeNull()
    expect(map.size).toBe(4)
    expect(buildMasteryScoreMap(null).size).toBe(0)
    expect(buildMasteryScoreMap('bad').size).toBe(0)
  })

  it('filterGraphByStatus 过滤节点和只保留两端都在结果中的边', () => {
    const nodes = [
      { knowledgePointId: '101', name: '索引' },
      { knowledgePointId: '102', name: '列表切片' },
      { knowledgePointId: '103', name: '列表推导式' }
    ]
    const edges = [
      { fromKnowledgePointId: '101', toKnowledgePointId: '102' },
      { fromKnowledgePointId: '102', toKnowledgePointId: '103' }
    ]
    const mastery = buildMasteryScoreMap([
      { knowledgePointId: '101', masteryScore: 90 },
      { knowledgePointId: '102', masteryScore: 55 },
      { knowledgePointId: '103', masteryScore: 70 }
    ])
    expect(deriveNodeStatus(nodes[0], mastery)).toBe('mastered')
    expect(deriveNodeStatus(nodes[1], mastery)).toBe('weak')
    const weak = filterGraphByStatus(nodes, edges, 'weak', mastery)
    expect(weak.nodes.map(n => n.knowledgePointId)).toEqual(['102'])
    expect(weak.edges).toEqual([])
    expect(weak.applied).toBe(true)
    const learning = filterGraphByStatus(nodes, edges, 'learning', mastery)
    expect(learning.nodes.map(n => n.knowledgePointId)).toEqual(['103'])
    const noFilter = filterGraphByStatus(nodes, edges, '', mastery)
    expect(noFilter.nodes).toHaveLength(3)
    expect(noFilter.edges).toHaveLength(2)
    expect(noFilter.applied).toBe(false)
  })

  it('显式 masteryStatus 优先于掌握度分数，非法显式状态回退到分数', () => {
    expect(deriveNodeStatus({ knowledgePointId: '101', masteryStatus: 'weak' }, new Map([['101', 90]]))).toBe('weak')
    expect(deriveNodeStatus({ knowledgePointId: '101', knowledgeStatus: 'mastered' }, new Map([['101', 10]]))).toBe('mastered')
    expect(deriveNodeStatus({ id: '101', masteryStatus: 'bogus' }, new Map([['101', 90]]))).toBe('mastered')
    expect(deriveNodeStatus(null, new Map())).toBe('unknown')
  })

  it('filterGraphByStatus 兼容 from/to 边字段并容忍空输入', () => {
    const nodes = [{ id: 'a', masteryStatus: 'weak' }, { id: 'b', masteryStatus: 'weak' }, { id: 'c', masteryStatus: 'mastered' }]
    const edges = [{ from: 'a', to: 'b' }, { from: 'a', to: 'c' }, { from: 'a' }, null]
    const result = filterGraphByStatus(nodes, edges, 'weak', new Map())
    expect(result.nodes.map(n => n.id)).toEqual(['a', 'b'])
    expect(result.edges).toEqual([{ from: 'a', to: 'b' }])
    expect(filterGraphByStatus(null, null, 'weak', new Map()).nodes).toEqual([])
    expect(filterGraphByStatus([{ id: 'a' }], 'nope', 'unknown', new Map()).edges).toEqual([])
  })
})
