import api from '../../api'
import { clearIdentity, clearStudentDrafts } from '../../utils/authContext'
export { chooseTowerNodeOption, getTowerNodeOptions, generateTowerRun } from '../../api'

export function latestRun(studentNo, courseId) {
  return api.get('/api/students/' + encodeURIComponent(studentNo) + '/tower-run/latest',
    { params: { course_id: courseId } })
}

export async function logout(router) {
  const { data } = await api.post('/api/session/logout')
  if (data.code !== 200) throw new Error('退出失败')
  clearStudentDrafts()
  clearIdentity()
  await router.replace('/login')
}

const base = student => '/api/students/' + encodeURIComponent(student) + '/tower-run/v2'
export const previewRoute = (student, course, kpId) =>
  api.get(base(student) + '/preview', { params: { course_id: course, ...(kpId ? { kpId } : {}) } })
export const startRoute = (student, courseCode, focusKpId) =>
  api.post(base(student) + '/runs', { courseCode, focusKpId })
export const visitRoom = (student, course, run, node) =>
  api.post(base(student) + '/' + encodeURIComponent(run) + '/nodes/' + encodeURIComponent(node) + '/visit',
    null, { params: { course_id: course } })

export function askTutor(student,run,body) {
  const path = [run.runId,'nodes',run.battle.nodeId,'tutor'].map(encodeURIComponent).join('/')
  return api.post(base(student)+'/'+path,body,{params:{course_id:run.courseCode},timeout:22000})
}

export async function battleAction(student, run, op, action) {
  const url = [encodeURIComponent(run.runId), 'nodes', encodeURIComponent(action.nodeId), op].join('/')
  try {
    return await api.post(base(student) + '/' + url, action, { params: { course_id: run.courseCode } })
  } catch (error) {
    // A lost acknowledgement may hide a successful commit. Read before offering another write.
    if (!error.response || error.response.status >= 500) {
      const current = await latestRun(student, run.courseCode).catch(() => null)
      if (current?.data.code === 200) {
        const saved = current.data.data
        error.progressChanged = saved?.runId !== run.runId || saved?.battle?.revision !== action.revision
      }
    }
    throw error
  }
}

export const newActionId = () => Array.from(crypto.getRandomValues(new Uint8Array(16)),
  value => value.toString(16).padStart(2,'0')).join('')

export function battleReport(student, run, evaluationId, signal) {
  const path = [run.runId, 'attempts', evaluationId, 'report'].map(encodeURIComponent).join('/')
  return api.get(base(student) + '/' + path, {
    params: { course_id: run.courseCode }, timeout: 8000, signal
  })
}

export function battleHistory(student, course, page = 1) {
  return api.get(base(student) + '/history', { params: { course_id: course, page }, timeout: 8000 })
}
export function archiveLegacy(student,run) {
  return api.post(`${base(student)}/${encodeURIComponent(run.runId)}/archive`,null,{params:{course_id:run.courseCode}})
}
