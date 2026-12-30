import { beforeEach, describe, expect, it, vi } from 'vitest'

const { client, create } = vi.hoisted(() => {
  const client = { get: vi.fn(), post: vi.fn() }
  return { client, create: vi.fn(() => client) }
})
vi.mock('axios', () => ({ default: { create } }))

import {
  INTEGRATION_MESSAGES,
  endIntegrationSession,
  fetchIntegrationSession,
  normalizeIntegrationSession
} from '../api'

const okBody = {
  code: 200,
  message: 'success',
  data: {
    userId: 700001,
    studentNo: '7701',
    name: '演示同学',
    role: 'student',
    courseCode: '1',
    courseName: 'Python 序列基础',
    classId: 700,
    courseId: 700
  }
}

beforeEach(() => {
  client.get.mockReset()
  client.post.mockReset()
})

describe('联通接口客户端', () => {
  it('使用独立客户端并写入同源代理与 Cookie 配置', () => {
    expect(create).toHaveBeenCalledWith(expect.objectContaining({
      baseURL: '/practical-training/api/integration',
      withCredentials: true,
      validateStatus: expect.any(Function)
    }))
    expect(create.mock.calls[0][0].validateStatus(500)).toBe(true)
    expect(create.mock.calls[0][0].timeout).toBeGreaterThan(0)
  })

  it('GET /session 同时校验 HTTP 与业务 code 并规范化 DTO', async () => {
    client.get.mockResolvedValue({ status: 200, data: okBody })
    const result = await fetchIntegrationSession()
    expect(client.get).toHaveBeenCalledWith('/session')
    expect(result).toEqual({ ok: true, session: okBody.data })
  })

  it.each([
    [401, { code: 401, message: 'expired', data: null }, 'expired', INTEGRATION_MESSAGES.expired],
    [200, { code: 401, message: 'expired', data: null }, 'expired', INTEGRATION_MESSAGES.expired],
    [400, { code: 400, message: 'bad', data: null }, 'unavailable', INTEGRATION_MESSAGES.badRequest],
    [403, { code: 403, message: 'forbidden', data: null }, 'unavailable', INTEGRATION_MESSAGES.forbidden],
    [404, { code: 404, message: 'missing', data: null }, 'unavailable', INTEGRATION_MESSAGES.notFound],
    [503, { code: 503, message: 'down', data: null }, 'unavailable', INTEGRATION_MESSAGES.unavailable],
    [200, { code: 503, message: 'down', data: null }, 'unavailable', INTEGRATION_MESSAGES.unavailable],
    [500, { code: 500, message: 'boom', data: null }, 'unavailable', INTEGRATION_MESSAGES.unavailable],
    [503, { code: 200, message: 'success', data: okBody.data }, 'unavailable', INTEGRATION_MESSAGES.unavailable]
  ])('HTTP %i / code %j 归类本地可读错误', async (status, body, kind, message) => {
    client.get.mockResolvedValue({ status, data: body })
    const result = await fetchIntegrationSession()
    expect(result).toMatchObject({ ok: false, kind, message })
  })

  it('网络中断与超时给出可重试提示', async () => {
    client.get.mockRejectedValueOnce({ code: 'ERR_NETWORK' })
    expect(await fetchIntegrationSession()).toMatchObject({ ok: false, kind: 'unavailable', message: INTEGRATION_MESSAGES.network })
    client.get.mockRejectedValueOnce({ code: 'ECONNABORTED' })
    expect(await fetchIntegrationSession()).toMatchObject({ ok: false, kind: 'unavailable', message: INTEGRATION_MESSAGES.timeout })
  })

  it('拒绝非学生角色与不完整会话数据', async () => {
    client.get.mockResolvedValueOnce({ status: 200, data: { code: 200, data: { ...okBody.data, role: 'teacher' } } })
    expect(await fetchIntegrationSession()).toMatchObject({ ok: false, message: INTEGRATION_MESSAGES.forbiddenRole })
    for (const broken of [
      null,
      { ...okBody.data, studentNo: '' },
      { ...okBody.data, courseCode: '' },
      { ...okBody.data, classId: 0 },
      { ...okBody.data, classId: 'x' }
    ]) {
      client.get.mockResolvedValueOnce({ status: 200, data: { code: 200, data: broken } })
      expect(await fetchIntegrationSession()).toMatchObject({ ok: false, kind: 'unavailable', message: INTEGRATION_MESSAGES.malformed })
    }
  })

  it('POST /logout 仅接受 HTTP 200 与 code 200', async () => {
    client.post.mockResolvedValue({ status: 200, data: { code: 200, message: 'success', data: null } })
    expect(await endIntegrationSession()).toEqual({ ok: true })
    expect(client.post).toHaveBeenCalledWith('/logout')
    client.post.mockResolvedValueOnce({ status: 200, data: { code: 500, message: 'fail', data: null } })
    expect(await endIntegrationSession()).toMatchObject({ ok: false, kind: 'unavailable' })
    client.post.mockResolvedValueOnce({ status: 401, data: { code: 401, message: 'expired', data: null } })
    expect(await endIntegrationSession()).toMatchObject({ ok: false, kind: 'expired' })
    client.post.mockRejectedValueOnce({ code: 'ERR_NETWORK' })
    expect(await endIntegrationSession()).toMatchObject({ ok: false, message: INTEGRATION_MESSAGES.network })
  })

  it('规范化字符串/数字身份并拒绝非法字段', () => {
    expect(normalizeIntegrationSession({ ...okBody.data, userId: 0, courseId: 0 })).toMatchObject({
      userId: null,
      studentNo: '7701',
      classId: 700,
      courseId: null
    })
    expect(normalizeIntegrationSession({ ...okBody.data, studentNo: 7701, courseCode: 1 })).toMatchObject({
      studentNo: '7701',
      courseCode: '1'
    })
    expect(normalizeIntegrationSession([])).toBeNull()
    expect(normalizeIntegrationSession({ ...okBody.data, classId: 1.5 })).toBeNull()
  })
})
