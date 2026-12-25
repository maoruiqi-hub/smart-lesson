import { getStudentWrongQuestions } from '../../api'
import { getStudentId } from '../../utils/authContext'
import { practiceErrors, unwrap } from './api'

// Formal quizzes and tower/drill events have independent identifiers and availability.
export async function mistakeHistory(courseCode) {
  const [formal, practice] = await Promise.allSettled([
    Promise.resolve().then(() => unwrap(getStudentWrongQuestions(getStudentId(), { courseCode }))),
    practiceErrors(courseCode),
  ])
  const quiz = formal.value?.wrongList
  const rows = new Map()
  for (const row of [
    ...(Array.isArray(quiz) ? quiz : []),
    ...(Array.isArray(practice.value) ? practice.value : []),
  ]) {
    const source = !row.sourceType
      ? '正式测验'
      : ['study_drill', 'tower_drill'].includes(row.sourceType)
      ? '专项练习'
      : '塔内挑战'
    const key = JSON.stringify([row.questionId, row.sourceType || 'quiz', row.eventId || row.submissionId])
    rows.set(key, { ...row, key, source })
  }
  return {
    partial: !Array.isArray(quiz) || !Array.isArray(practice.value),
    rows: [...rows.values()].sort((a, b) => String(b.createTime).localeCompare(String(a.createTime))),
  }
}

export function clipFor(resources, kpId) {
  if (kpId == null) return
  for (const video of resources || []) {
    if (!video.canOpen || video.media !== 'video') continue
    const segment = video.segments?.find(
      (s) =>
        s.kpId === String(kpId) &&
        Number.isFinite(s.startSec) &&
        Number.isFinite(s.endSec) &&
        s.startSec >= 0 &&
        s.endSec > s.startSec &&
        (!video.durationSec || s.endSec <= video.durationSec)
    )
    // Pin this exact segment even if several slices of a lesson reference the same point.
    if (segment) return { video: { ...video, segments: [segment] }, segment }
  }
}

// A perfect review pauses suggestions for a week. A subsequent mistake immediately reopens the topic.
const week = 7 * 24 * 60 * 60 * 1000
function recentlyReviewed(point, attempts, mistakes, now) {
  const latest = attempts?.find((row) => String(row.kpId) === point.kpId)
  if (!latest || latest.correctCount !== 3) return false
  const finish = Date.parse(latest.finishedAt)
  return finish <= now && now - finish < week && mistakes.every((row) => Date.parse(row.createTime) <= finish)
}

export function recommendations(data, errors = [], now = Date.now()) {
  const history = new Map(),
    requirements = new Map()
  const nodes = data?.nodes || []
  const known = new Set(nodes.filter((p) => p.state === 'mastered').map((p) => p.kpId))
  for (const row of errors) {
    const id = String(row.knowledgePointId)
    if (!history.has(id)) history.set(id, [])
    history.get(id).push(row)
  }
  for (const e of data?.edges || []) {
    if (e.type !== 'prerequisite') continue
    if (!requirements.has(e.to)) requirements.set(e.to, [])
    requirements.get(e.to).push(e.from)
  }
  return nodes
    .filter(
      (p) => !known.has(p.kpId) && !recentlyReviewed(p, data.recentDrills, history.get(p.kpId) || [], now)
    )
    .map((point) => {
      const id = point.kpId
      const mistakes = history.get(id) || []
      const prereqs = requirements.get(id) || []
      const missing = prereqs.filter((k) => !known.has(k))
      const count = mistakes.length
      const reason = count
        ? '你在这里答错过 ' + count + ' 次，建议先回顾易错步骤。'
        : point.state === 'weak'
        ? '掌握度为 ' + point.mastery + '%，建议先巩固这个薄弱点。'
        : point.state === 'learning'
        ? '掌握度为 ' + point.mastery + '%，可以接着上次的进度练习。'
        : missing.length
        ? '可以先在图谱中查看相关的先修知识。'
        : prereqs.length
        ? '你已掌握相关先修知识，可以试学这一步。'
        : '还没有评估记录，可以从这个基础知识点试学。'
      const priority = count
        ? 4
        : point.state === 'weak'
        ? 3
        : point.state === 'learning'
        ? 2
        : missing.length
        ? 0
        : 1
      return { point, reason, priority, count, mistake: mistakes[0], clip: clipFor(data.resources, id) }
    })
    .sort(
      (a, b) =>
        b.priority - a.priority || b.count - a.count || (a.point.mastery ?? 101) - (b.point.mastery ?? 101)
    )
}
