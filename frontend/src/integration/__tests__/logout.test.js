import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const { apiPost, endIntegrationSession, navigation } = vi.hoisted(() => ({
  apiPost: vi.fn(),
  endIntegrationSession: vi.fn(),
  navigation: { redirectFullPage: vi.fn(), reloadPage: vi.fn() }
}))
vi.mock('axios', () => ({ default: { create: vi.fn(() => ({ get: vi.fn(), post: vi.fn() })) } }))
vi.mock('../../api', () => ({
  default: { post: apiPost },
  chooseTowerNodeOption: vi.fn(),
  getTowerNodeOptions: vi.fn(),
  generateTowerRun: vi.fn()
}))
vi.mock('../api', async importOriginal => {
  const actual = await importOriginal()
  return { ...actual, endIntegrationSession }
})
vi.mock('../navigation', () => navigation)

import { logout } from '../../student/tower/api'
import { INTEGRATION_SESSION_KEY, integrationState } from '../session'

const original = process.env.VUE_APP_COURSEWEAVE_URL
const storedSession = {
  userId: 700001,
  studentNo: '7701',
  name: '演示同学',
  role: 'student',
  courseCode: '1',
  courseName: 'Python 序列基础',
  classId: 700,
  courseId: 700
}
const makeRouter = () => ({ replace: vi.fn().mockResolvedValue() })

beforeEach(() => {
  localStorage.clear()
  sessionStorage.clear()
  integrationState.session = null
  apiPost.mockReset()
  endIntegrationSession.mockReset()
  navigation.redirectFullPage.mockReset()
  process.env.VUE_APP_COURSEWEAVE_URL = 'http://127.0.0.1:5173'
})

afterEach(() => {
  if (original === undefined) delete process.env.VUE_APP_COURSEWEAVE_URL
  else process.env.VUE_APP_COURSEWEAVE_URL = original
})

describe('营地退出', () => {
  it('未配置联通时保持原退出接口与营地登录页', async () => {
    delete process.env.VUE_APP_COURSEWEAVE_URL
    localStorage.setItem('user', JSON.stringify({ role: 'student', studentNo: '7701' }))
    localStorage.setItem('courseId', '1')
    apiPost.mockResolvedValue({ data: { code: 200, data: null } })
    const router = makeRouter()
    await logout(router)
    expect(apiPost).toHaveBeenCalledWith('/api/session/logout')
    expect(endIntegrationSession).not.toHaveBeenCalled()
    expect(localStorage.getItem('user')).toBeNull()
    expect(router.replace).toHaveBeenCalledWith('/login')
  })

  it('配置联通但没有明确上下文时走原生退出', async () => {
    localStorage.setItem('user', JSON.stringify({ role: 'student', studentNo: '7701' }))
    apiPost.mockResolvedValue({ data: { code: 200, data: null } })
    const router = makeRouter()
    await logout(router)
    expect(apiPost).toHaveBeenCalledWith('/api/session/logout')
    expect(endIntegrationSession).not.toHaveBeenCalled()
    expect(navigation.redirectFullPage).not.toHaveBeenCalled()
    expect(router.replace).toHaveBeenCalledWith('/login')
  })

  it('已建立联通会话时调用 POST /logout 清场后前往文枢固定退出路径', async () => {
    localStorage.setItem('user', JSON.stringify({ role: 'student', studentNo: '7701' }))
    localStorage.setItem('courseId', '1')
    localStorage.setItem(INTEGRATION_SESSION_KEY, JSON.stringify(storedSession))
    sessionStorage.setItem(JSON.stringify(['study', '7701', '1', 'work', 'T1']), '{"content":"草稿"}')
    endIntegrationSession.mockResolvedValue({ ok: true })
    const router = makeRouter()
    await logout(router)
    expect(endIntegrationSession).toHaveBeenCalledTimes(1)
    expect(apiPost).not.toHaveBeenCalled()
    expect(localStorage.getItem('user')).toBeNull()
    expect(localStorage.getItem('courseId')).toBeNull()
    expect(localStorage.getItem(INTEGRATION_SESSION_KEY)).toBeNull()
    expect(sessionStorage.getItem(JSON.stringify(['study', '7701', '1', 'work', 'T1']))).toBeNull()
    expect(navigation.redirectFullPage).toHaveBeenCalledWith('http://127.0.0.1:5173/login?camp=logout')
    expect(router.replace).not.toHaveBeenCalled()
  })

  it('联通退出失败时抛出可读错误并保留本地登录态与联通标记', async () => {
    localStorage.setItem('user', JSON.stringify({ role: 'student', studentNo: '7701' }))
    localStorage.setItem(INTEGRATION_SESSION_KEY, JSON.stringify(storedSession))
    endIntegrationSession.mockResolvedValue({ ok: false, kind: 'unavailable', message: '文枢服务暂时不可用，请稍后重试。' })
    await expect(logout(makeRouter())).rejects.toThrow('文枢服务暂时不可用，请稍后重试。')
    expect(localStorage.getItem('user')).not.toBeNull()
    expect(localStorage.getItem(INTEGRATION_SESSION_KEY)).not.toBeNull()
    expect(navigation.redirectFullPage).not.toHaveBeenCalled()
  })
})
