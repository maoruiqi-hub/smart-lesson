import { clipFor } from './personal'
import { materialGroups, segmentText } from './presentation'
import { labels } from './api'

export const tones = {
  mastered: '#58e6b5',
  learning: '#55b4ff',
  weak: '#ffab64',
  unknown: '#b2bed3',
  skill: '#b89bff',
  resource: '#69dcf6',
  task: '#8aa9ff',
  error: '#ff8883',
  drill: '#62d9c9',
}
export const types = {
  knowledge: '知识点',
  skill: '课程能力',
  resource: '学习资源',
  task: '课程任务',
  error: '错题记录',
  drill: '专项练习',
}
export const relations = {
  prerequisite: '先修关系',
  related: '知识关联',
  skill: '能力映射',
  resource: '对应资料',
  task: '考查知识',
  error: '错题归属',
  drill: '练习范围',
  material: '任务指定资料',
}

// The catalog retains every record. The spatial view samples the neighbourhood, never synthetic edges.
export function learningNetwork(data, visible, mistakes, readOnly = false) {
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
  for (const point of visible) {
    add({
      id: kid(point.kpId),
      type: 'knowledge',
      label: point.name,
      color: tones[point.state],
      point,
      kpId: point.kpId,
      meta: point.mastery == null ? '未评估' : point.mastery + '%',
    })
  }
  for (const edge of data.edges || [])
    connect(kid(edge.from), kid(edge.to), edge.type === 'prerequisite' ? 'prerequisite' : 'related')
  if (!readOnly) {
    for (const point of visible) {
      const kpId = point.kpId
      const evidence = mistakes.filter((row) => String(row.knowledgePointId) === kpId)
      if (evidence.length) {
        const item = add({
          id: 'error:' + kpId,
          type: 'error',
          label: '错题记录',
          color: tones.error,
          kpId,
          evidence,
          meta: evidence.length + ' 次',
        })
        connect(kid(kpId), item.id, 'error')
      }
      const relevant = (data.resources || []).filter((r) => r.kpIds.includes(kpId))
      for (const resource of materialGroups(relevant, data.tasks, kpId)) {
        const clip = clipFor(resource.sources || [resource], kpId)
        const title = clip?.segment.title || resource.title
        const item = add({
          id: JSON.stringify(['resource', kpId, resource.kind, resource.id]),
          type: 'resource',
          label: title || '学习资源',
          color: tones.resource,
          kpId,
          resource,
          clip,
          meta: clip ? segmentText(clip.segment) : '资料',
        })
        connect(kid(kpId), item.id, 'resource')
      }
      const prior = (data.recentDrills || []).filter((d) => String(d.kpId) === kpId)
      if ((point.canDrill && point.state !== 'mastered') || prior.length) {
        const item = add({
          id: 'drill:' + kpId,
          type: 'drill',
          label: point.name + '专项',
          color: tones.drill,
          kpId,
          prior,
          meta: prior.length ? '最近 ' + prior[0].correctCount + '/3' : '3 题',
        })
        connect(kid(kpId), item.id, 'drill')
      }
    }
    for (const [type, rows] of [
      ['skill', data.abilities || []],
      ['task', data.tasks || []],
    ]) {
      for (const entry of rows) {
        const parents = [...new Set((entry.kpIds || []).map(String))].filter((id) => index.has(kid(id)))
        if (!parents.length) continue
        const task = type === 'task'
        const item = add({
          id: type + ':' + (task ? entry.taskNo : entry.abilityId),
          type,
          color: tones[type],
          label: task ? entry.taskName || '课程任务' : entry.name,
          meta: task ? labels[entry.state] : '能力',
          entry,
          kpId: parents[0],
        })
        parents.forEach((id) => connect(kid(id), item.id, type))
        if (task && entry.material) {
          for (const n of nodes)
            if (
              n.type === 'resource' &&
              parents.includes(n.kpId) &&
              (n.resource.sources || [n.resource]).some(
                (r) => r.kind === entry.material.kind && String(r.id) === String(entry.material.id)
              )
            )
              connect(item.id, n.id, 'material')
        }
      }
    }
  }
  const neighbours = new Map(nodes.map((n) => [n.id, []]))
  for (const e of links) {
    neighbours.get(e.from).push(e)
    neighbours.get(e.to).push(e)
  }
  return { nodes, links, index, neighbours }
}

// Coordinates are set once per selection or viewport size; yaw and pitch only change projection.
export function networkLayout(graph, anchor, active, layers, width, height) {
  const compact = width < 580
  const center = graph.index.get('kp:' + anchor)
  if (!center) return { particles: [], edges: [] }
  const nearby = new Set(graph.neighbours.get(center.id).flatMap((e) => [e.from, e.to]))
  const primary = graph.nodes
    .filter((n) => n.type === 'knowledge' && n !== center)
    .sort((a, b) => Number(nearby.has(b.id)) - Number(nearby.has(a.id)))
    .slice(0, compact ? 4 : 8)
  const points = [center, ...primary],
    included = new Set(points.map((n) => n.id))
  const linked = graph.links.filter((e) => included.has(e.from) || included.has(e.to))
  const attached = new Set(linked.flatMap((e) => [e.from, e.to]))
  const priority = { error: 0, resource: 1, skill: 2, task: 3, drill: 4 }
  const candidates = graph.nodes
    .filter((n) => n.type !== 'knowledge' && layers.includes(n.type) && attached.has(n.id))
    .sort((a, b) => priority[a.type] - priority[b.type])
  const capacity = Math.max(
    3,
    Math.min(28, Math.floor((width * height) / (compact ? 15000 : 17400))) - points.length
  )
  const extra = candidates.slice(0, capacity)
  const inspected = candidates.find((n) => n.id === active)
  if (inspected && !extra.includes(inspected)) extra[extra.length - 1] = inspected
  // Default camera frames a near and far plane. Correct the initial offsets for perspective.
  const particles = []
  const place = (node, sx, sy, z) => {
    const d = (900 - z) / 900
    particles.push({ ...node, x: sx * d, y: sy * d, z })
  }
  place(center, 0, 0, 32)
  const rx = width * (compact ? 0.265 : 0.262),
    ry = height * (compact ? 0.235 : 0.206)
  primary.forEach((node, i) => {
    const angle = (2 * Math.PI * i) / primary.length - 2.68
    place(node, rx * Math.cos(angle), ry * Math.sin(angle) * 1.14, Math.sin(i * 2.25 - 0.85) * 125)
  })
  const anchors = new Map(particles.map((p) => [p.id, p]))
  // Distribute actual resources around the perimeter, keeping related items close to their parents.
  const slots = extra.map((_, i) => {
    const a = (2 * Math.PI * (i + 0.25)) / extra.length
    const square = (t) => Math.sign(t) * Math.pow(Math.abs(t), 0.72)
    return {
      x: (width / 2 - (compact ? 47 : 74)) * square(Math.cos(a)),
      y: (height / 2 - 61) * square(Math.sin(a)),
      z: 120 * Math.sin(i * 2.39 + 0.17),
    }
  })
  const ordered = extra
    .map((item) => {
      const owners = graph.neighbours
        .get(item.id)
        .map((e) => anchors.get(e.from) || anchors.get(e.to))
        .filter(Boolean)
      return { item, owners, dist: owners.reduce((total, p) => total + Math.hypot(p.x, p.y), 0) }
    })
    .sort((a, b) => b.dist - a.dist)
  for (const { item, owners } of ordered) {
    const cost = (s) => owners.reduce((total, p) => total + Math.hypot(s.x - p.x, s.y - p.y), 0)
    const slot = slots.sort((a, b) => cost(a) - cost(b))[0]
    slots.shift()
    place(item, slot.x, slot.y, slot.z)
    included.add(item.id)
  }
  return { particles, edges: graph.links.filter((e) => included.has(e.from) && included.has(e.to)) }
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
