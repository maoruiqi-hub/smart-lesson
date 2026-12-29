export const tones = { recommended:'#ffd452', mastered:'#43daa0', unmastered:'#ff806b' }
export const categories = { recommended:'推荐学习', mastered:'已掌握', unmastered:'未掌握' }
export const types = { knowledge:'知识点' }
const relations = { prerequisite:'先修关系', related:'知识关联' }

export function learningNetwork(data, radarKpId) {
  const highlighted = new Set(data.goal?.recommended || [])
  if (radarKpId) highlighted.add(radarKpId)
  if (!highlighted.size) {
    const first = corePoint(data)
    const point = data.nodes.find(p => p.kpId === first)
    if (point && point.state !== 'mastered' && !(point.mastery >= 85)) highlighted.add(first)
  }
  const nodes = [],
    links = [],
    index = new Map(),
    edgeIds = new Set()
  function add(node) {
    if (!index.has(node.id)) {
      nodes.push(node)
      index.set(node.id, node)
    }
    return index.get(node.id)
  }
  function connect(from, to, type) {
    const id = JSON.stringify([from, to, type])
    if (from === to || !index.has(from) || !index.has(to) || edgeIds.has(id)) return
    edgeIds.add(id)
    links.push({ id, from, to, type, label: relations[type] })
  }
  const kid = (key) => 'kp:' + key
  for (const point of data.nodes) {
    const category = highlighted.has(point.kpId) ? 'recommended'
      : point.state === 'mastered' || point.mastery >= 85 ? 'mastered' : 'unmastered'
    add({
      id: kid(point.kpId),
      type: 'knowledge',
      label: point.name,
      category, color: tones[category],
      point,
      kpId: point.kpId,
      meta: categories[category],
    })
  }
  for (const edge of data.edges || [])
    connect(kid(edge.from), kid(edge.to), edge.type === 'prerequisite' ? 'prerequisite' : 'related')
  const neighbours = new Map(nodes.map((n) => [n.id, []]))
  for (const e of links) {
    neighbours.get(e.from).push(e)
    neighbours.get(e.to).push(e)
  }
  return { nodes, links, index, neighbours }
}

// Deliberate deep links (radar, reports, selected nodes) override the initial study priority.
export function corePoint(data, requested) {
  const points = data?.nodes || []
  const byId = new Map(points.map(p => [p.kpId, p]))
  if (byId.has(requested)) return requested
  const target = data?.goal?.recommended?.find(id => byId.has(id))
  if (target) return target
  const rank = point => {
    if (point.state === 'mastered' || point.mastery >= 85) return 3
    if (point.mastery != null) return 0
    const blocked = data.edges?.some(e => e.type === 'prerequisite' && e.to === point.kpId &&
      byId.has(e.from) && byId.get(e.from).state !== 'mastered' && !(byId.get(e.from).mastery >= 85))
    return blocked ? 2 : 1
  }
  return [...points].sort((a,b) => rank(a) - rank(b) || (a.mastery ?? 0) - (b.mastery ?? 0) ||
    (b.importance || 1) - (a.importance || 1))[0]?.kpId
}

// Keep the selected point on the rotation axis. Outer rings hold the whole course.
export function networkLayout(graph, anchor, width, height) {
  const center = graph.index.get('kp:' + anchor)
  if (!center) return { particles: [], edges: [] }
  // Place close neighbours in the first ring and retain chapter order on the perimeter.
  const nearby = new Set(graph.neighbours.get(center.id).flatMap(e => [e.from,e.to]))
  const others = graph.nodes.filter(n => n !== center).sort((a,b) =>
    Number(nearby.has(b.id)) - Number(nearby.has(a.id)) ||
    Number(b.category === 'recommended') - Number(a.category === 'recommended') ||
    (a.point.chapter || '').localeCompare(b.point.chapter || '','zh-CN'))
  const particles = [{...center,x:0,y:0,z:0}]
  const rings = Math.max(1, Math.ceil((Math.sqrt(1 + others.length * 4 / 3) - 1) / 2))
  let offset = 0
  for (let ring = 1; offset < others.length; ring++) {
    const size = Math.min(6 * ring, others.length - offset)
    for (let i = 0; i < size; i++) {
      const a = 2 * Math.PI * i / size + (ring % 2 ? 0 : Math.PI / size)
      const z = Math.sin(i*2.25-0.85) * Math.min(94, height*.18)
      const scale = (1-z/900) * Math.pow(ring / rings, .87)
      particles.push({ ...others[offset++], x: width*.413*scale*Math.cos(a), y:height*.39*scale*Math.sin(a), z })
    }
  }
  return {particles,edges:graph.links}
}

export function project(x, y, z, camera) {
  const { yaw, pitch, scale, width, height } = camera
  const xx = x * Math.cos(yaw) + z * Math.sin(yaw)
  const zz = z * Math.cos(yaw) - x * Math.sin(yaw)
  const yy = y * Math.cos(pitch) - zz * Math.sin(pitch)
  const depth = y * Math.sin(pitch) + zz * Math.cos(pitch)
  const k = (900 * scale) / (900 - Math.min(690, depth))
  return { x: width / 2 + xx * k, y: height / 2 + yy * k, z: depth, k }
}
