// A preparation event and its elite share a single numbered map marker.
// Keep the service IDs for actions, prerequisite links and saved deep links.
export function routeBoard(run) {
  const {nodes} = run
  const aliases = new Map()
  const fights = nodes.filter(n => n.enemyHp > 0 && !n.optional)
  const levels = new Map(fights.map((n,i) => [n.nodeId, i+1]))
  if (run.journey) {
    for (const n of nodes) {
      if (!n.boundEliteId || !levels.has(n.boundEliteId)) continue
      aliases.set(n.status === 'cleared' ? n.nodeId : n.boundEliteId,
                  n.status === 'cleared' ? n.boundEliteId : n.nodeId)
    }
  }
  const resolve = id => aliases.get(id) || id
  const visible = nodes.filter(n => !aliases.has(n.nodeId))
  const level = n => levels.get(n.boundEliteId || n.nodeId)
  const row = n => run.journey ? level(n) || (levels.get(n.requires[0]) || 0)+1 : n.row
  const rows = Math.max(...visible.map(row),1)
  const counts = new Map()
  for (const n of visible) counts.set(row(n), (counts.get(row(n)) || 0)+1)
  const columns = Math.max(1,...counts.values())
  const markers = visible.map(n => {
    const r = row(n), count = counts.get(r)
    const x = count > 1 ? (100 * (n.col - .5)) / count :
      n.roomType === 'boss' ? 50 : [46,36,58,33,61,44,66,43][(r-1)%8]
    const y = rows === 1 ? 70 : 100 * (rows - r + .68) / (rows + .36)
    return {...n,level:level(n),x,y}
  })
  const coords = new Map(markers.map(m => [m.nodeId,m]))
  const edges = []
  for (const e of run.edges) {
    const a = coords.get(resolve(e.fromNodeId)), b = coords.get(resolve(e.toNodeId))
    if (!a || !b || a === b) continue
    const mid=(a.y+b.y)/2
    edges.push({key:a.nodeId+b.nodeId,from:a.nodeId,to:b.nodeId,
      d:`M${a.x} ${a.y} C${a.x} ${mid},${b.x} ${mid},${b.x} ${b.y}`,
      done:b.status==='cleared', active:a.status==='cleared', optional:b.optional})
  }
  return {markers,edges,columns,rows,resolve}
}
