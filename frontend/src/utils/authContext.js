const readJson = key => {
  try {
    return JSON.parse(localStorage.getItem(key) || 'null')
  } catch {
    return null
  }
}

export const getCurrentUser = () => readJson('user') || {}

export const getStudentId = (user = getCurrentUser()) =>
  String(user.studentNo || user.student_no || user.id || '').trim()

export const getTeacherId = (user = getCurrentUser()) =>
  String(user.teacherNo || user.teacher_no || user.id || '').trim()

export const getCourseId = (route, { required = false } = {}) => {
  const query = route?.query || {}
  const params = route?.params || {}
  const value = params.courseId || params.courseCode || params.code || query.courseId || query.course_id || localStorage.getItem('courseId') || ''
  return required && !String(value).trim() ? '' : String(value).trim()
}

export const hasStudentContext = (route, user = getCurrentUser()) =>
  Boolean(getStudentId(user) && getCourseId(route, { required: true }))

export function clearCourse() {
  for (const key of ['courseId', 'courseName', 'courseStudentNo']) localStorage.removeItem(key)
  for (const key of Object.keys(sessionStorage)) {
    if (key.startsWith('t62:tower:')) sessionStorage.removeItem(key)
  }
}

export function rememberCourse(course, user = getCurrentUser()) {
  const id = String(course.courseCode)
  if (id !== localStorage.getItem('courseId') || getStudentId(user) !== localStorage.getItem('courseStudentNo')) clearCourse()
  localStorage.setItem('courseId', id)
  localStorage.setItem('courseName', course.courseName || '')
  if (user.role === 'student') localStorage.setItem('courseStudentNo', getStudentId(user))
}

// Keep display names for deep links without changing the selected course or clearing a run.
export function cacheCourseNames(courses) {
  if (!Array.isArray(courses)) return
  const names = courses.map(course => [String(course.courseCode), course.courseName])
  try {
    sessionStorage.setItem('academyCourses', JSON.stringify({ student: getStudentId(), names }))
  } catch { /* A display cache must not interrupt login or course selection. */ }
}

export function courseLabel(id) {
  if (!id) return ''
  if (id === localStorage.getItem('courseId') && localStorage.getItem('courseName')) return localStorage.getItem('courseName')
  try {
    const saved = JSON.parse(sessionStorage.getItem('academyCourses'))
    const name = saved?.student === getStudentId() && new Map(saved.names).get(id)
    if (name) return name
  } catch { /* Storage may be unavailable. */ }
  return '课程 ' + id
}

// Purge only this application's per-tab study data on an explicit logout.
// A timed-out session can still recover its own draft after re-authentication.
export function clearStudentDrafts() {
  try {
    for (const key of Object.keys(sessionStorage)) {
      if (key==='tower.turnDraft.v1' || key.startsWith('study-playback:') ||
         ['study','map','tower.feedback.v1','tower.loadout'].some(tag=>key.startsWith('["'+tag+'",'))) {
        sessionStorage.removeItem(key)
      }
    }
  } catch { /* Storage may be disabled. */ }
}

export function clearIdentity() {
  sessionStorage.removeItem?.('academyCourses')
  clearCourse()
  localStorage.removeItem('user')
}
