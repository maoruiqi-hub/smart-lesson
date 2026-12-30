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
// Older servers and interrupted aggregates can omit entire collections. Check
// required identifiers before rendering links and keep optional sections usable.
const list = (value) => (Array.isArray(value) ? value.filter((row) => row != null) : [])
const ids = (value) => list(value).map(String)
function requireRows(value, key) {
  if (!Array.isArray(value) || value.some((row) => key && (row?.[key] == null || row[key] === '')))
    throw new Error('课程资料暂时不完整，请稍后重新加载。')
  return list(value)
}
function taskRow(task) {
  return { ...task, taskNo: String(task.taskNo), records: list(task.records), kpIds: ids(task.kpIds) }
}
export function readMap(data) {
  const nodes = requireRows(data?.nodes, 'kpId').map((node) => ({
    ...node,
    kpId: String(node.kpId),
    name: String(node.name || '未命名知识点'),
    state: Object.hasOwn(states, node.state) ? node.state : 'unknown',
  }))
  const edges = list(data.edges).map((edge) => ({
    ...edge,
    from: String(edge.from),
    to: String(edge.to),
  }))
  return { nodes, edges }
}
export const abilityAdvice = (courseCode, abilityId, signal) => unwrap(api.get(url + '/study/ability-advice', {
  params: { courseCode, abilityId }, signal, timeout: 20000,
}))
export const saveGoal = body => unwrap(api.put(url + '/study/goal',body,{timeout:25000}))

export async function snapshot(courseCode) {
  const data = await unwrap(api.get(url + '/study', { params: { courseCode } }))
  if (data?.courseCode != null && String(data.courseCode) !== String(courseCode))
    throw new Error('课程已经切换，请回营地重新选择。')
  const unavailable = list(data?.unavailable)
  const collection = (field, key) => {
    if (Array.isArray(data?.[field])) return requireRows(data[field], key)
    if (!unavailable.includes(field)) unavailable.push(field)
    return []
  }
  const map = unavailable.includes('graph') ? { nodes: [], edges: [] } : readMap(data)
  return {
    ...data,
    ...map,
    unavailable,
    tasks: collection('tasks', 'taskNo').map(taskRow),
    resources: collection('resources', 'id').map((item) => ({
      ...item,
      id: String(item.id),
      kpIds: ids(item.kpIds),
      segments: list(item.segments).map(seg => ({...seg, kpId: String(seg.kpId ?? '')})),
    })),
    behavior: list(data.behavior),
  }
}
export async function taskList(courseCode) {
  const tasks = await unwrap(api.get(url + '/study/tasks', { params: { courseCode } }))
  return requireRows(tasks, 'taskNo').map(taskRow)
}
export function attachmentLink(path) {
  if (typeof path !== 'string' || !/^HomeworkUpload\/[^/\\]+$/.test(path)) return ''
  const file = path.slice('HomeworkUpload/'.length)
  return file === '.' || file === '..' ? '' : '/practical-training/HomeworkUpload/' + encodeURIComponent(file)
}
export function attachmentName(path) {
  return attachmentLink(path) ? path.split('/').pop().replace(/^[\da-f-]{36}_/i, '') : ''
}
export async function taskDetail(no) {
  const task = await unwrap(api.get(url + '/study/tasks/' + part(no)))
  return taskRow(requireRows([task], 'taskNo')[0])
}
export const quizPaper = (no) => unwrap(api.get(url + '/study/tasks/' + part(no) + '/questions'))
export const practiceErrors = async (courseCode) =>
  requireRows(await unwrap(api.get(url + '/study/mistakes', { params: { courseCode } })))
export const startDrill = (body) => unwrap(api.post(url + '/drills', body))
export const submitDrill = (id, body) => unwrap(api.post(url + '/drills/' + part(id) + '/submit', body))
export const recent = async (params) => requireRows(await unwrap(api.get(url + '/drills/recent', { params })))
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
export const draftKey = (no, kind = 'work', course = getCourseId()) =>
  JSON.stringify(['study', getStudentId(), String(course || ''), kind, String(no)])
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
  const alreadySaved = previous && await receipt(previous.id)
  if (alreadySaved) {
    if (previous.body !== body) {
      sessionStorage.removeItem(key)
      throw new Error('上次提交已成功，当前修改仍在草稿中。确认需要再交后请重新提交。')
    }
    sessionStorage.removeItem(key)
    return alreadySaved
  }
  const id = previous?.body === body ? previous.id : uid()
  sessionStorage.setItem(key, JSON.stringify({ id, body }))
  fd.set('submissionKey', id)
  let submittedId
  try {
    submittedId = await unwrap(submitTask(fd))
  } catch (e) {
    if (typeof e.code === 'number') throw e
    submittedId = await receipt(id).catch(() => null)
    if (!submittedId) throw e
  }
  if (student === getStudentId()) sessionStorage.removeItem(key)
  return submittedId
}

const sources = ['progress', 'grades', 'ability-radar', 'home', 'map', 'graph', 'tasks', 'resources', 'report', 'mistakes']
export function context(route, extra = {}) {
  const q = route.query || {}
  const courseId = route.params?.code || route.params?.courseCode || getCourseId(route)
  const out = { courseId, kpId: q.kpId, recId: q.recId, from: sources.includes(q.from) ? q.from : 'graph' }
  if (q.reportId) out.reportId = q.reportId
  if (typeof q.filter === 'string' && Object.hasOwn(states, q.filter)) out.filter = q.filter
  if (out.from === 'ability-radar' && typeof q.abilityId === 'string') {
    out.abilityId = q.abilityId
    if (typeof q.radarKpId === 'string') out.radarKpId = q.radarKpId
  }
  if (out.from === 'grades' && typeof q.gradeTaskNo === 'string') out.gradeTaskNo = q.gradeTaskNo
  if (['todo','all','pending','returned','submitted','graded','completed'].includes(q.state)) out.state=q.state
  if (q.runId && (q.nodeId || q.reportId)) Object.assign(out, { runId: q.runId, nodeId: q.nodeId })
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
export function taskLink(route, taskNo, state = route.query?.state) {
  const query = context(route, { state })
  if (route.name === 'TaskList' && !sources.includes(route.query?.from)) query.from = 'tasks'
  return { name: 'TaskDetail', params: { taskNo }, query }
}
export function materialLink(route, item, kpId, resume = false, taskNo) {
  const seg = item.segments?.find((x) => x.kpId === kpId)
  const seek = resume ? item.lastSec : seg?.startSec
  const query = context(route, {
    kpId: kpId || (item.kpIds?.length === 1 ? item.kpIds[0] : undefined),
    taskNo: taskNo != null ? String(taskNo) : undefined,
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

export const bounties = courseCode => unwrap(api.get(url + '/bounties', {params:{courseCode}}))
export const claimBounty = body => unwrap(api.post(url + '/bounties', body))
export const resumeBounty = (courseCode,id) => unwrap(api.get(url + '/bounties/' + part(id), {params:{courseCode}}))

export const registerContest = (courseCode, contestId) =>
  unwrap(api.post(url + '/bounties/contests/' + part(contestId) + '/register', null, { params: { courseCode } }))
export const growth = courseCode => unwrap(api.get(url + '/study/growth', {params:{courseCode}}))
