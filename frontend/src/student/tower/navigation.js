import { getCourseId, getStudentId, getCurrentUser } from '../../utils/authContext'

const tabs = { home: 'home', ability: 'ability', grades: 'grades', progress: 'progress', profile: 'profile', achievements: 'achievements' }
export const oldPages = new Map([
  ['/dashboard', 'home'], ['/profile', 'ability'], ['/stats', 'grades'],
  ['/learning-analysis', 'grades'], ['/progress', 'progress'], ['/wrong-book', 'mistakes']
])
export const oldRooms = new Map([
  ['start', 'home'], ['rest', 'ability'], ['event', 'grades'], ['progress', 'progress'], ['shop', 'mistakes']
])

export function destination(action, context = {}) {
  const courseId = String(context.courseId || '')
  if (!courseId) return { name: 'CourseList' }
  const query = { courseId }
  for (const k of ['from','recId','runId','nodeId','attemptId']) {
    if (typeof context[k] === 'string' && /^[\w-]+$/.test(context[k])) query[k] = context[k]
  }
  if (!['home','map','graph','tasks','resources','report','mistakes'].includes(query.from)) delete query.from
  if (Object.prototype.hasOwnProperty.call(tabs, action)) {
    if (action === 'achievements') query.panel = 'achievements'
    else if (action !== 'home') query.tab = tabs[action]
    if (action === 'achievements' && query.from === 'report' && query.runId &&
        typeof context.reportId === 'string' && /^[\w-]+$/.test(context.reportId)) query.reportId = context.reportId
    if (action === 'grades' && context.taskNo) query.taskNo = context.taskNo
    return { name: 'DataCenter', query }
  }
  if (action === 'map' || action === 'graph') {
    if (context.kpId) query.kpId = context.kpId
    return action === 'map' ? { name: 'TowerMap', query } :
      { name: 'KnowledgeGraph', params: { code: courseId }, query }
  }
  if (action === 'mistakes' || action === 'tasks') {
    if (action === 'mistakes') query.tab = 'mistakes'
    return { name: 'TaskList', params: { courseCode: courseId }, query }
  }
  if (action === 'resources') return { name: 'CourseResources', params: { code: courseId }, query }
  if (action === 'quiz' && context.taskNo) return { name:'QuizTake', params:{ taskNo: context.taskNo }, query:{ ...query, from:'tasks' } }
  if (action === 'submit' && context.taskNo) return { name:'TaskSubmit', params:{ courseCode:courseId, taskNo:context.taskNo }, query }
  if (action === 'task' && context.taskNo) return { name: 'TaskDetail', params: { taskNo: context.taskNo }, query }
  if (action === 'drill' && context.kpId) return { name: 'KnowledgePointDetail', params: { knowledgePointId: context.kpId }, query: { ...query, mode:'drill' } }
  if (action === 'resource' && context.lessonNo) return { name: 'LessonDetail', params: { lessonNo: context.lessonNo }, query }
  if (action === 'resource' && context.resourceId && !String(context.resourceId).startsWith('lesson-')) {
    return { name: 'CourseResourcePreview', params: { resourceId: context.resourceId }, query }
  }
  return destination('home', { courseId })
}

export function returnToOrigin(context) {
  const courseId = getCourseId()
  if (context.studentNo !== getStudentId() || context.courseId !== courseId) return destination('home', { courseId })
  return destination(context.from, context)
}

export function resolveLink(router, path, role) {
  if (typeof path !== 'string' || !/^\/(?!\/)/.test(path) || path.includes('\\')) return
  try {
    const target = router.resolve(path)
    if (!target.meta.requiresAuth || (target.meta.roles && !target.meta.roles.includes(role))) return
    return target
  } catch { return undefined }
}

export const explicitCourse = target => target?.params.code || target?.params.courseCode ||
  target?.query.courseId || target?.query.course_id

// Shared learning views keep their existing history behaviour for staff.
export function backToSection(router, action) {
  if (getCurrentUser().role !== 'student') return router.back()
  const route = router.currentRoute.value
  const courseId = getCourseId(route)
  if (action === 'graph' && route.query.from === 'map') {
    return router.push(destination('map', { ...route.query, courseId, kpId:route.params.knowledgePointId }))
  }
  return router.push(destination(action, { courseId }))
}
