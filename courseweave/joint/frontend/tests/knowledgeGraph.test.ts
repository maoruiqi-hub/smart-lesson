import { describe, expect, it } from 'vitest'
import { mindMapLayout, topicHeight } from '../src/components/teacher/knowledge/mindMap'
import { groupChapters, neighbors, nodeHeight, nodeLayout, nodeWidth, validateRelation } from '../src/components/teacher/knowledge/graph'
import type { KnowledgeEdgeRecord, KnowledgeNodeRecord } from '../src/api/knowledge'
import type { CourseChapter } from '../src/api/courses'

const nodes: KnowledgeNodeRecord[] = Array.from({ length: 12 }, (_, k) => ({
  id: k + 1, courseId: 41, catalogNodeId: k === 0 ? 23 : 26, nodeName: '知识点' + k, status: 'CONFIRMED', level: 1,
}))
const link = (id: number, from: number, to: number, type = 'PREREQUISITE'): KnowledgeEdgeRecord => ({
  id, sourceNodeId: from, targetNodeId: to, relationType: type,
})
const links = [
  link(1, 1, 2), link(2, 2, 3), link(3, 3, 4), link(4, 4, 5),
  link(5, 2, 6, 'CONTAINS'), link(6, 7, 2, 'RELATED'), link(7, 8, 2, 'CONTAINS'),
]

describe('teacher graph layout', () => {
  it('moves just the chosen node and reroutes its links without mutating defaults', () => {
    const before=nodeLayout(nodes,links)
    const after=nodeLayout(nodes,links,undefined,{1:{x:46,y:55}})
    expect(after.points.find(p=>p.node.id===1)).toMatchObject({x:46,y:55})
    expect(after.points.filter(p=>p.node.id!==1)).toEqual(before.points.filter(p=>p.node.id!==1))
    expect(after.paths[0]?.path).not.toBe(before.paths[0]?.path)
    expect(nodeLayout(nodes,links)).toEqual(before)
  })

  it('counts section membership once even with identical chapter titles', () => {
    const catalog = [ { id: 21, title: '基础', parentId: null }, { id: 23, title: '变量', parentId: 21 },
      { id: 26, title: '基础', parentId: null } ] as CourseChapter[]
    expect(groupChapters(catalog, nodes).map(group => group.count)).toEqual([1, 11])
  })

  it('preserves every node without overlap across long chains, isolated nodes, mixed relation cycles and empty filters', () => {
    for (const edges of [links, [], [...links, link(99, 4, 1, 'CONTAINS')], nodes.slice(1).map(n => link(n.id, n.id - 1, n.id))]) {
      const layout = nodeLayout(nodes, edges)
      expect(layout.points).toHaveLength(nodes.length)
      expect(layout.paths).toHaveLength(edges.length)
      expect(layout).toEqual(nodeLayout(nodes, edges))
      for (const a of layout.points) {
        for (const b of layout.points) {
          if (a !== b) expect(Math.abs(a.x - b.x) >= nodeWidth || Math.abs(a.y - b.y) >= nodeHeight).toBe(true)
        }
      }
    }
  })

  it('retains direction and includes only immediate neighbors in focus mode', () => {
    expect(neighbors(2, links)).toEqual({ parent: [8], children: [6], before: [1], after: [3], related: [7] })
    const focus = nodeLayout(nodes, links, nodes[1])
    expect(focus.paths).toHaveLength(5)
    expect(focus.points).toHaveLength(6)
    const x = (id: number) => focus.points.find(p => p.node.id === id)?.x
    expect(x(1)).toBeLessThan(x(2)!)
    expect(x(3)).toBeGreaterThan(x(2)!)
    expect(x(4)).toBeUndefined()
    expect(nodeLayout(nodes, [], nodes[1]).points).toHaveLength(1)
  })

  it('uses distinct arrow ports for converging prerequisites and bounds wide chapters', () => {
    const incoming = [link(10, 1, 5), link(11, 2, 5), link(12, 3, 5)]
    const focus = nodeLayout(nodes, incoming, nodes[4])
    expect(new Set(focus.paths.map(p => p.path.split(' ').at(-1))).size).toBe(3)
    const wide = [...nodes, ...nodes.slice(0, 6).map(n => ({ ...n, id: n.id + 100 }))]
    expect(nodeLayout(wide, []).width).toBeLessThanOrEqual(900)
  })

  it('rejects self links, both types of cycle, multiple parents and reverse related duplicates', () => {
    expect(validateRelation(links, 'PREREQUISITE', 2, 2)).toContain('自身')
    expect(validateRelation(links, 'PREREQUISITE', 1, 2)).toContain('已存在')
    expect(validateRelation(links, 'PREREQUISITE', 5, 1)).toContain('循环')
    expect(validateRelation(links, 'CONTAINS', 6, 8)).toContain('循环')
    expect(validateRelation(links, 'CONTAINS', 4, 2)).toContain('父知识点')
    expect(validateRelation(links, 'RELATED', 2, 7)).toContain('已存在')
    expect(validateRelation(links, 'RELATED', 1, 3)).toBe('')
  })
})

describe('chapter mind map', () => {
  const chapter = nodes.slice(0, 10)
  const tree = [2, 3, 4, 5, 6].map(id => link(id, 1, id, 'CONTAINS'))
  tree.push(link(7, 7, 8, 'CONTAINS'))

  it('uses containment only and keeps branches on the same side when collapsed', () => {
    const map = mindMapLayout(chapter, tree)
    expect(mindMapLayout(chapter, [...tree, link(8, 1, 2), link(9, 4, 10, 'RELATED')])).toEqual(map)
    expect(map.points.filter(p => p.primary).map(p => p.node.id)).toEqual([1, 7, 9, 10])
    expect(map.points.filter(p => p.left).map(p => p.node.id)).toEqual([1, 2, 3, 4, 5, 6])
    const folded = mindMapLayout(chapter, tree, new Set([1]))
    expect(folded.points.map(p => p.node.id)).toEqual([1, 7, 8, 9, 10])
    for (const point of folded.points) {
      expect(point.left).toBe(map.points.find(p => p.node.id === point.node.id)?.left)
    }
  })

  it('accepts parent IDs, filtered ancestors and cycles without losing nodes', () => {
    const byParent = chapter.map(node => ({ ...node, parentId: tree.find(e => e.targetNodeId === node.id)?.sourceNodeId }))
    expect(mindMapLayout(byParent, []).points.filter(p => p.primary)).toHaveLength(4)
    expect(mindMapLayout(byParent.slice(1), []).points.filter(p => p.primary)).toHaveLength(8)
    const cyclic = [...tree, link(10, 3, 1, 'CONTAINS'), link(11, 8, 8, 'CONTAINS')]
    const map = mindMapLayout(chapter, cyclic)
    expect(new Set(map.points.map(p => p.node.id)).size).toBe(chapter.length)
    expect(mindMapLayout([], []).points).toEqual([])
  })

  it('allocates an exclusive area to each topic, including on compact canvases', () => {
    for (const edges of [tree, [], nodes.slice(1).map(n => link(n.id, n.id - 1, n.id, 'CONTAINS'))]) {
      for (const compact of [false, true]) {
        const map = mindMapLayout(nodes, edges, new Set(), compact)
        for (const a of map.points) {
          expect(a.x + map.origin).toBeGreaterThanOrEqual(0)
          expect(a.x + map.origin + a.width).toBeLessThanOrEqual(map.width)
          expect(a.y).toBeGreaterThanOrEqual(0)
          expect(a.y + topicHeight).toBeLessThanOrEqual(map.height)
          for (const b of map.points) {
            if (a !== b) expect(a.x + a.width <= b.x || b.x + b.width <= a.x || Math.abs(a.y - b.y) >= topicHeight).toBe(true)
          }
        }
      }
    }
  })
})
