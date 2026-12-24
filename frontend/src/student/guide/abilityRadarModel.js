import { clampPct, masteryState, masteryStateLabel, round1 } from './model'

const idOf = (obj, keys) => {
  for (const key of keys) {
    if (obj && obj[key] !== undefined && obj[key] !== null && obj[key] !== '') return String(obj[key])
  }
  return ''
}

const pickNumber = (...values) => {
  for (const value of values) {
    if (value !== null && value !== undefined && value !== '' && Number.isFinite(Number(value))) {
      return Number(value)
    }
  }
  return null
}

export const buildMasteryIndex = masteryRows => {
  const map = new Map()
  ;(Array.isArray(masteryRows) ? masteryRows : []).forEach(item => {
    const id = idOf(item, ['knowledgePointId', 'knowledge_point_id', 'kpId', 'id'])
    const score = pickNumber(item?.masteryScore, item?.mastery_score, item?.mastery, item?.score)
    if (id && score !== null) map.set(id, score)
  })
  return map
}

export const buildKnowledgeIndex = knowledgePoints => {
  const map = new Map()
  ;(Array.isArray(knowledgePoints) ? knowledgePoints : []).forEach(point => {
    const id = idOf(point, ['knowledgePointId', 'knowledge_point_id', 'kpId', 'id'])
    if (id) map.set(id, point)
  })
  return map
}

export const mappingWeight = (mapping, point) => {
  const rawWeight = pickNumber(mapping?.weight, mapping?.mappingWeight, mapping?.mapping_weight,
    mapping?.relationWeight, mapping?.relation_weight)
  if (rawWeight !== null && rawWeight > 0) return rawWeight
  const importance = pickNumber(point?.importance)
  if (importance !== null && importance > 0) return importance
  return 1
}

export const buildDimensionKnowledgePoints = ({ abilityId, mappings, knowledgeIndex, masteryIndex }) => {
  const linked = (Array.isArray(mappings) ? mappings : []).filter(item =>
    idOf(item, ['abilityPointId', 'ability_point_id', 'abilityId']) === String(abilityId))
  const seen = new Set()
  const out = []
  linked.forEach(mapping => {
    const kpId = idOf(mapping, ['knowledgePointId', 'knowledge_point_id', 'kpId'])
    if (!kpId || seen.has(kpId)) return
    seen.add(kpId)
    const point = knowledgeIndex.get(kpId)
    const raw = masteryIndex.has(kpId) ? masteryIndex.get(kpId) : null
    const mastery = raw === null ? null : clampPct(raw)
    const state = masteryState(mastery)
    out.push({
      id: kpId,
      name: point?.name || point?.knowledgePointName || kpId,
      mastery,
      masteryLabel: mastery === null ? '未评估' : `${mastery}%`,
      state,
      stateLabel: masteryStateLabel(state),
      importance: pickNumber(point?.importance) ?? 1,
      weight: mappingWeight(mapping, point)
    })
  })
  return out
}

export const weightedAverage = points => {
  const evidenced = (points || []).filter(item => item.mastery !== null && item.mastery !== undefined)
  if (!evidenced.length) return null
  const weightSum = evidenced.reduce((sum, item) => sum + Number(item.weight || 0), 0)
  if (weightSum <= 0) return null
  return round1(evidenced.reduce((sum, item) => sum + Number(item.mastery) * Number(item.weight), 0) / weightSum)
}

const normalizeBackendDims = abilityRadar => {
  const raw = Array.isArray(abilityRadar?.dimensions) ? abilityRadar.dimensions : []
  return raw.map(item => {
    const abilityPointId = idOf(item, ['abilityPointId', 'ability_point_id', 'abilityId', 'id'])
    const afterRaw = pickNumber(item?.afterScore, item?.after_score, item?.score, item?.value)
    const beforeRaw = pickNumber(item?.beforeScore, item?.before_score, item?.before)
    const value = afterRaw === null ? null : clampPct(afterRaw)
    const before = beforeRaw === null ? null : clampPct(beforeRaw)
    const deltaRaw = pickNumber(item?.deltaScore, item?.delta_score, item?.delta)
    const delta = deltaRaw === null ? (value !== null && before !== null ? round1(value - before) : null) : round1(deltaRaw)
    const covered = pickNumber(item?.evidenceKnowledgeCount, item?.evidence_knowledge_count,
      item?.evidencedCount, item?.evidenced_count, item?.coveredCount, item?.covered)
    const totalLinked = pickNumber(item?.totalKnowledgeCount, item?.total_knowledge_count,
      item?.totalCount, item?.total_count, item?.totalLinked, item?.total)
    return {
      abilityPointId,
      name: item?.name || item?.abilityPointName || item?.ability_point_name || abilityPointId,
      description: item?.description || '',
      value,
      beforeValue: before,
      afterValue: value,
      delta,
      reason: item?.reason || item?.aiSummary || item?.summary || '',
      coverage: covered !== null && totalLinked !== null
        ? { covered, total: totalLinked, text: `${covered}/${totalLinked}` }
        : null,
      source: 'backend',
      state: masteryState(value)
    }
  })
}

/**
 * 计算雷达维度。
 * 1. 有同映射版本后端雷达时优先使用（节点模式只展示对应评价前后快照，不拿当前累计分相减）。
 * 2. 缺失维度回退到已关联且有证据知识点的加权平均：映射权重 > importance > 1，保留一位小数。
 * 3. 无证据保持 null（未评估），绝不给 0 分。
 */
export const buildAbilityRadarDims = ({
  abilityPoints = [],
  mappings = [],
  knowledgePoints = [],
  masteryRows = [],
  abilityRadar = null,
  nodeMode = false
} = {}) => {
  const knowledgeIndex = buildKnowledgeIndex(knowledgePoints)
  const masteryIndex = buildMasteryIndex(masteryRows)
  const backendDims = normalizeBackendDims(abilityRadar)
  const backendMap = new Map(backendDims.map(dim => [dim.abilityPointId, dim]))
  const backendUsable = backendDims.length > 0
    && (!nodeMode || abilityRadar?.mode === 'node')
  // 节点模式：只认后端节点前后快照；缺失时保持未评估，不拿当前累计掌握度冒充
  if (nodeMode && !backendUsable) {
    return (Array.isArray(abilityPoints) ? abilityPoints : []).map(ability => {
      const id = idOf(ability, ['abilityPointId', 'ability_point_id', 'id'])
      return {
        abilityPointId: id,
        name: ability.name || ability.title || id,
        description: ability.description || '',
        value: null,
        beforeValue: null,
        afterValue: null,
        delta: null,
        reason: '',
        coverage: null,
        source: 'none',
        state: 'unknown',
        knowledgePoints: buildDimensionKnowledgePoints({ abilityId: id, mappings, knowledgeIndex, masteryIndex })
      }
    })
  }

  const abilityList = Array.isArray(abilityPoints) && abilityPoints.length
    ? abilityPoints
    : backendDims.map(dim => ({ abilityPointId: dim.abilityPointId, name: dim.name, description: dim.description }))

  const dims = abilityList.map(ability => {
    const id = idOf(ability, ['abilityPointId', 'ability_point_id', 'id'])
    const backend = backendMap.get(id)
    const kps = buildDimensionKnowledgePoints({ abilityId: id, mappings, knowledgeIndex, masteryIndex })
    if (backend) {
      return {
        ...backend,
        name: ability.name || backend.name || id,
        description: ability.description || backend.description || '',
        knowledgePoints: kps
      }
    }
    const value = weightedAverage(kps)
    const evidenced = kps.filter(k => k.mastery !== null)
    return {
      abilityPointId: id,
      name: ability.name || ability.title || id,
      description: ability.description || '',
      value,
      beforeValue: null,
      afterValue: value,
      delta: null,
      reason: '',
      coverage: kps.length ? { covered: evidenced.length, total: kps.length, text: `${evidenced.length}/${kps.length}` } : null,
      source: value === null ? 'none' : 'fallback',
      state: masteryState(value),
      knowledgePoints: kps
    }
  })

  // 后端有但 abilityPoints 未列出的维度也保留
  backendDims.forEach(dim => {
    if (!dims.some(d => d.abilityPointId === dim.abilityPointId)) {
      dims.push({
        ...dim,
        knowledgePoints: buildDimensionKnowledgePoints({
          abilityId: dim.abilityPointId, mappings, knowledgeIndex, masteryIndex
        })
      })
    }
  })
  return dims
}

export const radarMode = dims => {
  const valid = (dims || []).filter(d => d.value !== null && d.value !== undefined)
  return {
    validDims: valid,
    useChart: valid.length >= 3,
    useBars: valid.length < 3
  }
}

export const formatDimValue = dim => {
  if (!dim || dim.value === null || dim.value === undefined) return '未评估'
  return `${round1(dim.value)}%`
}

export const buildRadarDisplay = dims => {
  const mode = radarMode(dims)
  return {
    ...mode,
    rows: (dims || []).map(dim => ({
      ...dim,
      valueLabel: formatDimValue(dim),
      coverageLabel: dim.coverage ? `${dim.coverage.covered}/${dim.coverage.total}` : '',
      beforeLabel: dim.beforeValue === null || dim.beforeValue === undefined ? '未评估' : `${round1(dim.beforeValue)}%`,
      afterLabel: dim.afterValue === null || dim.afterValue === undefined ? '未评估' : `${round1(dim.afterValue)}%`,
      deltaLabel: dim.delta === null || dim.delta === undefined ? ''
        : `${dim.delta > 0 ? '+' : ''}${round1(dim.delta)}`
    }))
  }
}
