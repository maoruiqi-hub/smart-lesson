export const tones = { recommended:'#ffd452', mastered:'#43daa0', unmastered:'#ff806b' }
export const categories = { recommended:'推荐学习', mastered:'已掌握', unmastered:'未掌握' }
export const types = { knowledge:'知识点' }
const relations = { prerequisite:'先修关系', related:'知识关联' }

export function learningNetwork(data) {
  const highlighted = new Set(data.goal?.recommended || [])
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
      meta: point.mastery == null ? '未评估' : point.mastery + '%',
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

// Keep the selected point on the rotation axis. Outer rings hold the whole course.
export function networkLayout(graph, anchor, width, height) {
  const center = graph.index.get('kp:' + anchor)
  if (!center) return { particles: [], edges: [] }
  const nearby = new Set(graph.neighbours.get(center.id).flatMap(e=>[e.from,e.to]))
  const others = graph.nodes.filter(n=>n!==center).sort((a,b)=>Number(nearby.has(b.id))-Number(nearby.has(a.id)))
  const particles = [{...center,x:0,y:0,z:0}]
  const rings = Math.max(1,Math.ceil((Math.sqrt(1+others.length)-1)/2))
  let offset=0
  for(let ring=1;offset<others.length;ring++) {
    const size=Math.min(8*ring,others.length-offset)
    for(let i=0;i<size;i++) {
      const a=2*Math.PI*i/size + ring*0.61
      const z=Math.sin(i*2.25-0.85)*115
      const scale=(1-z/900)*(ring/rings)
      particles.push({...others[offset++],x:width*.34*scale*Math.cos(a),y:height*.32*scale*Math.sin(a),z})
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
