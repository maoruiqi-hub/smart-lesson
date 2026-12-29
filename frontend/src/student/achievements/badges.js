import api from '../../api'

export const stamps = {
  first: 7, perfect: 9, three: 5, elite: 15, summit: 14, hard: 7, practice: 5, habit: 10,
  study: 3, task: 2, road: 1, veteran: 6, hunter: 15, scholar: 3, quill: 4, devotion: 8, explore: 11, atlas: 1,
}

export async function loadBadges(student, course) {
  const { data } = await api.get(`/api/students/${encodeURIComponent(student)}/tower-run/v2/achievements`, {
    params: { course_id: course }, timeout: 6000,
  })
  if (data?.code !== 200 || !Array.isArray(data.data)) throw new Error('暂时无法读取成就')
  return data.data
}

const battlePath = /\/tower-run\/v2\/([\w-]+)\/nodes\/[\w-]+\/(turns|event)$/

export function unlockReport({ config, data }) {
  const runId = battlePath.exec(config?.url)?.[1]
  const reportId = data?.data?.evaluationId
  return runId && reportId ? { from: 'report', runId, reportId } : {}
}

export function changesProgress({ config, data }) {
  if (config?.method !== 'post' || data?.code !== 200) return false
  const path = config.url || ''
  const result = data.data
  if (battlePath.test(path)) {
    return result?.phase === 'settled' && !result.review && result.outcome !== 'failed'
  }
  if (path.endsWith('/student/study/events/batch')) return !!result?.completed?.length
  if (/\/student\/bounties\/contests\/[^/]+\/register$/.test(path)) return true
  return /\/(student\/drills|tasks)\/[^/]+\/submit$/.test(path)
}
