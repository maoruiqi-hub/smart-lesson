import { createRouter, createWebHistory } from 'vue-router'
import type { RouteLocationNormalized, RouteLocationRaw } from 'vue-router'
import { isTeacherEntry } from './entry'
import commonRoutes, { fallbackRoute } from './common'
import studentRoutes from './student'
import teacherRoutes from './teacher'
import { clearAuth } from '../stores/authStorage'
import { setLoginNotice } from '../stores/loginNotice'
import { resetStudentClass } from '../stores/studentClass'

const router = createRouter({
  history: createWebHistory(),
  routes: [...commonRoutes, ...studentRoutes, ...teacherRoutes, fallbackRoute],
})

type StoredUser = {
  userType?: 'STUDENT' | 'TEACHER'
}

type GuardTarget = Pick<RouteLocationNormalized, 'path' | 'query' | 'name' | 'params'>

const publicPaths = new Set(['/login', '/register', '/forgot-password'])
const campReturnTargets: Record<string, string> = {
  '/student/home': 'home',
  '/student/tasks': 'tasks',
  '/student/grades': 'grades',
}

function readToken() {
  return localStorage.getItem('token') || sessionStorage.getItem('token')
}

function readStoredUser(): StoredUser | null {
  try {
    return JSON.parse(((localStorage.getItem('token') ? localStorage : sessionStorage).getItem('user')) || 'null')
  } catch {
    return null
  }
}

function userHomePath(user: StoredUser | null) {
  return user?.userType === 'TEACHER' ? '/teacher' : '/student/home'
}

function positiveId(value: unknown) {
  return typeof value === 'string' && /^[1-9][0-9]{0,14}$/.test(value) ? value : undefined
}

export function routeGuard(to: GuardTarget): boolean | RouteLocationRaw {
  // Camp logout/expiry callbacks land here. Finish the original logout flow
  // and strip the query before the normal login redirect logic can run.
  if (to.path === '/login' && (to.query.camp === 'logout' || to.query.camp === 'expired')) {
    const campEvent = to.query.camp
    const token = readToken()
    if (campEvent === 'logout' && token && typeof window.fetch === 'function') {
      void window.fetch((import.meta.env.VITE_API_BASE_URL || '') + '/api/auth/logout', {
        method: 'POST',
        headers: { Authorization: 'Bearer ' + token },
        keepalive: true,
      }).catch(() => undefined)
    }
    clearAuth()
    resetStudentClass()
    setLoginNotice(campEvent === 'logout' ? '已退出登录' : '营地登录已失效，请重新登录文枢')
    return { path: '/login' }
  }

  const token = readToken()
  const user = readStoredUser()

  if (publicPaths.has(to.path)) {
    if (to.path === '/login' && !to.query.changed && user?.userType === 'STUDENT' &&
        (!to.query.next || isTeacherEntry(to.query.next))) return true
    return token && user ? userHomePath(user) : true
  }

  if (!token || !user || (to.path.startsWith('/teacher/') && user.userType !== 'TEACHER')) {
    if (to.path.startsWith('/student') && to.query.from === 'camp') {
      const target = campReturnTargets[to.path]
      const classId = positiveId(to.query.classId)
      if (target && classId) {
        return { path: '/login', query: { next: 'camp', target, classId } }
      }
    }
    if(to.path==='/teacher/api-keys')return {path:'/login',query:{next:'keys'}}
    if(to.name==='teacher-task-submissions'){
      return {path:'/login',query:{next:'grading',taskId:to.params.taskId,studentId:to.query.studentId,classId:to.query.classId}}
    }
    if(to.path==='/teacher/knowledge-graph'){
      return {path:'/login',query:{next:'knowledge',view:to.query.view,action:to.query.action,node:to.query.node,knowledgeNodeId:to.query.knowledgeNodeId,classId:to.query.classId}}
    }
    if(to.path==='/student/ai-assistant')return {path:'/login',query:{next:'chat'}}
    if(to.path==='/teacher/exams' && to.query.action==='ai')return {path:'/login',query:{next:'paper',classId:to.query.classId}}
    if (to.path === '/teacher/grades') {
      const {tab,classId,studentId,taskId}=to.query
      return {path:'/login',query:{next:'grades',tab,classId,studentId,taskId}}
    }
    if (to.path === '/teacher/assistant') {
      const batch = typeof to.query.batch === 'string' && /^[0-9a-f]{64}$/.test(to.query.batch) ? to.query.batch : undefined
      return {path:'/login',query:{next:'assistant',batch,report:to.query.report,lesson:to.query.lesson,reteach:to.query.reteach,taskId:to.query.taskId,tab:to.query.tab,classId:to.query.classId}}
    }
    if (to.path.startsWith('/teacher/')) {
      return { path: '/login', query: { next: 'teacher', page: to.path, classId:to.query.classId,
        tab: to.path === '/teacher/exams' ? to.query.tab : undefined,
        status: to.path === '/teacher/qa' ? to.query.status : undefined } }
    }
    return '/login'
  }

  if (to.path.startsWith('/student') && user.userType !== 'STUDENT') {
    return '/teacher'
  }

  return true
}

router.beforeEach(routeGuard)

export default router
