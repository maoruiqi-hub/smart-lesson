import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const { fetchIntegrationSession } = vi.hoisted(() => ({ fetchIntegrationSession: vi.fn() }))
vi.mock('../api', async importOriginal => {
  const actual = await importOriginal()
  return { ...actual, fetchIntegrationSession }
})

import {
  INTEGRATION_SESSION_KEY,
  applyIntegrationSession,
  clearIntegrationState,
  getIntegrationSession,
  hasExplicitIntegrationContext,
  integrationState,
  restoreIntegrationSession
} from '../session'

const original = process.env.VUE_APP_COURSEWEAVE_URL
const session = (overrides = {}) => ({
  userId: 700001,
  studentNo: '7701',
  name: '演示同学',
  role: 'student',
  courseCode: '1',
  courseName: 'Python 序列基础',
  classId: 700,
  courseId: 700,
  ...overrides
})
const seedDrafts = (student = '7701') => {
  sessionStorage.setItem('academyCourses', JSON.stringify({ student, names: [['1', '旧课']] }))
  sessionStorage.setItem('t62:tower:draft', '{"turn":1}')
  sessionStorage.setItem(JSON.stringify(['study', student, '1', 'work', 'T1']), '{"content":"草稿"}')
  sessionStorage.setItem('study-playback:1', '[1]')
  sessionStorage.setItem('hall:["' + student + '","1",1]', '{"x":1}')
  localStorage.setItem('tower.goal.changed', JSON.stringify([student, '1', 2]))
}

beforeEach(() => {
  localStorage.clear()
  sessionStorage.clear()
  integrationState.status = 'idle'
  integrationState.message = ''
  integrationState.session = null
  fetchIntegrationSession.mockReset()
  process.env.VUE_APP_COURSEWEAVE_URL = 'http://127.0.0.1:5173'
})

afterEach(() => {
  if (original === undefined) delete process.env.VUE_APP_COURSEWEAVE_URL
  else process.env.VUE_APP_COURSEWEAVE_URL = original
})

describe('联通会话缓存', () => {
  it('按服务端响应复用既有 user 与 rememberCourse 缓存', () => {
    const result = applyIntegrationSession(session())
    expect(result.switched).toBe(false)
    expect(JSON.parse(localStorage.getItem('user'))).toEqual({
      role: 'student', studentNo: '7701', name: '演示同学', userId: 700001
    })
    expect(localStorage.getItem('courseId')).toBe('1')
    expect(localStorage.getItem('courseName')).toBe('Python 序列基础')
    expect(localStorage.getItem('courseStudentNo')).toBe('7701')
    expect(getIntegrationSession()).toMatchObject({ studentNo: '7701', classId: 700, courseCode: '1' })
    expect(integrationState.session).toMatchObject({ studentNo: '7701', classId: 700 })
  })

  it('同一学生刷新或切班保留原有临时状态与课程选择', () => {
    applyIntegrationSession(session())
    seedDrafts('7701')
    const result = applyIntegrationSession(session({ classId: 701 }))
    expect(result.switched).toBe(false)
    expect(getIntegrationSession().classId).toBe(701)
    expect(localStorage.getItem('courseId')).toBe('1')
    expect(sessionStorage.getItem('t62:tower:draft')).toBe('{"turn":1}')
    expect(sessionStorage.getItem(JSON.stringify(['study', '7701', '1', 'work', 'T1']))).toBe('{"content":"草稿"}')
    expect(sessionStorage.getItem('hall:["7701","1",1]')).toBe('{"x":1}')
    expect(localStorage.getItem('tower.goal.changed')).not.toBeNull()
  })

  it('切换学生时清理旧用户导航、课程与临时状态', () => {
    applyIntegrationSession(session())
    localStorage.setItem('courseId', '2')
    localStorage.setItem('courseName', '旧课程')
    seedDrafts('7701')
    const result = applyIntegrationSession(session({
      userId: 42001, studentNo: '7702', name: '另一位同学', courseCode: '1', courseName: 'Python 序列基础', classId: 700
    }))
    expect(result.switched).toBe(true)
    expect(JSON.parse(localStorage.getItem('user'))).toMatchObject({ studentNo: '7702', userId: 42001 })
    expect(localStorage.getItem('courseId')).toBe('1')
    expect(localStorage.getItem('courseStudentNo')).toBe('7702')
    expect(sessionStorage.getItem('t62:tower:draft')).toBeNull()
    expect(sessionStorage.getItem(JSON.stringify(['study', '7701', '1', 'work', 'T1']))).toBeNull()
    expect(sessionStorage.getItem('study-playback:1')).toBeNull()
    expect(sessionStorage.getItem('hall:["7701","1",1]')).toBeNull()
    expect(sessionStorage.getItem('academyCourses')).toBeNull()
    expect(localStorage.getItem('tower.goal.changed')).toBeNull()
    expect(getIntegrationSession()).toMatchObject({ studentNo: '7702', userId: 42001 })
  })

  it('同一学号但不同文枢用户或旧角色时也视为切换并清场', () => {
    applyIntegrationSession(session())
    sessionStorage.setItem(JSON.stringify(['study', '7701', '1', 'work', 'T1']), '{"content":"草稿"}')
    expect(applyIntegrationSession(session({ userId: 42001 })).switched).toBe(true)
    expect(sessionStorage.getItem(JSON.stringify(['study', '7701', '1', 'work', 'T1']))).toBeNull()

    clearIntegrationState()
    localStorage.setItem('user', JSON.stringify({ role: 'teacher', name: '老师' }))
    localStorage.setItem('courseId', '1')
    expect(applyIntegrationSession(session()).switched).toBe(true)
    expect(JSON.parse(localStorage.getItem('user'))).toMatchObject({ role: 'student', studentNo: '7701' })
  })

  it('拒绝写入不完整的会话数据', () => {
    expect(applyIntegrationSession({ ...session(), classId: 0 })).toEqual({ switched: false, session: null })
    expect(localStorage.getItem(INTEGRATION_SESSION_KEY)).toBeNull()
    expect(localStorage.getItem('user')).toBeNull()
  })

  it('退出或过期时清除联通标记与本地身份', () => {
    applyIntegrationSession(session())
    localStorage.setItem('courseId', '1')
    seedDrafts('7701')
    clearIntegrationState()
    expect(localStorage.getItem('user')).toBeNull()
    expect(localStorage.getItem('courseId')).toBeNull()
    expect(localStorage.getItem(INTEGRATION_SESSION_KEY)).toBeNull()
    expect(integrationState.session).toBeNull()
    expect(sessionStorage.getItem(JSON.stringify(['study', '7701', '1', 'work', 'T1']))).toBeNull()
    expect(sessionStorage.getItem('t62:tower:draft')).toBeNull()
  })
})

describe('联通上下文判定与恢复', () => {
  it('仅配置开启且 URL 标记或已有联通会话时视为明确上下文', () => {
    expect(hasExplicitIntegrationContext({ query: { from: 'courseweave' } })).toBe(true)
    expect(hasExplicitIntegrationContext({ query: { from: ['camp', 'courseweave'] } })).toBe(true)
    expect(hasExplicitIntegrationContext({ query: { from: 'camp' } })).toBe(false)
    expect(hasExplicitIntegrationContext({ query: {} })).toBe(false)
    localStorage.setItem(INTEGRATION_SESSION_KEY, JSON.stringify(session()))
    expect(hasExplicitIntegrationContext({ query: {} })).toBe(true)
    localStorage.setItem(INTEGRATION_SESSION_KEY, '{broken')
    expect(hasExplicitIntegrationContext({ query: {} })).toBe(false)
    delete process.env.VUE_APP_COURSEWEAVE_URL
    expect(hasExplicitIntegrationContext({ query: { from: 'courseweave' } })).toBe(false)
  })

  it('恢复会话按接口结果返回 ready、expired 或 unavailable', async () => {
    delete process.env.VUE_APP_COURSEWEAVE_URL
    expect(await restoreIntegrationSession()).toEqual({ status: 'disabled' })
    expect(fetchIntegrationSession).not.toHaveBeenCalled()

    process.env.VUE_APP_COURSEWEAVE_URL = 'http://127.0.0.1:5173'
    fetchIntegrationSession.mockResolvedValueOnce({ ok: true, session: session() })
    expect(await restoreIntegrationSession()).toMatchObject({
      status: 'ready', switched: false, session: { studentNo: '7701' }
    })
    expect(localStorage.getItem('user')).not.toBeNull()

    fetchIntegrationSession.mockResolvedValueOnce({ ok: false, kind: 'expired', message: '已失效' })
    expect(await restoreIntegrationSession()).toEqual({ status: 'expired', message: '已失效' })

    fetchIntegrationSession.mockResolvedValueOnce({ ok: false, kind: 'unavailable', status: 503, message: '稍后重试' })
    expect(await restoreIntegrationSession()).toEqual({ status: 'unavailable', message: '稍后重试', statusCode: 503 })

    fetchIntegrationSession.mockResolvedValueOnce({ ok: true, session: { role: 'student' } })
    expect(await restoreIntegrationSession()).toMatchObject({ status: 'unavailable' })
  })
})
