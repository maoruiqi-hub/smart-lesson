import { describe, it, expect } from 'vitest'
import {
  buildMasteryScoreMap,
  deriveMasteryStatus,
  deriveNodeStatus,
  filterGraphByStatus
} from '../knowledgeGraphStatus'

describe('knowledgeGraphStatus', () => {
  it('deriveMasteryStatus 与后端证据阈值一致', () => {
    expect(deriveMasteryStatus(null)).toBe('unknown')
    expect(deriveMasteryStatus(undefined)).toBe('unknown')
    expect(deriveMasteryStatus('abc')).toBe('unknown')
    expect(deriveMasteryStatus(59.9)).toBe('weak')
    expect(deriveMasteryStatus(60)).toBe('learning')
    expect(deriveMasteryStatus(84.9)).toBe('learning')
    expect(deriveMasteryStatus(85)).toBe('mastered')
  })

  it('buildMasteryScoreMap 支持驼峰/下划线字段', () => {
    const map = buildMasteryScoreMap([
      { knowledgePointId: '101', masteryScore: 90 },
      { knowledge_point_id: '102', mastery_score: 55 },
      null
    ])
    expect(map.get('101')).toBe(90)
    expect(map.get('102')).toBe(55)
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
    const learning = filterGraphByStatus(nodes, edges, 'learning', mastery)
    expect(learning.nodes.map(n => n.knowledgePointId)).toEqual(['103'])
    const noFilter = filterGraphByStatus(nodes, edges, '', mastery)
    expect(noFilter.nodes).toHaveLength(3)
    expect(noFilter.edges).toHaveLength(2)
  })

  it('显式 masteryStatus 优先于掌握度分数', () => {
    expect(deriveNodeStatus({ knowledgePointId: '101', masteryStatus: 'weak' }, new Map([['101', 90]]))).toBe('weak')
  })
})
