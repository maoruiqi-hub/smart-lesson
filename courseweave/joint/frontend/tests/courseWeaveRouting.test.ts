import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const campMock = vi.hoisted(() => ({ enabled: false, logout: vi.fn() }))
const authMock = vi.hoisted(() => ({
  login: vi.fn(), register: vi.fn(), getMe: vi.fn(),
}))

vi.mock('../src/api/camp', () => ({
  isCampEnabled: () => campMock.enabled,
  logoutCampSession: campMock.logout,
}))

vi.mock('../src/api/auth', () => ({
  login: authMock.login,
  register: authMock.register,
  getMe: authMock.getMe,
}))

import { routeGuard } from '../src/router'
import { consumeLoginNotice } from '../src/stores/loginNotice'
import { useUserStore } from '../src/stores/user'

type Target = Parameters<typeof routeGuard>[0]

function target(path: string, query: Record<string, string> = {}, extra: Partial<Target> = {}): Target {
  return { path, query, name: undefined, params: {}, ...extra } as Target
}

const student = {
  id: 42001, username: 'demo02', realName: '演示同学', userType: 'STUDENT' as const,
  email: 'demo02@example.com', avatarUrl: '', profile: {},
}
const teacher = { ...student, id: 1, username: 'teacher', userType: 'TEACHER' as const }

describe('camp routing and guard integration', () => {
  beforeEach(() => {
    localStorage.clear()
    sessionStorage.clear()
    vi.clearAllMocks()
    campMock.enabled = false
    useUserStore().clearAuth()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('completes WenShu logout before login redirect on camp logout callback and cleans the query', () => {
    localStorage.setItem('token', 'wen-token')
    localStorage.setItem('user', JSON.stringify(student))
    sessionStorage.setItem('wenshu-student-class', JSON.stringify({ userId: 42001, classId: 700 }))
    const fetchMock = vi.fn().mockResolvedValue({})
    vi.stubGlobal('fetch', fetchMock)

    const result = routeGuard(target('/login', { camp: 'logout' }))

    expect(result).toEqual({ path: '/login' })
    expect(localStorage.getItem('token')).toBeNull()
    expect(localStorage.getItem('user')).toBeNull()
    expect(sessionStorage.getItem('wenshu-student-class')).toBeNull()
    expect(fetchMock).toHaveBeenCalledWith('/api/auth/logout', expect.objectContaining({
      method: 'POST', headers: { Authorization: 'Bearer wen-token' }, keepalive: true,
    }))
    expect(consumeLoginNotice()).toContain('退出')
  })

  it('clears a logged-in student on camp expiry before the normal login guard can redirect home', () => {
    localStorage.setItem('token', 'wen-token')
    localStorage.setItem('user', JSON.stringify(student))

    const result = routeGuard(target('/login', { camp: 'expired' }))

    expect(result).toEqual({ path: '/login' })
    expect(localStorage.getItem('token')).toBeNull()
    expect(localStorage.getItem('user')).toBeNull()
    expect(consumeLoginNotice()).toContain('失效')
  })

  it('preserves only fixed camp return targets through login', () => {
    expect(routeGuard(target('/student/tasks', { from: 'camp', classId: '700' }))).toEqual({
      path: '/login', query: { next: 'camp', target: 'tasks', classId: '700' },
    })
    expect(routeGuard(target('/student/grades', { from: 'camp', classId: '700' }))).toEqual({
      path: '/login', query: { next: 'camp', target: 'grades', classId: '700' },
    })
    expect(routeGuard(target('/student/home', { from: 'camp', classId: '700' }))).toEqual({
      path: '/login', query: { next: 'camp', target: 'home', classId: '700' },
    })

    expect(routeGuard(target('/student/tasks', { from: 'camp', classId: 'abc' }))).toBe('/login')
    expect(routeGuard(target('/student/tasks/5', { from: 'camp', classId: '700' }))).toBe('/login')
    expect(routeGuard(target('/student/settings', { from: 'camp', classId: '700' }))).toBe('/login')
    expect(routeGuard(target('/student/tasks', { from: 'other', classId: '700' }))).toBe('/login')
  })

  it('lets an authenticated student stay on a fixed camp return path', () => {
    localStorage.setItem('token', 'wen-token')
    localStorage.setItem('user', JSON.stringify(student))
    expect(routeGuard(target('/student/tasks', { from: 'camp', classId: '700' }))).toBe(true)
    expect(routeGuard(target('/student/grades', { from: 'camp', classId: '700' }))).toBe(true)
  })

  it('keeps existing teacher deep links and role redirects intact', () => {
    expect(routeGuard(target('/teacher/knowledge-graph', { classId: '700', view: 'globe' }))).toEqual({
      path: '/login',
      query: { next: 'knowledge', view: 'globe', action: undefined, node: undefined, knowledgeNodeId: undefined, classId: '700' },
    })
    expect(routeGuard(target('/teacher/assistant', { tab: 'today' }))).toMatchObject({
      path: '/login', query: { next: 'assistant', tab: 'today' },
    })
    localStorage.setItem('token', 'wen-token')
    localStorage.setItem('user', JSON.stringify(teacher))
    expect(routeGuard(target('/student/home'))).toBe('/teacher')
    expect(routeGuard(target('/login'))).toBe('/teacher')
    expect(routeGuard(target('/login', { next: 'teacher' }))).toBe('/teacher')
  })
})

describe('user store camp logout linkage', () => {
  beforeEach(() => {
    localStorage.clear()
    sessionStorage.clear()
    vi.clearAllMocks()
    campMock.enabled = false
    useUserStore().clearAuth()
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  async function loadSession(user: typeof student | typeof teacher, token = 'wen-token') {
    const store = useUserStore()
    authMock.login.mockResolvedValueOnce({ data: { token, user } })
    await store.login({ username: 'demo', password: 'pw' })
    vi.spyOn(console, 'error').mockImplementation(() => undefined)
    campMock.logout.mockClear()
    return store
  }

  it('logs out a stale camp session on student login when the previous WenShu state is gone', async () => {
    campMock.enabled = true
    campMock.logout.mockResolvedValue(undefined)
    const store = useUserStore()
    authMock.login.mockResolvedValueOnce({ data: { token: 'new-token', user: student } })

    await expect(store.login({ username: 'demo02', password: 'pw' })).resolves.toEqual(student)

    expect(campMock.logout).toHaveBeenCalledOnce()
    expect(localStorage.getItem('token')).toBe('new-token')
  })

  it('logs out a stale camp session before a teacher signs in', async () => {
    campMock.enabled = true
    campMock.logout.mockResolvedValue(undefined)
    const store = useUserStore()
    authMock.login.mockResolvedValueOnce({ data: { token: 'teacher-token', user: teacher } })

    await expect(store.login({ username: 'demoTeacher', password: 'pw' }, true, true)).resolves.toEqual(teacher)

    expect(campMock.logout).toHaveBeenCalledOnce()
    expect(localStorage.getItem('token')).toBe('teacher-token')
  })

  it('logs out the camp session when a student logs out in WenShu', async () => {
    campMock.enabled = true
    campMock.logout.mockResolvedValue(undefined)
    const store = await loadSession(student)

    store.logout()

    expect(localStorage.getItem('token')).toBeNull()
    expect(localStorage.getItem('user')).toBeNull()
    await vi.waitFor(() => expect(campMock.logout).toHaveBeenCalledOnce())
  })

  it('shows an explicit notice when camp logout fails', async () => {
    campMock.enabled = true
    campMock.logout.mockRejectedValue(new Error('offline'))
    const store = await loadSession(student)

    store.logout()

    expect(localStorage.getItem('token')).toBeNull()
    await vi.waitFor(() => expect(consumeLoginNotice()).toContain('注销失败'))
  })

  it('does not call the camp endpoint when integration is disabled or the user is a teacher', async () => {
    const teacherStore = await loadSession(teacher)
    campMock.enabled = true
    teacherStore.logout()
    expect(campMock.logout).not.toHaveBeenCalled()

    campMock.enabled = true
    const studentStore = await loadSession(student)
    campMock.enabled = false
    studentStore.logout()
    expect(campMock.logout).not.toHaveBeenCalled()
  })

  it('logs out the previous student camp session before switching accounts', async () => {
    campMock.enabled = true
    campMock.logout.mockResolvedValue(undefined)
    const store = await loadSession(student, 'old-token')
    authMock.login.mockResolvedValue({ data: { token: 'new-token', user: teacher } })

    await expect(store.login({ username: 'teacher', password: 'pw' })).resolves.toEqual(teacher)

    expect(campMock.logout).toHaveBeenCalledOnce()
    expect(localStorage.getItem('token')).toBe('new-token')
    expect(JSON.parse(localStorage.getItem('user')!)).toEqual(teacher)
  })

  it('still completes account switching when camp logout fails', async () => {
    campMock.enabled = true
    campMock.logout.mockRejectedValue(new Error('offline'))
    const store = await loadSession(student, 'old-token')
    authMock.login.mockResolvedValue({ data: { token: 'new-token', user: student } })

    await expect(store.login({ username: 'demo02', password: 'pw' })).resolves.toEqual(student)
    expect(campMock.logout).toHaveBeenCalledOnce()
    expect(localStorage.getItem('token')).toBe('new-token')
  })
})
