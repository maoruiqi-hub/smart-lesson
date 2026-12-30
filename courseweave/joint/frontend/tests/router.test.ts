import { beforeEach, describe, expect, it } from 'vitest'
import router from '../src/router'
import commonRoutes, { fallbackRoute } from '../src/router/common'
import studentRoutes from '../src/router/student'
import teacherRoutes from '../src/router/teacher'

async function go(path: string) {
  await router.push(path)
  await router.isReady()
  return router.currentRoute.value.path
}

async function loadRouteComponents(routes: typeof commonRoutes) {
  let count = 0
  for (const route of routes) {
    const component = route.component as (() => Promise<unknown>) | undefined
    if (typeof component === 'function') {
      await expect(component()).resolves.toBeTruthy()
      count += 1
    }
    if (route.children) {
      count += await loadRouteComponents(route.children)
    }
  }
  return count
}

describe('router definitions and guards', () => {
  beforeEach(async () => {
    localStorage.clear()
    sessionStorage.clear()
    await go('/login')
  })

  it('contains common, student, teacher and fallback routes', () => {
    expect(commonRoutes.map((route) => route.path)).toContain('/login')
    expect(studentRoutes[0].children?.map((route) => route.name)).toContain('student-home')
    expect(teacherRoutes[1].children?.map((route) => route.name)).toContain('teacher-workbench')
    expect(fallbackRoute.redirect).toBe('/login')
    expect(router.getRoutes().map((route) => route.path)).toContain('/teacher/workbench')
  })

  it('loads configured lazy route components', { timeout: 60000 }, async () => {
    const loaded = await loadRouteComponents([...commonRoutes, ...studentRoutes, ...teacherRoutes])

    expect(loaded).toBeGreaterThan(20)
  })

  it('redirects unauthenticated users and malformed stored users', async () => {
    expect(await go('/teacher')).toBe('/login')

    localStorage.setItem('token', 'token')
    localStorage.setItem('user', '{bad-json')
    expect(await go('/student/home')).toBe('/login')
  })

  it('sends authenticated users to the correct home and protects role sections', async () => {
    localStorage.setItem('token', 'token')
    localStorage.setItem('user', JSON.stringify({ userType: 'TEACHER' }))
    expect(await go('/forgot-password')).toBe('/teacher/workbench')
    expect(await go('/student/home')).toBe('/teacher/workbench')
    expect(await go('/teacher/courses/42/classes')).toBe('/teacher/classes')

    localStorage.setItem('user', JSON.stringify({ userType: 'STUDENT' }))
    expect(await go('/register')).toBe('/student/home')
    expect(await go('/teacher/workbench')).toBe('/login')
    expect(router.currentRoute.value.query.next).toBe('teacher')
    expect(await go('/teacher/assistant?tab=today')).toBe('/login')
    expect(router.currentRoute.value.query).toMatchObject({ next: 'assistant', tab: 'today' })
    expect(await go('/login')).toBe('/login')
    expect(await go('/student/home')).toBe('/student/home')
  })
})
