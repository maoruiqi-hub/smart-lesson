import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const { fetchIntegrationSession } = vi.hoisted(() => ({ fetchIntegrationSession: vi.fn() }))
const navigation = vi.hoisted(() => ({ redirectFullPage: vi.fn(), reloadPage: vi.fn() }))
vi.mock('../navigation', () => navigation)
vi.mock('../api', async importOriginal => {
  const actual = await importOriginal()
  return { ...actual, fetchIntegrationSession }
})

import {
  checkActiveSession,
  handleExpiredSession,
  handleIntegrationAuthFailure,
  installIntegrationWatchers,
  integrationGuard,
  retryIntegrationSession
} from '../guard'
import { INTEGRATION_SESSION_KEY, integrationState } from '../session'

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
const route = (overrides = {}) => ({
  name: 'DataCenter',
  fullPath: '/data-center?courseId=1&from=courseweave',
  meta: { requiresAuth: true },
  query: { courseId: '1', from: 'courseweave' },
  ...overrides
})
const makeRouter = (current = route()) => ({
  currentRoute: { value: current },
  replace: vi.fn().mockResolvedValue()
})
const login = (studentNo = '7701', role = 'student') => {
  localStorage.setItem('user', JSON.stringify({ role, studentNo }))
  localStorage.setItem('courseId', '1')
  localStorage.setItem('courseStudentNo', studentNo)
}

beforeEach(() => {
  localStorage.clear()
  sessionStorage.clear()
  integrationState.status = 'idle'
  integrationState.message = ''
  integrationState.session = null
  fetchIntegrationSession.mockReset()
  navigation.redirectFullPage.mockReset()
  navigation.reloadPage.mockReset()
  process.env.VUE_APP_COURSEWEAVE_URL = 'http://127.0.0.1:5173'
})

afterEach(() => {
  if (original === undefined) delete process.env.VUE_APP_COURSEWEAVE_URL
  else process.env.VUE_APP_COURSEWEAVE_URL = original
})

describe('联通路由守卫', () => {
  it('未配置时完全跳过，保持原生登录和导航', async () => {
    delete process.env.VUE_APP_COURSEWEAVE_URL
    expect(await integrationGuard(route())).toBe(true)
    expect(fetchIntegrationSession).not.toHaveBeenCalled()
    expect(integrationState.status).toBe('idle')
  })

  it('配置后先恢复服务端会话再放行既有导航', async () => {
    login('7701')
    fetchIntegrationSession.mockResolvedValue({ ok: true, session: session({ classId: 701 }) })
    expect(await integrationGuard(route())).toBe(true)
    expect(fetchIntegrationSession).toHaveBeenCalledTimes(1)
    expect(JSON.parse(localStorage.getItem('user'))).toMatchObject({ studentNo: '7701', name: '演示同学' })
    expect(localStorage.getItem('courseId')).toBe('1')
    expect(JSON.parse(localStorage.getItem(INTEGRATION_SESSION_KEY))).toMatchObject({ classId: 701 })
    expect(integrationState).toMatchObject({ status: 'idle', message: '', session: { classId: 701 } })
  })

  it('即使没有 URL 标记也以服务端身份为准并清理旧用户状态', async () => {
    login('7701')
    sessionStorage.setItem(JSON.stringify(['study', '7701', '1', 'work', 'T1']), '{"content":"旧草稿"}')
    fetchIntegrationSession.mockResolvedValue({
      ok: true,
      session: session({ userId: 42001, studentNo: '7702', name: '另一位同学' })
    })
    const target = route({ fullPath: '/data-center?courseId=1', query: { courseId: '1' } })
    expect(await integrationGuard(target)).toBe(true)
    expect(JSON.parse(localStorage.getItem('user'))).toMatchObject({ studentNo: '7702' })
    expect(sessionStorage.getItem(JSON.stringify(['study', '7701', '1', 'work', 'T1']))).toBeNull()
  })

  it('应用已挂载时发现换号整页重载目标地址以隔离新用户视图', async () => {
    login('7701')
    localStorage.setItem(INTEGRATION_SESSION_KEY, JSON.stringify(session()))
    fetchIntegrationSession.mockResolvedValue({
      ok: true,
      session: session({ userId: 42001, studentNo: '7702', name: '另一位同学' })
    })
    const target = route()
    expect(await integrationGuard(target, { name: 'DataCenter' })).toBe(false)
    expect(navigation.redirectFullPage).toHaveBeenCalledWith(target.fullPath)
    expect(JSON.parse(localStorage.getItem('user'))).toMatchObject({ studentNo: '7702' })
  })

  it('已有明确上下文时身份失效清除本地状态并返回文枢过期入口', async () => {
    login('7701')
    fetchIntegrationSession.mockResolvedValue({ ok: false, kind: 'expired', status: 401, message: '已失效' })
    expect(await integrationGuard(route())).toBe(false)
    expect(navigation.redirectFullPage).toHaveBeenCalledWith('http://127.0.0.1:5173/login?camp=expired')
    expect(localStorage.getItem('user')).toBeNull()
    expect(localStorage.getItem(INTEGRATION_SESSION_KEY)).toBeNull()
  })

  it('已保存联通会话但当前 URL 无标记时同样应用过期联动退出', async () => {
    login('7701')
    localStorage.setItem(INTEGRATION_SESSION_KEY, JSON.stringify(session()))
    fetchIntegrationSession.mockResolvedValue({ ok: false, kind: 'expired', status: 401, message: '已失效' })
    const target = route({ fullPath: '/data-center?courseId=1', query: { courseId: '1' } })
    expect(await integrationGuard(target)).toBe(false)
    expect(navigation.redirectFullPage).toHaveBeenCalledWith('http://127.0.0.1:5173/login?camp=expired')
  })

  it('没有明确联通上下文时接口失效不触发联动退出，保留原生登录态', async () => {
    login('7701')
    const target = route({ fullPath: '/data-center?courseId=1', query: { courseId: '1' } })
    for (const failure of [
      { ok: false, kind: 'expired', status: 401, message: '已失效' },
      { ok: false, kind: 'unavailable', status: 503, message: '稍后重试' }
    ]) {
      fetchIntegrationSession.mockResolvedValueOnce(failure)
      expect(await integrationGuard(target)).toBe(true)
    }
    expect(navigation.redirectFullPage).not.toHaveBeenCalled()
    expect(JSON.parse(localStorage.getItem('user'))).toMatchObject({ studentNo: '7701' })
    expect(integrationState.status).toBe('idle')
  })

  it('服务异常时已有上下文进入可重试提示页并保留目标于内存', async () => {
    login('7701')
    fetchIntegrationSession.mockResolvedValue({ ok: false, kind: 'unavailable', status: 503, message: '稍后重试' })
    expect(await integrationGuard(route())).toEqual({ name: 'IntegrationUnavailable', replace: true })
    expect(navigation.redirectFullPage).not.toHaveBeenCalled()
    expect(integrationState.status).toBe('unavailable')
    expect(integrationState.message).toBe('稍后重试')
    expect(JSON.parse(localStorage.getItem('user'))).toMatchObject({ studentNo: '7701' })

    fetchIntegrationSession.mockResolvedValueOnce({ ok: true, session: session() })
    const router = makeRouter({ name: 'IntegrationUnavailable', fullPath: '/integration-unavailable', meta: { integrationPublic: true }, query: {} })
    const result = await retryIntegrationSession(router)
    expect(result.status).toBe('ready')
    expect(router.replace).toHaveBeenCalledWith('/data-center?courseId=1&from=courseweave')
    expect(integrationState.status).toBe('idle')
  })

  it('重试失败保留提示，重试过期回到文枢过期入口', async () => {
    fetchIntegrationSession.mockResolvedValueOnce({ ok: false, kind: 'unavailable', status: 503, message: '稍后重试' })
    const router = makeRouter({ name: 'IntegrationUnavailable', fullPath: '/integration-unavailable', meta: { integrationPublic: true }, query: {} })
    expect((await retryIntegrationSession(router)).status).toBe('unavailable')
    expect(integrationState).toMatchObject({ status: 'unavailable', message: '稍后重试' })
    expect(router.replace).not.toHaveBeenCalled()

    fetchIntegrationSession.mockResolvedValueOnce({ ok: false, kind: 'expired', status: 401, message: '已失效' })
    expect((await retryIntegrationSession(router)).status).toBe('expired')
    expect(navigation.redirectFullPage).toHaveBeenCalledWith('http://127.0.0.1:5173/login?camp=expired')
  })

  it('登录页、注册页与联通提示页不触发会话恢复', async () => {
    for (const target of [
      route({ name: 'Login', meta: {}, query: {} }),
      route({ name: 'Register', meta: {}, query: {} }),
      route({ name: 'IntegrationUnavailable', meta: { integrationPublic: true }, query: {} })
    ]) {
      expect(await integrationGuard(target)).toBe(true)
    }
    expect(fetchIntegrationSession).not.toHaveBeenCalled()
  })
})

describe('切回标签页与后退恢复校验', () => {
  it('仅对受保护且带明确上下文的当前页复核身份', async () => {
    fetchIntegrationSession.mockResolvedValue({ ok: true, session: session() })
    expect((await checkActiveSession(makeRouter(route({ name: 'Login', meta: {} })))).status).toBe('skipped')
    expect((await checkActiveSession(makeRouter(route({ query: { courseId: '1' } })))).status).toBe('skipped')
    expect(fetchIntegrationSession).not.toHaveBeenCalled()
    expect((await checkActiveSession(makeRouter(route()))).status).toBe('ready')
    expect(fetchIntegrationSession).toHaveBeenCalledTimes(1)
  })

  it('复核发现换号时重新加载当前营地页隔离旧视图', async () => {
    login('7701')
    localStorage.setItem(INTEGRATION_SESSION_KEY, JSON.stringify(session()))
    fetchIntegrationSession.mockResolvedValueOnce({ ok: true, session: session({ userId: 42001, studentNo: '7702' }) })
    await checkActiveSession(makeRouter(route({ query: { courseId: '1' } })))
    expect(navigation.reloadPage).toHaveBeenCalledTimes(1)
    expect(JSON.parse(localStorage.getItem('user'))).toMatchObject({ studentNo: '7702' })
  })

  it('复核失效跳转过期入口，服务异常只显示可重试提示且不清存档', async () => {
    login('7701')
    localStorage.setItem(INTEGRATION_SESSION_KEY, JSON.stringify(session()))
    sessionStorage.setItem('t62:tower:draft', '{"turn":1}')
    fetchIntegrationSession.mockResolvedValueOnce({ ok: false, kind: 'expired', status: 401, message: '已失效' })
    await checkActiveSession(makeRouter(route({ query: { courseId: '1' } })))
    expect(navigation.redirectFullPage).toHaveBeenLastCalledWith('http://127.0.0.1:5173/login?camp=expired')
    expect(localStorage.getItem('user')).toBeNull()

    login('7701')
    localStorage.setItem(INTEGRATION_SESSION_KEY, JSON.stringify(session()))
    sessionStorage.setItem('t62:tower:draft', '{"turn":1}')
    fetchIntegrationSession.mockResolvedValueOnce({ ok: false, kind: 'unavailable', status: 503, message: '稍后重试' })
    await checkActiveSession(makeRouter(route({ query: { courseId: '1' } })))
    expect(integrationState).toMatchObject({ status: 'unavailable', message: '稍后重试' })
    expect(JSON.parse(localStorage.getItem('user'))).toMatchObject({ studentNo: '7701' })
    expect(sessionStorage.getItem('t62:tower:draft')).toBe('{"turn":1}')
  })

  it('标签页可见与 bfcache 恢复时触发复核，销毁后不再触发', async () => {
    const router = makeRouter(route({ query: { courseId: '1' } }))
    localStorage.setItem(INTEGRATION_SESSION_KEY, JSON.stringify(session()))
    Object.defineProperty(document, 'visibilityState', { configurable: true, value: 'visible' })
    fetchIntegrationSession.mockResolvedValue({ ok: true, session: session() })
    const dispose = installIntegrationWatchers(router)
    document.dispatchEvent(new Event('visibilitychange'))
    await vi.waitFor(() => expect(fetchIntegrationSession).toHaveBeenCalledTimes(1))
    window.dispatchEvent(Object.assign(new Event('pageshow'), { persisted: true }))
    await vi.waitFor(() => expect(fetchIntegrationSession).toHaveBeenCalledTimes(2))
    window.dispatchEvent(Object.assign(new Event('pageshow'), { persisted: false }))
    await Promise.resolve()
    expect(fetchIntegrationSession).toHaveBeenCalledTimes(2)
    dispose()
    document.dispatchEvent(new Event('visibilitychange'))
    await Promise.resolve()
    expect(fetchIntegrationSession).toHaveBeenCalledTimes(2)
  })

  it('过期处理在没有可用文枢地址时降级为本地提示', () => {
    delete process.env.VUE_APP_COURSEWEAVE_URL
    expect(handleExpiredSession('已失效')).toBe(false)
    expect(integrationState).toMatchObject({ status: 'unavailable', message: '已失效' })
  })
})

describe('受保护游戏请求 401 处理', () => {
  it('明确联通上下文失效时联动返回文枢过期入口并清理本地状态', () => {
    login('7701')
    expect(handleIntegrationAuthFailure(route())).toBe(true)
    expect(navigation.redirectFullPage).toHaveBeenCalledWith('http://127.0.0.1:5173/login?camp=expired')
    expect(localStorage.getItem('user')).toBeNull()
  })

  it('已保存联通会话但 URL 无标记时仍联动退出', () => {
    login('7701')
    localStorage.setItem(INTEGRATION_SESSION_KEY, JSON.stringify(session()))
    expect(handleIntegrationAuthFailure(route({ query: { courseId: '1' } }))).toBe(true)
    expect(navigation.redirectFullPage).toHaveBeenCalledWith('http://127.0.0.1:5173/login?camp=expired')
  })

  it('没有明确联通上下文或未配置时保留原生营地处理', () => {
    login('7701')
    expect(handleIntegrationAuthFailure(route({ query: { courseId: '1' } }))).toBe(false)
    expect(navigation.redirectFullPage).not.toHaveBeenCalled()
    expect(localStorage.getItem('user')).not.toBeNull()

    delete process.env.VUE_APP_COURSEWEAVE_URL
    expect(handleIntegrationAuthFailure(route())).toBe(false)
    expect(navigation.redirectFullPage).not.toHaveBeenCalled()
  })
})
