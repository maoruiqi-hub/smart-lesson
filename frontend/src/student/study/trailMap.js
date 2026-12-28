import { tones, categories } from './learningNetwork'
export function roomFor(rooms, id) {
  const matches = rooms.filter((r) => String(r.kpId) === id)
  const enterable = (r) => ['available', 'failed'].includes(r.status)
  return (
    matches.find(
      (r) =>
        enterable(r) &&
        ['battle', 'elite', 'boss', 'battle_room'].includes((r.roomType || r.type || '').toLowerCase())
    ) ||
    matches.find(enterable) ||
    matches.find((r) => r.status === 'locked') ||
    matches[0]
  )
}
export function nearestRoom(rooms, id) {
  const first = roomFor(rooms, id)
  if (!first) return null
  const queue = [first],
    seen = new Set(),
    byId = new Map(rooms.map((n) => [n.nodeId, n]))
  for (let i = 0; i < queue.length; i++) {
    const n = queue[i]
    if (!n || seen.has(n.nodeId)) continue
    seen.add(n.nodeId)
    if (['available', 'failed'].includes(n.status)) return n
    for (const key of n.requires || []) queue.push(byId.get(key))
  }
  return null
}
// Position prerequisites before successors. A cycle never blocks independent chapters.
export function positions(nodes, edges, portrait) {
  const depth = new Map(),
    degree = new Map(),
    next = new Map()
  for (const { kpId } of nodes) {
    depth.set(kpId, 0)
    degree.set(kpId, 0)
    next.set(kpId, [])
  }
  for (const { from, to, type } of edges)
    if (type === 'prerequisite' && next.has(from) && next.has(to)) {
      next.get(from).push(to)
      degree.set(to, degree.get(to) + 1)
    }
  const queue = [...degree.keys()].filter((k) => !degree.get(k))
  for (let i = 0; i < queue.length; i++) {
    const key = queue[i]
    for (const n of next.get(key)) {
      depth.set(n, Math.max(depth.get(n), depth.get(key) + 1))
      degree.set(n, degree.get(n) - 1)
      if (!degree.get(n)) queue.push(n)
    }
  }
  const levels = []
  const cap = Math.max(2, Math.ceil(Math.sqrt(nodes.length)))
  for (const p of nodes) (levels[depth.get(p.kpId)] ??= []).push(p)
  const columns = levels.flatMap((col) => {
    const rows = []
    for (let i = 0; i < col.length; i += cap) rows.push(col.slice(i, i + cap))
    return rows
  })
  return columns.flatMap((col, i) =>
    col.map((p, j) => {
      const along = columns.length === 1 ? 0.5 : i / (columns.length - 1)
      const across =
        col.length > 1
          ? j / (col.length - 1)
          : columns.length === 1
          ? 0.5
          : 0.74 - 0.55 * along + (i % 2 ? -0.14 : 0)
      return { p, x: portrait ? across : along, y: portrait ? along : across }
    })
  )
}
export function trailOptions(nodes, edges, focus, rooms, width, height) {
  const compact = width < 520,
    portrait = width < 460,
    dense = nodes.length > 9
  const ids = new Set(nodes.map((p) => p.kpId))
  const links = edges.filter((e) => ids.has(e.from) && ids.has(e.to))
  const layer = positions(nodes, links, portrait)
  const padX = compact ? 68 : Math.round(width * 0.15)
  const padY = compact ? 62 : Math.round(height * 0.23)
  const data = layer.map(({ p, x, y }) => {
    const room = roomFor(rooms, p.kpId),
      active = focus === p.kpId, category=p.category || (p.state==='mastered'?'mastered':'unmastered')
    const size = (dense ? 20 : compact ? 30 : 38) + (active ? 9 : 0)
    return {
      id: p.kpId,
      name: p.name,
      x: padX + x * (width - 2 * padX),
      y: padY + y * (height - 2 * padY - 31),
      symbol: 'circle',
      itemStyle: {
        color: tones[category],
        borderColor: tones[category], borderWidth: 2, shadowColor: tones[category], shadowBlur: active ? 22 : 10
      },
      symbolSize: size,
      label: {
        show: true,
        position: 'bottom',
        distance: 8,
        backgroundColor: active ? '#1a3047' : '#0a1a29',
        color: active ? '#fff' : '#cee1ee',
        borderColor: active ? tones[category] : '#2e465a',
        borderWidth: 1.3,
        borderRadius: 7,
        padding: [5, 10],
        fontSize: dense ? 12 : 14,
        fontWeight: 'bold',
        formatter: () => (p.name.length > 7 ? p.name.slice(0, 6) + '…' : p.name),
        shadowColor: '#1b251936',
        shadowBlur: 5,
        shadowOffsetY: 2,
      },
      tooltip: {
        formatter: () =>
          p.name +
          '  ' +
          categories[category] +
          (p.mastery == null ? '' : ' ' + p.mastery + '%') +
          (room?.status === 'locked' ? ' · 关卡锁定' : ''),
      },
    }
  })
  const selected=data.find(n=>n.id===focus)
  const zoom=selected ? data.reduce((z,n)=>Math.min(z,
    (width/2-40)/Math.max(1,Math.abs(n.x-selected.x)),
    (height/2-42)/Math.max(1,Math.abs(n.y-selected.y))),1) : 1
  // Invisible extent points keep ECharts zoom centred on small or one-dimensional graphs.
  for (const [index, [x, y]] of [[0, 0], [width, height]].entries())
    data.push({ id: `__extent:${index}`, silent: true, x, y, symbol: 'none', label: { show: false }, tooltip: { show: false } })
  return {
    animation: false,
    tooltip: { renderMode: 'richText' },
    series: [
      {
        type: 'graph',
        layout: 'none',
        zoom: Math.max(0.5,zoom),
        center: selected ? [selected.x,selected.y] : undefined,
        left: 0,
        right: 0,
        top: 0,
        bottom: 0,
        roam: true,
        draggable: true,
        scaleLimit: { min: 0.5, max: 3 },
        data,
        nodeScaleRatio: 0.3,
        emphasis: { focus: 'adjacency' },
        blur: { itemStyle: { opacity: 0.65 } },
        links: links.map((e) => {
          const req = e.type === 'prerequisite',
            active = req && (focus === e.from || focus === e.to)
          return {
            source: e.from,
            target: e.to,
            symbol: ['none', req ? 'arrow' : 'none'],
            symbolSize: [0, 11],
            lineStyle: {
              curveness: 0.08,
              opacity: 1,
              type: req ? 'solid' : 'dashed',
              color: active ? '#98daff' : req ? '#598bab' : '#597086',
              width: active ? 4 : 2.5,
              shadowColor: '#ffefb4',
              shadowBlur: 4,
            },
          }
        }),
      },
    ],
  }
}
