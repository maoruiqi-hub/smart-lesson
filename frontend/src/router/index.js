import { createRouter, createWebHistory } from 'vue-router'
import { confirmCourseChange } from '../student/camp/courseAccess'
import { integrationGuard } from '../integration/guard'
import { destination, oldPages, oldRooms } from '../student/tower/navigation'
import MainLayout from '../views/MainLayout.vue'
import { clearCourse, getStudentId, getCurrentUser, getCourseId } from '../utils/authContext'
import { VISUAL_MODE } from '../utils/visualMode'

const learningMeta = { requiresAuth: true, visualMode: VISUAL_MODE.LEARNING }
const gameMeta = { requiresAuth: true, visualMode: VISUAL_MODE.GAME }

const routes = [
  { path: '/', redirect: '/login' },
  { path: '/login', name: 'Login', component: () => import('../views/Login.vue') },
  { path: '/register', name: 'Register', component: () => import('../views/Register.vue') },
  {
    path: '/integration-unavailable',
    name: 'IntegrationUnavailable',
    meta: { integrationPublic: true },
    component: () => import('../views/IntegrationUnavailable.vue')
  },
  {
    path: '/',
    component: MainLayout,
    children: [
      { path: 'dashboard', name: 'Dashboard', meta: learningMeta, component: () => import('../views/Dashboard.vue') },
      { path: 'course/:code/bounties', name: 'Bounties', meta: { ...learningMeta, roles: ['student'] }, component: () => import('../student/study/BountyBoard.vue') },
      { path: 'tower-map', name: 'TowerMap', meta: gameMeta, component: () => import('../student/tower/TowerEntry.vue') },
      { path: 'data-center', name: 'DataCenter', meta: { ...gameMeta, roles: ['student'] }, component: () => import('../views/DataCenter.vue') },
      { path: 'floor/:kpId', name: 'FloorView', meta: { ...gameMeta, roles: ['student'] }, component: () => import('../views/FloorView.vue') },
      { path: 'courses', name: 'CourseList', meta: gameMeta, component: () => import('../views/CourseList.vue') },
      { path: 'quiz/take/:taskNo', name: 'QuizTake', meta: { ...learningMeta, roles: ['student'] }, component: () => import('../views/QuizTake.vue') },
      { path: 'course/:code', name: 'CourseDetail', meta: learningMeta, component: () => import('../views/CourseDetail.vue') },
      { path: 'course/:code/resources', name: 'CourseResources', meta: learningMeta, component: () => import('../views/CourseResourceList.vue') },
      { path: 'course-resource/:resourceId/preview', name: 'CourseResourcePreview', meta: learningMeta, component: () => import('../views/CourseResourcePreview.vue') },
      { path: 'course/:code/knowledge-graph', name: 'KnowledgeGraph', meta: learningMeta, component: () => import('../views/KnowledgeGraph.vue') },
      { path: 'knowledge-point/:knowledgePointId', name: 'KnowledgePointDetail', meta: learningMeta, component: () => import('../views/KnowledgePointDetail.vue') },
      { path: 'lesson/:lessonNo', name: 'LessonDetail', meta: learningMeta, component: () => import('../views/LessonDetail.vue') },
      { path: 'task/detail/:taskNo', name: 'TaskDetail', meta: gameMeta, component: () => import('../views/TaskDetail.vue') },
      { path: 'task/:courseCode/submit/:taskNo', name: 'TaskSubmit', meta: gameMeta, component: () => import('../views/TaskSubmit.vue') },
      { path: 'task/:courseCode', name: 'TaskList', meta: gameMeta, component: () => import('../views/TaskList.vue') },
      { path: 'profile', name: 'StudentProfile', meta: { ...learningMeta, roles: ['student'] }, component: () => import('../views/StudentProfile.vue') },
      { path: 'wrong-book', name: 'WrongBook', meta: { ...learningMeta, roles: ['student'] }, component: () => import('../views/WrongBook.vue') },
      { path: 'learning-analysis', name: 'LearningAnalysis', meta: learningMeta, component: () => import('../views/LearningAnalysis.vue') },
      { path: 'ability-map', name: 'AbilityMap', meta: learningMeta, component: () => import('../views/AbilityMapView.vue') },
      { path: 'class-operations', name: 'ClassOperations', meta: { ...learningMeta, roles: ['teacher', 'admin'] }, component: () => import('../views/ClassOperations.vue') },
      { path: 'stats', name: 'Stats', meta: learningMeta, component: () => import('../views/StatsView.vue') },
      { path: 'progress', name: 'Progress', meta: learningMeta, component: () => import('../views/ProgressView.vue') },
      { path: 'admin/students', name: 'StudentManage', meta: { ...learningMeta, roles: ['admin'] }, component: () => import('../views/StudentManage.vue') },
      { path: 'admin/teachers', name: 'TeacherManage', meta: { ...learningMeta, roles: ['admin'] }, component: () => import('../views/TeacherManage.vue') },
      { path: 'admin/courses', name: 'CourseManage', meta: { ...learningMeta, roles: ['admin', 'teacher'] }, component: () => import('../views/CourseManage.vue') },
      { path: 'admin/questions', name: 'QuestionManage', meta: { ...learningMeta, roles: ['admin', 'teacher'] }, component: () => import('../views/QuestionManage.vue') },
      { path: 'teacher/student-profiles', name: 'TeacherStudentProfile', meta: { ...learningMeta, roles: ['admin', 'teacher'] }, component: () => import('../views/TeacherStudentProfile.vue') }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  scrollBehavior(to, from, saved) {
    if (saved) return saved
    if (to.path !== from.path && !to.hash) return { top: 0 }
  },
  routes
})

export function entryGuard(to, from) {
  const user = getCurrentUser()
  if (to.meta.requiresAuth && !user.role) return { path: '/login', query: { redirect: to.fullPath } }
  if (to.meta.roles && !to.meta.roles.includes(user.role)) return '/dashboard'
  if (user.role !== 'student' || !to.meta.requiresAuth) return true
  const owner = localStorage.getItem('courseStudentNo')
  if (owner && owner !== getStudentId(user)) clearCourse()
  const pathCourse = to.params.courseCode || to.params.code
  if (pathCourse && (to.query.courseId !== pathCourse || 'course_id' in to.query)) {
    const query = { ...to.query, courseId: pathCourse }
    delete query.course_id
    return { path: to.path, query, hash: to.hash }
  }
  const childPages = ['CourseResourcePreview','KnowledgePointDetail','LessonDetail','QuizTake','TaskDetail']
  if (childPages.includes(to.name) && !to.query.courseId && !to.query.course_id && from?.meta.requiresAuth) {
    const sourceCourse = getCourseId(from)
    if (sourceCourse) return { path: to.path, query: { ...to.query, courseId: sourceCourse }, hash: to.hash }
  }
  const courseId = getCourseId(to)
  if (to.name === 'DataCenter' && to.query.tab === 'achievements' && courseId) {
    return { ...destination('achievements', { ...to.query, courseId }), replace: true }
  }
  const action = oldPages.get(to.path) || (to.name === 'TowerMap' && oldRooms.get(to.query.room))
  if (action) {
    if (!courseId) return { name: 'CourseList', query: { redirect: to.fullPath } }
    return destination(action, { ...to.query, courseId })
  }
  if (['TowerMap','FloorView','DataCenter'].includes(to.name) && !courseId) {
    return { name: 'CourseList', query: { redirect: to.fullPath } }
  }
  if (to.name === 'FloorView' && (!to.query.runId || !to.query.nodeId || !to.query.evaluationId)) {
    return destination('map', { ...to.query, courseId, kpId: to.params.kpId })
  }
  return true
}

router.beforeEach(integrationGuard)
router.beforeEach(entryGuard)
router.beforeResolve(confirmCourseChange)
export default router
