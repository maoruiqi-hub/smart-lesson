import type { KnowledgeNodeRecord as Node, KnowledgeEdgeRecord as Edge, KnowledgeStatus } from '../../../api/knowledge'
import type { CourseChapter } from '../../../api/courses'

export const statusNames: Record<KnowledgeStatus, string> = {
  CONFIRMED: '已确认', DRAFT: '草稿', DISABLED: '已停用',
}
export const difficulties = ['入门', '基础', '进阶', '综合']
export const relationNames = { CONTAINS: '包含', PREREQUISITE: '前置', RELATED: '相关' }
export type Relation = keyof typeof relationNames
export interface ChapterGroup {
  chapter: CourseChapter
  sections: CourseChapter[]
  count: number
}

export function groupChapters(catalog: CourseChapter[], nodes: Node[]) {
  const counts = new Map<number, number>()
  for (const node of nodes) {
    const id = node.catalogNodeId
    if (id != null) counts.set(id, (counts.get(id) ?? 0) + 1)
  }
  return catalog.filter(c => !c.parentId).map(chapter => {
    const sections = catalog.filter(c => c.parentId === chapter.id)
    const count = [chapter, ...sections].reduce((sum, c) => sum + (counts.get(c.id) ?? 0), 0)
    return { chapter, sections, count }
  })
}

export function neighbors(id: number, edges: Edge[]) {
  const groups = { parent: [] as number[], children: [] as number[], before: [] as number[], after: [] as number[], related: [] as number[] }
  for (const edge of edges) {
    const { sourceNodeId: from, targetNodeId: to, relationType: type } = edge
    if (from !== id && to !== id) continue
    const other = from === id ? to : from
    if (type === 'CONTAINS') groups[from === id ? 'children' : 'parent'].push(other)
    if (type === 'PREREQUISITE') groups[from === id ? 'after' : 'before'].push(other)
    if (type === 'RELATED') groups.related.push(other)
  }
  return groups
}

export function validateRelation(edges: Edge[], type: Relation, from: number, to: number) {
  if (from === to) return '不能将知识点与自身关联。'
  const links = edges.filter(e => e.relationType === type)
  if (links.some(e => (e.sourceNodeId === from && e.targetNodeId === to)
    || (type === 'RELATED' && e.sourceNodeId === to && e.targetNodeId === from))) {
    return '该' + relationNames[type] + '关系已存在。'
  }
  if (type === 'RELATED') return ''
  if (type === 'CONTAINS' && links.some(e => e.targetNodeId === to)) {
    return '目标已有父知识点，请编辑目标知识点来更换上级。'
  }
  const visited = new Set([to])
  for (const id of visited) {
    for (const edge of links) {
      if (edge.sourceNodeId !== id) continue
      if (edge.targetNodeId === from) return '添加后将形成循环依赖，请重新选择知识点。'
      visited.add(edge.targetNodeId)
    }
  }
  return ''
}

export const nodeWidth = 168
export const nodeHeight = 66
const colStep = nodeWidth + 76
const rowStep = nodeHeight + 32
interface Point { x: number; y: number }
interface PlacedNode extends Point { node: Node }

// Prefer the prerequisite order. A legacy cycle, or opposite orders across different
// edge types, must never make a node disappear from the chapter.
function orderedColumns(nodes: Node[], links: Edge[]) {
  const pending = new Set(nodes.map(n => n.id))
  const ranks: Node[][] = []
  while (pending.size) {
    const blocked = new Set(links.filter(e => e.relationType !== 'RELATED' && pending.has(e.sourceNodeId))
      .map(e => e.targetNodeId))
    let layer = nodes.filter(n => pending.has(n.id) && !blocked.has(n.id))
    if (!layer.length) layer = nodes.filter(n => pending.has(n.id)).slice(0, 1)
    ranks.push(layer)
    layer.forEach(n => pending.delete(n.id))
  }
  // An 18-node chapter (including migrated sections) still fits in four columns.
  const maxCols = Math.max(1, Math.min(Math.ceil(Math.sqrt(nodes.length)), Math.max(4, Math.ceil(nodes.length / 5))))
  const maxRows = Math.max(4, Math.ceil(nodes.length / maxCols))
  if (ranks.length <= maxCols && ranks.every(r => r.length <= maxRows + 1)) return ranks

  // Bound the aspect ratio of long chains and wide fan-outs at laptop widths.
  const sorted = ranks.flat()
  const columns: Node[][] = []
  const rows = Math.ceil(sorted.length / maxCols)
  while (sorted.length) columns.push(sorted.splice(0, rows))
  return columns
}

function focusColumns(nodes: Node[], links: Edge[], selected: Node) {
  const { parent, before, children, after, related } = neighbors(selected.id, links)
  const left = new Set([...parent, ...before])
  const right = new Set([...children, ...after].filter(id => !left.has(id)))
  for (const id of related) {
    if (!left.has(id) && !right.has(id)) (left.size < right.size ? left : right).add(id)
  }
  return [nodes.filter(n => left.has(n.id)), [selected], nodes.filter(n => right.has(n.id))]
    .filter(column => column.length)
}

export function nodeLayout(nodes: Node[], edges: Edge[], selected?: Node, custom: Record<number, Point> = {}) {
  const ids = new Set(nodes.map(n => n.id))
  const links = edges.filter(e => ids.has(e.sourceNodeId) && ids.has(e.targetNodeId)
    && (!selected || e.sourceNodeId === selected.id || e.targetNodeId === selected.id))
  const columns = selected ? focusColumns(nodes, links, selected) : orderedColumns(nodes, links)
  const rows = Math.max(1, ...columns.map(c => c.length))
  const points: PlacedNode[] = columns.flatMap((column, x) => column.map((node, y) => ({
    node, x: x * colStep, y: (y + (rows - column.length) / 2) * rowStep,
  })))
  for (const p of points) {
    const pos=custom[p.node.id]
    if (pos && Number.isFinite(pos.x) && Number.isFinite(pos.y)) {
      p.x=pos.x
      p.y=pos.y
    }
  }
  const positions = new Map(points.map(point => [point.node.id, point]))
  // Fan out connections on each side of a rectangle. Several incoming arrows
  // otherwise land on top of one another, hiding how many prerequisite paths meet.
  const ports = new Map<string, { edge: Edge; y: number }[]>()
  function side(a: PlacedNode, b: PlacedNode) {
    const key = a.node.id + (a.x < b.x ? '-right' : '-left')
    if (!ports.has(key)) ports.set(key, [])
    return ports.get(key)!
  }
  for (const edge of links) {
    const a = positions.get(edge.sourceNodeId)!
    const b = positions.get(edge.targetNodeId)!
    if (a.x === b.x) continue
    side(a, b).push({ edge, y: b.y })
    side(b, a).push({ edge, y: a.y })
  }
  for (const group of ports.values()) group.sort((a, b) => a.y - b.y || a.edge.id - b.edge.id)
  function port(a: PlacedNode, b: PlacedNode, edge: Edge) {
    if (a.x === b.x) return 0
    const group = side(a, b)
    const index = group.findIndex(p => p.edge === edge)
    return (index - (group.length - 1) / 2) * Math.min(13, 46 / Math.max(1, group.length - 1))
  }
  const paths = links.map(edge => {
    const source = positions.get(edge.sourceNodeId)!
    const target = positions.get(edge.targetNodeId)!
    const path = pathBetween(source, target, edge.relationType, rows * rowStep - 32,
      port(source, target, edge), port(target, source, edge))
    return { edge, path }
  })
  return { points, paths, width: Math.max(1, columns.length) * colStep - 76, height: rows * rowStep - 32 }
}

// Route around the rectangles. Parallel relations use different ports, and long
// connections use the gap above or below the layer rather than crossing labels.
function pathBetween(a: Point, b: Point, type: string, height: number, startPort: number, endPort: number) {
  const offset = type === 'CONTAINS' ? -9 : type === 'RELATED' ? 9 : 0
  const ay = a.y + nodeHeight / 2 + (a.x === b.x ? offset : startPort)
  const by = b.y + nodeHeight / 2 + (a.x === b.x ? offset : endPort)
  const forward = b.x > a.x
  if (a.x === b.x) {
    if (Math.abs(a.y - b.y) === rowStep) {
      const x = a.x + nodeWidth / 2 + offset
      return 'M' + x + ' ' + (a.y + (a.y < b.y ? nodeHeight : 0)) + ' V' + (b.y + (a.y < b.y ? 0 : nodeHeight))
    }
    const x = a.x + (a.y < b.y ? nodeWidth : 0)
    const elbow = x + (a.y < b.y ? 1 : -1) * (35 + offset)
    return `M${x} ${ay} C${elbow} ${ay} ${elbow} ${by} ${x} ${by}`
  }
  const ax = a.x + (forward ? nodeWidth : 0)
  const bx = b.x + (forward ? 0 : nodeWidth)
  if (Math.abs(a.x - b.x) === colStep) {
    const d = (bx - ax) * .5
    return `M${ax} ${ay} C${ax + d} ${ay} ${bx - d} ${by} ${bx} ${by}`
  }
  const top = a.y + b.y + nodeHeight < height
  const lane = (top ? -16 : height + 16) + offset
  const d = forward ? 26 : -26
  return `M${ax} ${ay} h${d} V${lane} H${bx - d} V${by} H${bx}`
}
