// 成长档案 / 角色资料 纯数据归一化工具：null 表示数据不足，绝不伪造 0 分。
export const DIMENSION_KEYS = ['selfDiscipline', 'engagement', 'growthMomentum', 'actualProficiency']

export const KIND_LABELS = {
  process: '过程',
  change: '变化',
  result: '结果'
}

const STATUS_TEXT = {
  available: '证据充足',
  partial: '部分可算',
  unavailable: '数据不足',
  insufficient: '证据不足',
  ok: '正常',
  stale: '缓存数据',
  fallback: '兼容数据',
  mock: '模拟',
  disabled: '未启用',
  failed: '失败'
}

const SOURCE_LABELS = {
  profile: '角色档案',
  achievements: '成就',
  growthHistory: '成长流水',
  competencyHistory: '能力变化',
  assessment: '成绩',
  learning: '学习证据',
  external: '正式成绩源',
  local: '本仓成绩',
  legacy: '平台成绩',
  cache: '成绩缓存',
  legacy_fallback: '兼容成绩'
}

const toScore = value => {
  if (value === null || value === undefined || value === '') return null
  const n = Number(value)
  return Number.isFinite(n) ? n : null
}

export const dimensionStatusText = status => STATUS_TEXT[status] || status || '数据不足'

export const sourceLabel = source => SOURCE_LABELS[source] || source || '数据源'

export const formatScore = score => {
  const n = toScore(score)
  if (n === null) return '数据不足'
  return Number.isInteger(n) ? String(n) : n.toFixed(1)
}

export const formatPercent = value => {
  const n = toScore(value)
  if (n === null) return '—'
  const pct = n <= 1 ? Math.round(n * 1000) / 10 : Math.round(n * 10) / 10
  return `${Number.isInteger(pct) ? pct : pct.toFixed(1)}%`
}

export const formatDateTime = value => {
  if (!value) return ''
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return String(value)
  const pad = n => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

export const normalizeSubMetric = raw => {
  const item = raw && typeof raw === 'object' ? raw : {}
  const score = toScore(item.score)
  return {
    key: item.key || '',
    label: item.label || item.key || '子指标',
    score,
    display: item.display || (score === null ? '—' : formatScore(score)),
    raw: item.raw && typeof item.raw === 'object' ? item.raw : {},
    status: item.status || (score === null ? 'unavailable' : 'available'),
    explain: item.explain || '',
    reason: item.reason || ''
  }
}

export const normalizeDimension = raw => {
  const item = raw && typeof raw === 'object' ? raw : {}
  const score = toScore(item.score)
  const weight = toScore(item.weight)
  return {
    key: item.key || '',
    label: item.label || item.key || '维度',
    kind: item.kind || 'process',
    kindLabel: KIND_LABELS[item.kind] || item.kind || '',
    score,
    status: item.status || (score === null ? 'unavailable' : 'available'),
    weight: weight === null ? 0 : weight,
    effectiveWeight: toScore(item.effectiveWeight),
    sampleCount: Number.isFinite(Number(item.sampleCount)) ? Number(item.sampleCount) : 0,
    summary: item.summary || '',
    reason: item.reason || '',
    subMetrics: Array.isArray(item.subMetrics) ? item.subMetrics.map(normalizeSubMetric) : []
  }
}

export const normalizeSummary = raw => {
  const item = raw && typeof raw === 'object' ? raw : {}
  const effectiveWeights = {}
  if (item.effectiveWeights && typeof item.effectiveWeights === 'object') {
    Object.entries(item.effectiveWeights).forEach(([key, value]) => {
      const n = toScore(value)
      if (n !== null) effectiveWeights[key] = n
    })
  }
  return {
    overallScore: toScore(item.overallScore),
    coverage: toScore(item.coverage),
    processWeight: toScore(item.processWeight),
    status: item.status || 'insufficient',
    summaryText: item.summaryText || '',
    reason: item.reason || '',
    effectiveWeights
  }
}

export const normalizeArchive = raw => {
  const data = raw && typeof raw === 'object' ? raw : {}
  const dims = Array.isArray(data.dimensions) ? data.dimensions.map(normalizeDimension) : []
  const byKey = new Map(dims.filter(d => d.key).map(d => [d.key, d]))
  const ordered = DIMENSION_KEYS.map(key => byKey.get(key)).filter(Boolean)
  const rest = dims.filter(d => !DIMENSION_KEYS.includes(d.key))
  return {
    courseCode: data.courseCode === undefined || data.courseCode === null ? '' : String(data.courseCode),
    asOf: data.asOf || '',
    windowDays: Number.isFinite(Number(data.windowDays)) ? Number(data.windowDays) : 30,
    formulaVersion: data.formulaVersion || '',
    role: data.role && typeof data.role === 'object' ? { ...data.role } : null,
    summary: normalizeSummary(data.summary),
    dimensions: [...ordered, ...rest],
    achievements: Array.isArray(data.achievements) ? data.achievements.filter(Boolean) : [],
    timeline: Array.isArray(data.timeline) ? data.timeline.filter(Boolean) : [],
    growthHistory: Array.isArray(data.growthHistory) ? data.growthHistory.filter(Boolean) : [],
    competencyHistory: Array.isArray(data.competencyHistory) ? data.competencyHistory.filter(Boolean) : [],
    sourceStatus: Array.isArray(data.sourceStatus) ? data.sourceStatus.filter(Boolean) : []
  }
}

export const availableRadarDimensions = dimensions =>
  (Array.isArray(dimensions) ? dimensions : []).filter(d => d && typeof d.score === 'number' && Number.isFinite(d.score))

export const buildRadarOption = dimensions => {
  const available = availableRadarDimensions(dimensions)
  if (available.length < 3) return null
  return {
    tooltip: { trigger: 'item' },
    radar: {
      indicator: available.map(d => ({ name: d.label, max: 100 })),
      radius: '62%',
      splitNumber: 4,
      axisName: { color: '#f5dfb8' },
      splitLine: { lineStyle: { color: 'rgba(232,184,91,.22)' } },
      splitArea: { areaStyle: { color: ['rgba(255,255,255,.02)', 'rgba(232,184,91,.04)'] } },
      axisLine: { lineStyle: { color: 'rgba(232,184,91,.25)' } }
    },
    series: [{
      type: 'radar',
      data: [{
        name: '成长四维',
        value: available.map(d => d.score),
        areaStyle: { color: 'rgba(232,184,91,.22)' },
        lineStyle: { color: '#e8b85b' },
        itemStyle: { color: '#ffda85' }
      }]
    }]
  }
}

export const summarizeSources = sourceStatus =>
  (Array.isArray(sourceStatus) ? sourceStatus : []).map(item => ({
    source: item.source || '',
    label: sourceLabel(item.source),
    status: item.status || 'unavailable',
    statusText: dimensionStatusText(item.status),
    message: item.message || '',
    updatedAt: item.updatedAt || ''
  }))
