// 纯函数模型：null 表示未知/未评估，任何地方都不能把它当作 0 分或 0 百分比。

export const round1 = value => Math.round((Number(value) + Number.EPSILON) * 10) / 10

export const clampPct = value => {
  if (value === null || value === undefined || value === '') return null
  const n = Number(value)
  if (!Number.isFinite(n)) return null
  return Math.max(0, Math.min(100, round1(n)))
}

export const masteryState = mastery => {
  if (mastery === null || mastery === undefined || mastery === '') return 'unknown'
  const n = Number(mastery)
  if (!Number.isFinite(n)) return 'unknown'
  if (n < 60) return 'weak'
  if (n < 85) return 'learning'
  return 'mastered'
}

export const masteryStateLabel = state => ({
  unknown: '未评估',
  weak: '薄弱',
  learning: '学习中',
  mastered: '已掌握'
}[state] || '未评估')

export const formatMastery = mastery => {
  if (mastery === null || mastery === undefined || mastery === '') return '未评估'
  const n = Number(mastery)
  return Number.isFinite(n) ? `${round1(n)}%` : '未评估'
}

export const normalizeTrend = raw => {
  if (!Array.isArray(raw)) return []
  return raw.map((item, index) => {
    const score = item?.score === undefined ? null : item.score
    const maxScore = item?.maxScore ?? item?.max_score ?? null
    let pct = item?.scorePct ?? item?.score_pct ?? null
    if (pct === null || pct === undefined || pct === '') {
      if (score !== null && maxScore !== null && Number(maxScore) > 0) {
        pct = round1((Number(score) * 100) / Number(maxScore))
      } else {
        pct = null
      }
    }
    return {
      ...item,
      key: `${item?.taskNo ?? index}-${item?.submissionId ?? index}-${item?.attemptNo ?? ''}`,
      taskNo: item?.taskNo === undefined || item?.taskNo === null ? '' : String(item.taskNo),
      taskName: item?.taskName || `任务 ${item?.taskNo ?? ''}`.trim(),
      score,
      maxScore,
      scorePct: clampPct(pct),
      gradedAt: item?.gradedAt || '',
      feedback: item?.feedback || '',
      kpIds: Array.isArray(item?.kpIds) ? item.kpIds.map(String) : []
    }
  })
}

export const buildRecentLossPoint = raw => {
  const points = normalizeTrend(raw).filter(point => point.scorePct !== null)
  if (!points.length) return null
  const gradedTime = point => {
    const time = Date.parse(point.gradedAt)
    return Number.isNaN(time) ? -Infinity : time
  }
  return [...points].sort((a, b) => {
    const timeA = gradedTime(a)
    const timeB = gradedTime(b)
    if (timeA !== timeB) return timeB - timeA
    if (a.scorePct !== b.scorePct) return a.scorePct - b.scorePct
    return a.taskNo.localeCompare(b.taskNo)
  })[0]
}

export const buildTrendSeries = raw => {
  const points = normalizeTrend(raw).slice(-7)
  const withPct = points.filter(p => p.scorePct !== null)
  const first = withPct[0]
  const last = withPct[withPct.length - 1]
  return {
    points,
    validCount: withPct.length,
    // 单点或没有百分比时不伪造趋势线
    hasLine: withPct.length >= 2,
    delta: withPct.length >= 2 ? round1(last.scorePct - first.scorePct) : null
  }
}

export const buildProgressView = progress => {
  const total = Number(progress?.total) || 0
  const mastered = Number(progress?.mastered) || 0
  const evidenced = Number(progress?.evidenced) || 0
  const unknown = Math.max(0, total - evidenced)
  return {
    mastered,
    total,
    evidenced,
    unknown,
    masteryPct: total > 0 ? round1((mastered * 100) / total) : null,
    evidencePct: total > 0 ? round1((evidenced * 100) / total) : null,
    mainlineCleared: progress?.mainlineCleared ?? null,
    mainlineTotal: progress?.mainlineTotal ?? null,
    statusCounts: progress?.statusCounts || {}
  }
}

export const buildTaskCountsView = counts => {
  const total = Number(counts?.total) || 0
  const done = Number(counts?.done) || 0
  const pending = Number(counts?.pending) || 0
  const awaitingReview = Number(counts?.awaitingReview) || 0
  const returned = Number(counts?.returned) || 0
  const overdue = Number(counts?.overdue) || 0
  return {
    total,
    done,
    pending,
    awaitingReview,
    returned,
    overdue,
    subtitle: `已完成 ${done}/${total} · 待交 ${pending} · 待批改 ${awaitingReview} · 退回 ${returned} · 逾期 ${overdue}`
  }
}

export const parseDeadline = deadline => {
  if (!deadline) return null
  const t = Date.parse(deadline)
  return Number.isNaN(t) ? null : t
}

export const sortUrgentTasks = tasks => [...(Array.isArray(tasks) ? tasks : [])]
  .map(task => ({
    ...task,
    taskNo: task?.taskNo === undefined || task?.taskNo === null ? '' : String(task.taskNo),
    kpIds: Array.isArray(task?.kpIds) ? task.kpIds.map(String) : [],
    deadlineLabel: formatDeadline(task?.deadline)
  }))
  .sort((a, b) => {
    const ta = parseDeadline(a.deadline)
    const tb = parseDeadline(b.deadline)
    if (ta === null && tb === null) return a.taskNo.localeCompare(b.taskNo)
    if (ta === null) return 1
    if (tb === null) return -1
    if (ta !== tb) return ta - tb
    return a.taskNo.localeCompare(b.taskNo)
  })

export const formatDeadline = deadline => {
  if (!deadline) return '未设置截止'
  const d = new Date(deadline)
  if (Number.isNaN(d.getTime())) return String(deadline)
  const pad = n => String(n).padStart(2, '0')
  return `${d.getMonth() + 1}月${d.getDate()}日 ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

const cnNum = value => {
  const n = Number(value)
  if (!Number.isFinite(n)) return ''
  const map = ['零', '一', '两', '三', '四', '五', '六', '七', '八', '九', '十']
  return n >= 0 && n <= 10 ? map[n] : String(n)
}

export const recentChangeText = change => {
  if (!change) return ''
  const head = change.correctCount !== null && change.correctCount !== undefined
    && change.total !== null && change.total !== undefined
    ? `新答了${cnNum(change.total)}题，正确${cnNum(change.correctCount)}题，`
    : '最近一次练习，'
  const before = change.masteryBefore
  const after = change.masteryAfter
  const hasBefore = before !== null && before !== undefined
  const hasAfter = after !== null && after !== undefined
  if (hasBefore && hasAfter && Number(before) === Number(after)) {
    return `${head}掌握度保持 ${after}（本次无变化）`
  }
  if (hasBefore && hasAfter) {
    return `${head}掌握度从 ${before} 变为 ${after}`
  }
  if (hasAfter) return `${head}当前掌握度为 ${after}`
  if (hasBefore) return `${head}掌握度为 ${before}`
  return `${head}掌握度暂未更新`
}

export const sourceLabel = (source, modelStatus) => {
  if (source === 'llm') return 'AI 分析'
  if (source === 'fallback') return '规则建议（非 AI）'
  if (source === 'rule') {
    if (modelStatus === 'pending') return '规则建议（AI 生成中）'
    return '规则建议'
  }
  return '规则建议'
}

export const describeEvidence = (id, context = {}) => {
  const raw = id === null || id === undefined ? '' : String(id).trim()
  if (!raw) return ''
  const focus = context?.focus || {}
  const steps = Array.isArray(focus.steps) ? focus.steps : []
  const kpDescription = kpId => `知识点 ${focus.kpName || kpId} 的掌握度记录`
  const resourceDescription = resourceId => {
    const step = steps.find(item => String(item?.id ?? '') === String(resourceId) && item?.title)
    return step ? `学习资源 · ${step.title}` : '学习资源'
  }

  if (raw.startsWith('grade:kp:')) {
    const kpId = raw.slice('grade:kp:'.length)
    return `知识点 ${focus.kpName || kpId} 的成绩评估记录`
  }
  if (raw.startsWith('grade:')) {
    const submissionId = raw.slice('grade:'.length)
    const point = normalizeTrend(context?.trend).find(item =>
      submissionId !== ''
      && item.submissionId !== null
      && item.submissionId !== undefined
      && String(item.submissionId) === submissionId
    )
    if (!point) return `成绩记录（提交 ${submissionId}）`
    const parts = []
    if (point.score !== null && point.maxScore !== null) parts.push(`${point.score}/${point.maxScore}`)
    parts.push(point.scorePct === null ? '得分率未知' : `得分率 ${point.scorePct}%`)
    return `成绩 · ${point.taskName}（${parts.join('，')}）`
  }
  if (raw.startsWith('task:')) {
    const taskNo = raw.slice('task:'.length)
    const urgent = (Array.isArray(context?.urgentTasks) ? context.urgentTasks : [])
      .find(task => String(task?.taskNo ?? '') === taskNo)
    if (urgent) return `待交任务 · ${urgent.taskName || `任务 ${taskNo}`}`
    const step = steps.find(item =>
      String(item?.taskNo ?? '') === taskNo && String(item?.title ?? '').trim() !== ''
    )
    if (step) return `任务 · ${step.title}`
    return `关联任务 ${taskNo}`
  }
  if (raw.startsWith('video:')) {
    const rest = raw.slice('video:'.length)
    let resourceId = rest
    let startSec = ''
    const idx = rest.lastIndexOf(':')
    if (idx > 0) {
      const suffix = rest.slice(idx + 1)
      if (/^\d+(\.\d+)?$/.test(suffix)) {
        resourceId = rest.slice(0, idx)
        startSec = suffix
      }
    }
    const step = steps.find(item => item?.type === 'resource' && String(item?.id ?? '') === resourceId)
    const title = step?.title || '学习视频'
    return startSec ? `${title} · ${startSec} 秒处` : title
  }
  if (raw.startsWith('mastery:')) {
    return kpDescription(raw.slice('mastery:'.length))
  }
  if (raw.startsWith('resource:')) {
    return resourceDescription(raw.slice('resource:'.length))
  }
  if (raw.startsWith('doc:')) {
    return resourceDescription(raw.slice('doc:'.length))
  }
  if (raw.startsWith('upload:')) {
    return resourceDescription(raw.slice('upload:'.length))
  }
  return '学习依据'
}

export const isAiLabeled = focus => Boolean(focus && focus.source === 'llm')

export const modelStatusText = (modelStatus, source) => {
  if (source === 'llm') return 'AI 分析已完成'
  if (modelStatus === 'mock') return '本次按学习记录推荐，未使用 AI。'
  if (modelStatus === 'disabled' || modelStatus === 'unavailable') return '本次按学习记录推荐，未使用 AI。'
  if (modelStatus === 'failed') return 'AI 暂时不可用，已根据学习记录给出建议。'
  if (modelStatus === 'pending') return 'AI 正在分析，先看看这份建议。'
  return '根据你的近期学习记录推荐。'
}

export const stepTypeLabel = type => ({
  resource: '看资源',
  drill: '做练习',
  map: '回地图',
  task: '交任务',
  graph: '看知识图谱'
}[type] || '去学习')

export const normalizeFocus = focus => {
  if (!focus) return null
  return {
    ...focus,
    kpId: focus.kpId === undefined || focus.kpId === null ? '' : String(focus.kpId),
    kpName: focus.kpName || `知识点 ${focus.kpId ?? ''}`.trim(),
    source: focus.source || 'rule',
    modelStatus: focus.modelStatus || '',
    priority: focus.priority === null || focus.priority === undefined ? null : round1(focus.priority),
    evidenceIds: Array.isArray(focus.evidenceIds) ? focus.evidenceIds.map(String) : [],
    steps: Array.isArray(focus.steps)
      ? focus.steps.map(step => ({
          ...step,
          stepId: String(step.stepId ?? ''),
          type: step.type || 'resource',
          id: step.id === undefined || step.id === null ? '' : String(step.id),
          kpId: step.kpId === undefined || step.kpId === null ? '' : String(step.kpId),
          taskNo: step.taskNo === undefined || step.taskNo === null ? '' : String(step.taskNo)
        }))
      : [],
    alternative: focus.alternative
      ? {
          ...focus.alternative,
          actionId: String(focus.alternative.actionId || 'alt'),
          id: focus.alternative.id === undefined || focus.alternative.id === null ? '' : String(focus.alternative.id),
          kpId: focus.alternative.kpId === undefined || focus.alternative.kpId === null ? '' : String(focus.alternative.kpId),
          taskNo: focus.alternative.taskNo ? String(focus.alternative.taskNo) : ''
        }
      : null,
    sourceLabel: sourceLabel(focus.source || 'rule', focus.modelStatus || '')
  }
}

export const formatSourceStatus = (sourceStatus = []) => {
  if (!Array.isArray(sourceStatus)) return []
  return sourceStatus.map(item => {
    const source = item?.source || ''
    const label = {
      study: '学习记录',
      external: '课程成绩',
      legacy: '平台成绩',
      legacy_fallback: '平台成绩（备用）',
      cache: '上次同步的成绩',
      unavailable: '成绩暂未获取',
      model: 'AI 模型'
    }[source] || source
    let statusText = item?.status || ''
    if (item?.status === 'ok') statusText = '正常'
    else if (item?.status === 'stale') statusText = '显示上次成功数据'
    else if (item?.status === 'fallback') statusText = '暂时无法同步，显示平台成绩'
    else if (item?.status === 'unavailable') statusText = '暂未获取'
    else if (item?.status === 'mock') statusText = '演示建议（非 AI）'
    else if (item?.status === 'disabled') statusText = '未启用'
    else if (item?.status === 'pending') statusText = '生成中'
    else if (item?.status === 'succeeded') statusText = 'AI 分析完成'
    else if (item?.status === 'failed') statusText = '暂时无法连接，按学习记录推荐'
    return { ...item, label, statusText, updatedAtLabel: item?.updatedAt ? String(item.updatedAt) : '' }
  })
}

export const gradesSummary = grades => {
  const results = Array.isArray(grades?.results) ? grades.results : []
  const pending = Array.isArray(grades?.pending) ? grades.pending : []
  return {
    results: results.map(r => ({
      ...r,
      taskNo: String(r.taskNo ?? ''),
      scoreText: r.score === null || r.score === undefined
        ? '待批改'
        : (r.maxScore !== null && r.maxScore !== undefined ? `${r.score}/${r.maxScore}` : `${r.score}`),
      pct: r.scorePct === null || r.scorePct === undefined ? null : clampPct(r.scorePct),
      feedbackText: r.feedback || '暂无评语'
    })),
    pending: pending.map(p => ({ ...p, taskNo: String(p.taskNo ?? '') })),
    kpScores: Array.isArray(grades?.kpScores) ? grades.kpScores : []
  }
}
