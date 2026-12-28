export function timeLabel(sec) {
  const seconds = Math.floor(Math.max(0, Number(sec) || 0))
  return [Math.floor(seconds / 60), seconds % 60].map((x) => String(x).padStart(2, '0')).join(':')
}
export function dateLabel(value) {
  if (!value) return ''
  const d = new Date(value)
  if (!Number.isFinite(d.getTime())) return '时间待确认'
  return d.toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  })
}
export function progress(seconds, total) {
  if (!(total > 0)) return 0
  // Display both the time and its percentage at whole-second precision.
  // The server still checks the unrounded, deduplicated spans for task completion.
  const watched = Math.max(0, Number(seconds) || 0)
  if (total - watched < 0.5) return 100
  return Math.min(99, Math.floor((watched * 100) / total))
}
export function dueSoon(task, now) {
  const left = Date.parse(task.deadline) - now
  return (
    task.status === 'published' &&
    ['pending', 'returned'].includes(task.state) &&
    (task.canSubmit || (task.automatic && task.material)) &&
    left > 0 &&
    left <= 48 * 3600000
  )
}
export function taskIcon(t) {
  if (t.isQuiz || t.taskType === 'quiz') return 'task'
  if (t.automatic) return t.videoRatio ? 'play' : 'book'
  return 'pen'
}
export function segmentText(seg) {
  return seg ? timeLabel(seg.startSec) + ' – ' + timeLabel(seg.endSec) : ''
}

// Group only explicitly identical media. A formal task must open its own bound source.
export function materialGroups(items, tasks = [], pointId) {
  const bound = new Set(tasks.filter(t => t.material && t.state !== 'completed')
    .map(t => `${t.material.kind}:${t.material.id}`))
  const groups = new Map()
  for (const row of items) {
    // Different time ranges in the same video are distinct destinations on the map.
    const clip = pointId && row.segments?.find(segment => segment.kpId === pointId)
    const key = row.contentKey
      ? JSON.stringify([row.media, row.contentKey, clip?.startSec, clip?.endSec])
      : `${row.kind}:${row.id}`
    if (!groups.has(key)) groups.set(key, [])
    groups.get(key).push(row)
  }
  const preference = row => (row.canOpen ? 4 : 0) + (bound.has(`${row.kind}:${row.id}`) ? 2 : 0) + (row.lastAt ? 1 : 0)
  return [...groups.values()].map(sources => {
    const primary = sources.reduce((a,b) => preference(b) > preference(a) ? b : a)
    return { ...primary, sources }
  })
}

export function coverageHint(ratio, duration, unique) {
  if (!(duration > 0) || !(ratio > 0 && ratio <= 1)) return '视频时长待确认，暂时无法自动完成'
  const remaining = Math.ceil(Math.max(0, duration * ratio - Math.max(0, Number(unique) || 0)) - 1e-6)
  return remaining > 0 ? `看完 ${Math.round(ratio * 100)}% 自动完成，还差 ${remaining} 秒` : '已看够要求时长，等待确认完成记录'
}

// 聚合接口先返回上传文件，再返回按课程顺序排列的课时。
export function resourceDirectory(resources, nodes) {
  const points = new Map(nodes.map(n => [n.kpId, n]))
  const chapters = new Map()
  const lessons = new Map()
  function chapterFor(row) {
    const inferred = row.kpIds.map(k => points.get(k)?.chapter).filter(Boolean)
    const title = row.chapter?.trim() || (new Set(inferred).size === 1 && inferred[0]) || '未分章'
    if (!chapters.has(title)) chapters.set(title, { title, units: [], other: [] })
    return chapters.get(title)
  }
  for (const row of resources) {
    if (row.kind !== 'lesson') continue
    const unit = { id: row.id, title: row.title, rows: [row] }
    lessons.set(row.id, unit)
    chapterFor(row).units.push(unit)
  }
  for (const row of resources) {
    if (row.kind === 'lesson') continue
    const ids = row.kpIds.map(k => String(points.get(k)?.lessonNo ?? '').trim())
    const unit = ids[0] && ids.every(id => id === ids[0]) && lessons.get(ids[0])
    if (unit) unit.rows.push(row)
    else chapterFor(row).other.push(row)
  }
  return [...chapters.values()].map(({ title, units, other }, index) => {
    if (other.length) units.push({ id: '', title: '其他资料', rows: other })
    return {
      title, key: 'c' + index,
      units: units.map((unit, i) => ({ ...unit, key: 'c' + index + 'u' + i, rows: materialGroups(unit.rows) }))
    }
  })
}
