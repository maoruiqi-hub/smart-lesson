import { describe, expect, it } from 'vitest'
import type { KnowledgeAssociations } from '../src/api/knowledge'
import type { MasteryMetric } from '../src/api/mastery'
import { bloomFor, branchesForPage, classLinks, orderedPoints, pageSize } from '../src/components/teacher/workbench/branches'

function point(id: number, stats: Partial<MasteryMetric['stats']> = {}): MasteryMetric {
  return {
    id, name: '知识点' + id, chapterId: 3, chapter: '循环', linked: 2, advice: '',
    stats: {
      valid: 2, total: 2, noData: 0, coverage: 100, questionCount: 2, taskCount: 1,
      average: 75, rate: 60, score: 12, full: 20, fluent: 1, good: 0, basic: 1,
      weakCount: 0, small: true, weak: false, level: 'GOOD', ...stats,
    },
  }
}

describe('教学工作台课程树', () => {
  it('有样本的知识点优先，零分仍算有样本，组内保留原课程顺序', () => {
    const missing = { valid: 0, average: null, rate: null }
    const nodes = [point(9, missing), point(8, { average: 0 }), point(1, missing), point(2)]
    expect(orderedPoints(nodes).map(n => n.id)).toEqual([8, 2, 9, 1])
    expect(nodes.map(n => n.id)).toEqual([9, 8, 1, 2])
  })

  it('每页八枝，尾页在两侧放置剩余点，空枝不重复填入其他页的数据', () => {
    const nodes = Array.from({ length: 10 }, (_, i) => point(i + 1))
    expect(pageSize).toBe(8)
    const first = branchesForPage(nodes, 0)
    expect(first).toHaveLength(8)
    expect(new Set(first)).toEqual(new Set(nodes.slice(0, 8)))
    const last = branchesForPage(nodes, 1)
    expect(last).toHaveLength(8)
    expect(last.slice(0, 4).filter(Boolean)).toEqual([nodes[8]])
    expect(last.slice(4).filter(Boolean)).toEqual([nodes[9]])
    expect(branchesForPage([], 0).filter(Boolean)).toEqual([])
  })

  it('用平均掌握度 average 决定开花比例，忽略得分率 rate 并限制在 0 到 1', () => {
    expect(bloomFor(point(1))).toBeCloseTo(0.75)
    expect(bloomFor(point(2, { average: 32.5, rate: null }))).toBeCloseTo(0.325)
    expect(bloomFor(point(3, { average: 0 }))).toBe(0)
    expect(bloomFor(point(4, { average: -1 }))).toBe(0)
    expect(bloomFor(point(5, { average: 102 }))).toBe(1)
  })

  it('空枝、无有效样本或未计算掌握度时不开花', () => {
    expect(bloomFor()).toBe(0)
    expect(bloomFor(point(1, { valid: 0 }))).toBe(0)
    expect(bloomFor(point(2, { average: null }))).toBe(0)
  })

  it('仅保留本班任务和资源，题目和试卷还可来自课程，切班不丢原始关联', () => {
    const a = { id: 1, title: '同名条目', classId: 11 }
    const b = { id: 2, title: '同名条目', classId: 12 }
    const shared = { id: 3, title: '课程级', classId: null }
    const unassigned = { id: 4, title: '未指定班级' }
    const all = [a, b, shared, unassigned]
    const links: KnowledgeAssociations = { tasks: all, resources: all, questions: all, papers: all }
    for (const item of [a, b]) {
      expect(classLinks(links, item.classId)).toEqual({
        tasks: [item], resources: [item],
        questions: [item, shared, unassigned], papers: [item, shared, unassigned],
      })
    }
  })
})
