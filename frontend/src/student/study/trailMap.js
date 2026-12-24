import { states } from './api'
export const palette = { mastered: '#137356', weak: '#bc561b', learning: '#316aab', unknown: '#64736d' }
const glyphs = {
  mastered: 'M7 16l6 6L25 9',
  weak: 'M16 7v11m0 5v1',
  learning: 'M16 6a10 10 0 1 0 0 20 10 10 0 0 0 0-20M16 6v20M12 8v16M9 11v10',
  unknown: 'M16 6a10 10 0 1 0 0 20 10 10 0 0 0 0-20',
  battle: 'M5 5l5 1 16 18-2 2L6 10Zm13 21 8-8M19 10l4-4 4-1-1 5-4 4M6 18l8 8m-5-3-4 4',
  boss: 'M5 10l6 6 5-10 5 10 6-6-3 13H8ZM9 26h14',
  rest: 'M15 5Q6 17 14 24l6-7-2 9Q31 17 15 5ZM6 27h20',
  shop: 'M6 14h20l-2-8H8ZM8 16v10h16V16m-9 10v-7h4v7',
  diagnosis: 'M6 6h20v20H6zM10 15l4 4 8-8',
}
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
function medallion(state, room, active) {
  const color = palette[state] || palette.unknown
  const type = (room?.type || room?.roomType || '').toLowerCase().replace('_room', '')
  const mark = glyphs[type === 'elite' ? 'battle' : type] || glyphs[state] || glyphs.unknown
  const svg =
    '<svg xmlns="http://www.w3.org/2000/svg" width="192" height="192" viewBox="0 0 80 80">' +
    (active
      ? '<circle cx="40" cy="40" r="38" fill="#ffedb9" fill-opacity=".7" stroke="#fff6d5" stroke-width="2"/><path d="M34 2h12l-6 7Z" fill="#86551d"/>'
      : '') +
    '<circle cx="40" cy="42" r="30" fill="#533d24" opacity=".45"/><circle cx="40" cy="40" r="30" stroke="#533c22" fill="#fff7db" stroke-width="1.5"/>' +
    '<circle cx="40" cy="40" r="26" stroke="' +
    color +
    '" fill="#fff7db" stroke-width="3"/><circle cx="40" cy="40" r="22" fill="' +
    color +
    '"/>' +
    '<path transform="translate(24,24)" fill="none" stroke="#fff9e5" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round" d="' +
    mark +
    '"/>' +
    (room?.status === 'locked'
      ? '<g transform="translate(59 58)"><circle r="12" fill="#263f3a" stroke="#ffe3a2" stroke-width="2"/><path d="M-5 0h10v6H-5zM-3 0v-3a3 3 0 0 1 6 0v3" stroke="#ffe3a2" fill="none" stroke-width="2"/></g>'
      : '') +
    '</svg>'
  return 'image://data:image/svg+xml;charset=UTF-8,' + encodeURIComponent(svg)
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
      active = focus === p.kpId
    const size = (dense ? 44 : compact ? 61 : 74) + (active ? 14 : 0)
    return {
      id: p.kpId,
      name: p.name,
      x: padX + x * (width - 2 * padX),
      y: padY + y * (height - 2 * padY - 31),
      symbol: medallion(p.state, room, active),
      symbolSize: size,
      label: {
        show: true,
        position: 'bottom',
        distance: -1,
        backgroundColor: active ? '#163e36' : '#fffbed',
        color: active ? '#fff6da' : '#203c34',
        borderColor: active ? '#f2c370' : '#c2ac82',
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
          states[p.state] +
          (p.mastery == null ? '' : ' ' + p.mastery + '%') +
          (room?.status === 'locked' ? ' · 关卡锁定' : ''),
      },
    }
  })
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
        left: 0,
        right: 0,
        top: 0,
        bottom: 0,
        roam: true,
        draggable: true,
        scaleLimit: { min: 0.6, max: 3 },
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
              color: active ? '#104e3e' : req ? '#696147' : '#655c4e',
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
