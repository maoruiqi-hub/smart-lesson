import { describe, expect, it } from 'vitest'
import { distribute, project } from '../src/components/teacher/knowledge/sphere'
import type { KnowledgeNodeRecord } from '../src/api/knowledge'

describe('知识球与平面图共用节点', () => {
  const nodes = Array.from({ length: 132 }, (_, i) => ({ id: i + 1 } as KnowledgeNodeRecord))
  it('保持章节、节点身份和球面半径，定位后选中点朝向读者', () => {
    const positions = distribute([{members:nodes.slice(0, 60)}, {members:nodes.slice(60)}])
    expect(positions.map(p => p.node)).toEqual(nodes)
    for (const p of positions) {
      expect(project(p, p.lon, p.lat).z).toBeCloseTo(1)
      const { x, y, z } = project(p, 1.4, -0.25)
      expect(x*x+y*y+z*z).toBeCloseTo(1)
    }
  })
  it('兼容空图与单节点', () => {
    expect(distribute([])).toEqual([])
    expect(distribute([], nodes.slice(0,1))[0]?.node).toBe(nodes[0])
  })
})
