import type { KnowledgeNodeRecord as Node, KnowledgeEdgeRecord as Edge } from '../../../api/knowledge'

interface Branch {
  node: Node
  children: Branch[]
  leaves: number
  rows: number
}

export interface MapPoint {
  node: Node
  x: number
  y: number
  width: number
  path: string
  left: boolean
  primary: boolean
  branch: number
  hasChildren: boolean
}

export const rootWidth = 184
export const topicHeight = 50

// Only membership defines the hierarchy. Prerequisites and related nodes can
// cross chapters, run in either direction, or overlap a membership edge.
function forest(nodes: Node[], edges: Edge[], folded: Set<number>) {
  const branches = new Map<number, Branch>()
  const parents = new Map<number, number>()
  for (const node of nodes) {
    branches.set(node.id, { node, children: [], leaves: 1, rows: 1 })
    if (node.parentId != null) parents.set(node.id, node.parentId)
  }
  for (const edge of edges) {
    if (edge.relationType === 'CONTAINS' && !parents.has(edge.targetNodeId)) {
      parents.set(edge.targetNodeId, edge.sourceNodeId)
    }
  }
  const roots: Branch[] = []
  const attached = new Map<number, number>()
  for (const branch of branches.values()) {
    const id = branch.node.id
    const parentId = parents.get(id)
    const parent = parentId == null ? undefined : branches.get(parentId)
    // Promote filtered or missing parents' children, and break legacy cycles.
    let ancestor = parent?.node.id
    while (ancestor != null && ancestor !== id) ancestor = attached.get(ancestor)
    if (!parent || ancestor === id) roots.push(branch)
    else {
      parent.children.push(branch)
      attached.set(id, parent.node.id)
    }
  }
  function measure(branch: Branch) {
    if (!branch.children.length) return
    branch.children.forEach(measure)
    branch.leaves = branch.children.reduce((n, child) => n + child.leaves, 0)
    branch.rows = folded.has(branch.node.id) ? 1 : branch.children.reduce((n, child) => n + child.rows, 0)
  }
  roots.forEach(measure)
  return roots
}

// Keep course order on each side. Balance the full tree so folding a branch
// never moves another topic to the opposite side of the chapter.
function splitIndex(roots: Branch[]) {
  const total = roots.reduce((n, root) => n + root.leaves, 0)
  let left = 0
  let best = 0
  let distance = total
  roots.forEach((root, i) => {
    left += root.leaves
    const diff = Math.abs(total - 2 * left)
    if (diff < distance) {
      best = i + 1
      distance = diff
    }
  })
  return best
}

export function mindMapLayout(nodes: Node[], edges: Edge[], folded = new Set<number>(), compact = false) {
  const roots = forest(nodes, edges, folded)
  const split = splitIndex(roots)
  const sides = [roots.slice(0, split), roots.slice(split)]
  const rows = sides.map(side => side.reduce((n, b) => n + b.rows, 0))
  const maxRows = Math.max(1, ...rows)
  const flat = roots.length === nodes.length
  const step = maxRows > 6 ? 62 : 78
  const height = Math.max(94, (maxRows - 1) * step + 66)
  const points: MapPoint[] = []
  let minX = 0
  let maxX = rootWidth

  // Lay out in chapter-relative coordinates, then translate the whole tree
  // once. Each sibling owns a disjoint vertical interval of leaf rows.
  sides.forEach((side, sideIndex) => {
    const left = sideIndex === 0
    const sign = left ? -1 : 1
    const rowHeight = step * Math.min(1.55, maxRows / Math.max(1, rows[sideIndex]!))
    function place(branch: Branch, color: number, startX: number, startY: number, top: number, primary: boolean) {
      const { node, children } = branch
      const middle = top + branch.rows * rowHeight / 2
      const gap = primary ? (compact ? 54 : 86) : (compact ? 48 : 70)
      const width = flat ? 178 : (primary ? 148 : 138) - (compact ? 18 : 0)
      const endX = startX + sign * gap
      const x = left ? endX - width : endX
      const endY = middle + (!primary && !children.length ? topicHeight / 2 - 4 : 0)
      const bend = sign * gap * .5
      const path = `M${startX} ${startY} C${startX + bend} ${startY} ${endX - bend} ${endY} ${endX} ${endY}`
      points.push({ node, path, x, y: middle - topicHeight / 2, width, primary, left,
        hasChildren: !!children.length, branch: color })
      minX = Math.min(minX, x - (children.length ? 14 : 0))
      maxX = Math.max(maxX, x + width + (children.length ? 14 : 0))
      if (folded.has(node.id)) return
      let childTop = top
      for (const child of children) {
        place(child, color, endX + sign * width, middle, childTop, false)
        childTop += child.rows * rowHeight
      }
    }
    let top = (height - rows[sideIndex]! * rowHeight) / 2
    side.forEach((root, index) => {
      const offset = (index - (side.length - 1) / 2) * Math.min(12, 48 / Math.max(1, side.length - 1))
      place(root, index + (left ? 0 : split), left ? 0 : rootWidth, height / 2 + offset, top, true)
      top += root.rows * rowHeight
    })
  })
  return { points, width: maxX - minX, height, origin: -minX }
}
