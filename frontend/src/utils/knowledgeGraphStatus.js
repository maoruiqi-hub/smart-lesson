export const KNOWLEDGE_STATUS_VALUES = ['weak', 'learning', 'mastered', 'unknown']

export const KNOWLEDGE_STATUS_LABELS = {
  weak: '薄弱',
  learning: '学习中',
  mastered: '已掌握',
  unknown: '未评估'
}

export const normalizeKnowledgeStatus = value => {
  const text = String(value ?? '').trim()
  return KNOWLEDGE_STATUS_VALUES.includes(text) ? text : ''
}

// 与后端 GuideEvidenceAssembler.stateFromEvidence 的掌握度阈值保持一致
export const deriveMasteryStatus = score => {
  if (score === null || score === undefined || score === '') return 'unknown'
  const value = Number(score)
  if (!Number.isFinite(value)) return 'unknown'
  if (value < 60) return 'weak'
  if (value >= 85) return 'mastered'
  return 'learning'
}

export const buildMasteryScoreMap = rows => {
  const map = new Map()
  for (const row of Array.isArray(rows) ? rows : []) {
    if (!row) continue
    const id = row.knowledgePointId ?? row.knowledge_point_id ?? row.kpId
    if (id === undefined || id === null) continue
    const score = row.masteryScore ?? row.mastery_score ?? row.score ?? null
    map.set(String(id), score)
  }
  return map
}

export const deriveNodeStatus = (node, masteryMap) => {
  const explicit = normalizeKnowledgeStatus(node?.masteryStatus ?? node?.knowledgeStatus)
  if (explicit) return explicit
  const id = String(node?.knowledgePointId ?? node?.id ?? '')
  const score = masteryMap instanceof Map ? masteryMap.get(id) : null
  return deriveMasteryStatus(score)
}

export const filterGraphByStatus = (nodes, edges, status, masteryMap) => {
  const list = Array.isArray(nodes) ? nodes : []
  const links = Array.isArray(edges) ? edges : []
  const normalized = normalizeKnowledgeStatus(status)
  if (!normalized) return { nodes: list, edges: links, applied: false }
  const filteredNodes = list.filter(node => deriveNodeStatus(node, masteryMap) === normalized)
  const ids = new Set(filteredNodes.map(node => String(node?.knowledgePointId ?? node?.id ?? '')))
  const filteredEdges = links.filter(edge => {
    const from = String(edge?.fromKnowledgePointId ?? edge?.from ?? '')
    const to = String(edge?.toKnowledgePointId ?? edge?.to ?? '')
    return ids.has(from) && ids.has(to)
  })
  return { nodes: filteredNodes, edges: filteredEdges, applied: true }
}
