import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import {
  CampIntegrationError,
  campBaseUrl,
  campDataCenterUrl,
  getCampSession,
  isCampEnabled,
  logoutCampSession,
  postCampSession,
} from '../src/api/camp'

const fetchMock = vi.fn()

const session = {
  userId: 700001,
  studentNo: '7701',
  name: '演示同学',
  role: 'student',
  courseCode: '1',
  courseName: 'Python 序列基础',
  classId: 700,
  courseId: 700,
}

function reply(status: number, body: unknown) {
  fetchMock.mockResolvedValueOnce({
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
  })
}

async function failure(promise: Promise<unknown>) {
  const error = await promise.catch((err) => err)
  expect(error).toBeInstanceOf(CampIntegrationError)
  return error as CampIntegrationError
}

describe('camp integration client', () => {
  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
    vi.stubEnv('VITE_CAMP_URL', 'http://127.0.0.1:3000/')
  })

  afterEach(() => {
    vi.unstubAllEnvs()
    vi.unstubAllGlobals()
  })

  it('enables only for a fixed http(s) origin and builds the data-center link', () => {
    expect(isCampEnabled()).toBe(true)
    expect(campBaseUrl()).toBe('http://127.0.0.1:3000')
    expect(campDataCenterUrl('1')).toBe('http://127.0.0.1:3000/data-center?courseId=1&from=courseweave')
    expect(campDataCenterUrl('A B')).toBe('http://127.0.0.1:3000/data-center?courseId=A%20B&from=courseweave')

    vi.stubEnv('VITE_CAMP_URL', '')
    expect(isCampEnabled()).toBe(false)
    expect(campDataCenterUrl('1')).toBe('')
    vi.stubEnv('VITE_CAMP_URL', 'ftp://127.0.0.1:3000')
    expect(isCampEnabled()).toBe(false)
    vi.stubEnv('VITE_CAMP_URL', 'http://user:secret@127.0.0.1:3000')
    expect(isCampEnabled()).toBe(false)
    vi.stubEnv('VITE_CAMP_URL', 'http://127.0.0.1:3000/some/path?next=http://evil.test')
    expect(campBaseUrl()).toBe('http://127.0.0.1:3000')
  })

  it('creates a session with the WenShu bearer token and positive classId', async () => {
    reply(200, { code: 200, message: 'success', data: session })

    await expect(postCampSession('wen-token', 700)).resolves.toEqual(session)

    expect(fetchMock).toHaveBeenCalledWith('/practical-training/api/integration/session', {
      method: 'POST',
      credentials: 'include',
      cache: 'no-store',
      headers: { Authorization: 'Bearer wen-token', 'Content-Type': 'application/json' },
      body: '{"classId":700}',
      signal: expect.any(AbortSignal),
    })
  })

  it('restores and logs out with the camp session cookie only', async () => {
    reply(200, { code: 200, message: 'success', data: session })
    await expect(getCampSession()).resolves.toEqual(session)
    expect(fetchMock).toHaveBeenLastCalledWith('/practical-training/api/integration/session', {
      method: 'GET',
      credentials: 'include',
      cache: 'no-store',
      headers: {},
      body: undefined,
      signal: expect.any(AbortSignal),
    })

    reply(200, { code: 200, message: 'success', data: null })
    await expect(logoutCampSession()).resolves.toBeUndefined()
    expect(fetchMock).toHaveBeenLastCalledWith('/practical-training/api/integration/logout', {
      method: 'POST',
      credentials: 'include',
      cache: 'no-store',
      headers: {},
      body: undefined,
      signal: expect.any(AbortSignal),
    })
  })

  it('rejects invalid input before making a request', async () => {
    await expect(failure(postCampSession('token', 0))).resolves.toMatchObject({ status: 400, kind: 'bad_request' })
    await expect(failure(postCampSession('token', 1.5))).resolves.toMatchObject({ status: 400, kind: 'bad_request' })
    await expect(failure(postCampSession('', 700))).resolves.toMatchObject({ status: 401, kind: 'unauthorized' })
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('maps HTTP and business codes to local readable errors', async () => {
    reply(404, { code: 404, message: 'not found', data: null })
    const unbound = await failure(postCampSession('token', 700))
    expect(unbound).toMatchObject({ status: 404, code: 404, kind: 'not_found' })
    expect(unbound.message).toContain('尚未绑定')

    reply(200, { code: 403, message: 'forbidden', data: null })
    await expect(failure(postCampSession('token', 700))).resolves.toMatchObject({
      status: 403, code: 403, kind: 'forbidden', message: expect.stringContaining('无权'),
    })

    reply(200, { code: 401, message: 'expired', data: null })
    await expect(failure(getCampSession())).resolves.toMatchObject({
      status: 401, code: 401, kind: 'unauthorized', message: expect.stringContaining('登录已失效'),
    })

    reply(503, { code: 503, message: 'down', data: null })
    await expect(failure(postCampSession('token', 700))).resolves.toMatchObject({
      status: 503, code: 503, kind: 'unavailable', message: expect.stringContaining('暂时不可用'),
    })

    reply(500, { code: 500, message: 'boom', data: null })
    await expect(failure(getCampSession())).resolves.toMatchObject({ kind: 'unavailable' })

    reply(200, { code: 503, data: null })
    await expect(failure(logoutCampSession())).resolves.toMatchObject({ status: 503, kind: 'unavailable' })
  })

  it('treats transport failures, redirects and malformed bodies as readable errors', async () => {
    fetchMock.mockRejectedValueOnce(new TypeError('network down'))
    await expect(failure(postCampSession('token', 700))).resolves.toMatchObject({ status: 0, kind: 'unavailable' })

    fetchMock.mockResolvedValueOnce({ ok: true, status: 200, json: async () => { throw new Error('html') } })
    await expect(failure(getCampSession())).resolves.toMatchObject({ kind: 'unavailable' })

    reply(200, { message: 'missing code', data: session })
    await expect(failure(getCampSession())).resolves.toMatchObject({ kind: 'unavailable' })

    reply(200, { code: 200, data: { ...session, studentNo: '' } })
    await expect(failure(getCampSession())).resolves.toMatchObject({ kind: 'invalid' })

    reply(200, { code: 200, data: null })
    await expect(failure(postCampSession('token', 700))).resolves.toMatchObject({ kind: 'invalid' })
  })

  it('configures the Vite proxy for the integration prefix without rewriting', async () => {
    vi.resetModules()
    const { default: config } = await import('../vite.config')
    const proxy = (config as { server?: { proxy?: Record<string, unknown> } }).server?.proxy || {}
    expect(proxy['/practical-training/api/integration']).toEqual({
      target: expect.stringMatching(/^http:\/\/127\.0\.0\.1:\d+$/),
      changeOrigin: false,
    })
  })
})
