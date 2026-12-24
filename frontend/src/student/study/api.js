import api, { submitTask } from '../../api'
import { getCourseId, getStudentId } from '../../utils/authContext'

const url = '/api/student'
const part = encodeURIComponent
export async function unwrap(request) {
  try {
    const res = await request
    if (res.data?.code !== 200)
      throw Object.assign(new Error(res.data?.msg || '请求未成功'), { code: res.data?.code })
    return res.data.data
  } catch (e) {
    if (e.response?.data?.msg)
      throw Object.assign(new Error(e.response.data.msg), { code: e.response.status })
    throw e
  }
}
export const snapshot = (courseCode) => unwrap(api.get(url + '/study', { params: { courseCode } }))
export const taskList = (courseCode) => unwrap(api.get(url + '/study/tasks', { params: { courseCode } }))
export const taskDetail = (no) => unwrap(api.get(url + '/study/tasks/' + part(no)))
export const quizPaper = (no) => unwrap(api.get(url + '/study/tasks/' + part(no) + '/questions'))
export const practiceErrors = (courseCode) =>
  unwrap(api.get(url + '/study/mistakes', { params: { courseCode } }))
export const startDrill = (body) => unwrap(api.post(url + '/drills', body))
export const submitDrill = (id, body) => unwrap(api.post(url + '/drills/' + part(id) + '/submit', body))
export const recent = (params) => unwrap(api.get(url + '/drills/recent', { params }))
export const logBatch = (body) => unwrap(api.post(url + '/study/events/batch', body, { timeout: 8000 }))
export const latestRun = (course) =>
  unwrap(
    api.get('/api/students/' + part(getStudentId()) + '/tower-run/latest', {
      params: { course_id: course },
      timeout: 3500,
    })
  )
export const uid = () =>
  globalThis.crypto?.randomUUID?.() ||
  Array.from(globalThis.crypto.getRandomValues(new Uint32Array(4))).join('-')
export const draftKey = (no, kind = 'work') => JSON.stringify(['study', getStudentId(), kind, String(no)])
export const stored = (key) => {
  try {
    return JSON.parse(sessionStorage.getItem(key) || 'null')
  } catch {
    return null
  }
}

// A transport retry uses the original key. Only a confirmed outcome may clear the saved draft.
export async function sendWork(fd) {
  const no = fd.get('taskNo'),
    key = draftKey(no, 'pending'),
    student = getStudentId()
  const file = fd.get('file')
  const body = JSON.stringify([fd.get('content'), file?.name, file?.size, file?.lastModified])
  const previous = stored(key)
  const receipt = (submissionKey) =>
    unwrap(api.get(url + '/study/tasks/' + part(no) + '/receipt', { params: { submissionKey } }))
  if (previous && (await receipt(previous.id))) {
    if (previous.body !== body) {
      sessionStorage.removeItem(key)
      throw new Error('上次提交已成功，当前修改仍在草稿中。确认需要再交后请重新提交。')
    }
    sessionStorage.removeItem(key)
    return
  }
  const id = previous?.body === body ? previous.id : uid()
  sessionStorage.setItem(key, JSON.stringify({ id, body }))
  fd.set('submissionKey', id)
  try {
    await unwrap(submitTask(fd))
  } catch (e) {
    if (typeof e.code === 'number' || !(await receipt(id).catch(() => null))) throw e
  }
  if (student === getStudentId()) sessionStorage.removeItem(key)
}

const sources = ['home', 'map', 'graph', 'tasks', 'resources', 'report', 'mistakes']
export function context(route, extra = {}) {
  const q = route.query || {}
  const courseId = route.params?.code || route.params?.courseCode || getCourseId(route)
  const out = { courseId, kpId: q.kpId, recId: q.recId, from: sources.includes(q.from) ? q.from : 'graph' }
  if (q.reportId) out.reportId = q.reportId
  if (q.runId && q.nodeId) Object.assign(out, { runId: q.runId, nodeId: q.nodeId })
  return Object.fromEntries(
    Object.entries({ ...out, ...extra }).filter(([, v]) => typeof v === 'string' && v.length > 0)
  )
}
export const graphLink = (route, kpId) => ({
  name: 'KnowledgeGraph',
  params: { code: context(route).courseId },
  query: context(route, { kpId }),
})
export const pointLink = (route, kpId, practice = false) => ({
  name: 'KnowledgePointDetail',
  params: { knowledgePointId: kpId },
  query: context(route, { kpId, mode: practice ? 'drill' : undefined }),
})
export const taskLink = (route, taskNo) => ({
  name: 'TaskDetail',
  params: { taskNo },
  query: context(route, { from: 'tasks' }),
})
export function materialLink(route, item, kpId, resume = false) {
  const seg = item.segments?.find((x) => x.kpId === kpId)
  const seek = resume ? item.lastSec : seg?.startSec
  const query = context(route, {
    kpId: kpId || (item.kpIds?.length === 1 ? item.kpIds[0] : undefined),
    startSec: seek != null ? String(seek) : undefined,
    endSec: !resume && seg ? String(seg.endSec) : undefined,
  })
  return item.kind === 'lesson'
    ? { name: 'LessonDetail', params: { lessonNo: item.id }, query }
    : { name: 'CourseResourcePreview', params: { resourceId: item.id }, query }
}
export const backToRun = (route, receipt) => ({
  name: 'TowerMap',
  query: context(route, {
    courseId: receipt.courseCode,
    kpId: receipt.kpId,
    runId: receipt.runId,
    nodeId: receipt.nodeId,
    attemptId: receipt.attemptId,
    from: 'graph',
  }),
})
export const typeName = (type) =>
  ({ quiz: '在线测验', reading: '资料阅读', video: '视频学习', other: '其他作业' }[type] || type)
export const labels = {
  graded: '已批改',
  returned: '已退回',
  submitted: '待批改',
  pending: '待完成',
  completed: '已完成',
  superseded: '已覆盖',
}
export const states = { mastered: '✓ 已掌握', learning: '◐ 学习中', weak: '! 薄弱点', unknown: '○ 未评估' }
export const done = (task) => ['graded', 'submitted', 'completed'].includes(task.state)
export const reason = (task) => {
  if (task.status === 'closed') return done(task) ? '已关闭' : '已错过'
  if (task.overdue && !task.allowLate) return '已截止，不允许迟交'
  if (!task.automatic && task.attempts >= task.maxAttempts) return '已达提交次数上限'
  if (task.automatic && !task.material) return '待关联学习材料'
  if (task.overdue) return '已逾期，可补交'
  return ''
}
