import { explicitCourse } from '../tower/navigation'

// 只接受同一课程的学生页面，避免退到登录、选课或其他角色的页面。
const screens = new Set([
  'DataCenter', 'TowerMap', 'CourseDetail', 'CourseResources', 'CourseResourcePreview',
  'LessonDetail', 'KnowledgeGraph', 'KnowledgePointDetail', 'TaskList', 'TaskDetail',
  'TaskSubmit', 'QuizTake', 'Bounties', 'WrongBook'
])

export function studyParent(route, courseId) {
  if (!courseId) return { name: 'CourseList' }
  const query = { courseId }
  const { taskNo } = route.params
  switch (route.name) {
    case 'TaskSubmit':
    case 'QuizTake':
      return { name: 'TaskDetail', params: { taskNo }, query }
    case 'TaskDetail':
      return { name: 'TaskList', params: { courseCode: courseId }, query: { ...query, state: route.query.state } }
    case 'KnowledgePointDetail':
      return { name: 'KnowledgeGraph', params: { code: courseId }, query }
    case 'LessonDetail':
    case 'CourseResourcePreview':
      if (route.query.taskNo) return { name: 'TaskDetail', params: { taskNo: route.query.taskNo }, query }
      return { name: 'CourseResources', params: { code: courseId }, query }
    default:
      return { name: 'DataCenter', query }
  }
}

export function studyBack(router, route, courseId, back = window.history.state?.back) {
  if (typeof back === 'string' && /^\/[^/]/.test(back)) {
    const previous = router.resolve(back)
    const course = explicitCourse(previous)
    const samePage = previous.path === route.path && previous.query.tab === route.query.tab &&
      previous.query.mode === route.query.mode
    if (screens.has(previous.name) && !samePage && courseId && course === courseId &&
        [previous.query.courseId, previous.query.course_id].every(id => !id || id === courseId)) return router.back()
  }
  return router.replace(studyParent(route, courseId))
}
