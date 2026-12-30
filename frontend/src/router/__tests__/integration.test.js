import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const { client, navigation } = vi.hoisted(() => ({
  client: { get: vi.fn(), post: vi.fn() },
  navigation: { redirectFullPage: vi.fn(), reloadPage: vi.fn() }
}))
vi.mock('axios', () => ({ default: { create: vi.fn(() => client) } }))
vi.mock('../../integration/navigation', () => navigation)

import router from '../index'
import { INTEGRATION_SESSION_KEY, integrationState } from '../../integration/session'

const original = process.env.VUE_APP_COURSEWEAVE_URL
const session = {
  userId: 700001,
  studentNo: '7701',
  name: '演示同学',
  role: 'student',
  courseCode: '1',
  courseName: 'Python 序列基础',
  classId: 700,
  courseId: 700
}

beforeEach(async () => {
  localStorage.clear()
  sessionStorage.clear()
  integrationState.status = 'idle'
  integrationState.message = ''
  integrationState.session = null
  client.get.mockReset()
  navigation.redirectFullPage.mockReset()
  process.env.VUE_APP_COURSEWEAVE_URL = 'http://127.0.0.1:5173'
  await router.replace('/integration-unavailable')
})

afterEach(() => {
  if (original === undefined) delete process.env.VUE_APP_COURSEWEAVE_URL
  else process.env.VUE_APP_COURSEWEAVE_URL = original
})

describe('路由联通接线', () => {
  it('先恢复 GET /session 写入身份与课程，再执行既有导航', async () => {
    client.get.mockResolvedValue({ status: 200, data: { code: 200, message: 'success', data: session } })
    await router.push('/data-center?courseId=1&from=courseweave')
    expect(router.currentRoute.value.name).toBe('DataCenter')
    expect(client.get).toHaveBeenCalledWith('/session')
    expect(JSON.parse(localStorage.getItem('user'))).toMatchObject({ studentNo: '7701', name: '演示同学' })
    expect(localStorage.getItem('courseId')).toBe('1')
    expect(localStorage.getItem('courseStudentNo')).toBe('7701')
    expect(JSON.parse(localStorage.getItem(INTEGRATION_SESSION_KEY))).toMatchObject({ classId: 700 })
  })

  it('明确上下文中会话过期时中止导航并返回文枢过期入口', async () => {
    localStorage.setItem('user', JSON.stringify({ role: 'student', studentNo: '7701' }))
    client.get.mockResolvedValue({ status: 401, data: { code: 401, message: 'expired', data: null } })
    await router.push('/data-center?courseId=1&from=courseweave')
    expect(navigation.redirectFullPage).toHaveBeenCalledWith('http://127.0.0.1:5173/login?camp=expired')
    expect(router.currentRoute.value.name).toBe('IntegrationUnavailable')
    expect(localStorage.getItem('user')).toBeNull()
  })

  it('明确上下文中服务不可用时进入可重试提示页而非登录页', async () => {
    client.get.mockResolvedValue({ status: 503, data: { code: 503, message: 'down', data: null } })
    await router.push('/data-center?courseId=1&from=courseweave')
    expect(router.currentRoute.value.name).toBe('IntegrationUnavailable')
    expect(integrationState.status).toBe('unavailable')
    expect(integrationState.message).toBe('文枢服务暂时不可用，请稍后重试。')
    expect(navigation.redirectFullPage).not.toHaveBeenCalled()
  })

  it('默认关闭联通时不请求接口，保持营地原生导航', async () => {
    delete process.env.VUE_APP_COURSEWEAVE_URL
    localStorage.setItem('user', JSON.stringify({ role: 'student', studentNo: '7701' }))
    localStorage.setItem('courseId', '1')
    localStorage.setItem('courseStudentNo', '7701')
    await router.push('/data-center?courseId=1')
    expect(router.currentRoute.value.name).toBe('DataCenter')
    expect(client.get).not.toHaveBeenCalled()
  })
})
