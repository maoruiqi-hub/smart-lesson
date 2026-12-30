import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ElMessage } from 'element-plus'

type Handler = (value: any) => any

const axiosState = vi.hoisted(() => ({
  create: vi.fn(),
  requestFulfilled: undefined as Handler | undefined,
  requestRejected: undefined as Handler | undefined,
  responseFulfilled: undefined as Handler | undefined,
  responseRejected: undefined as Handler | undefined,
}))

vi.mock('axios', () => ({
  default: {
    create: axiosState.create,
  },
}))

vi.mock('element-plus', () => ({
  ElMessage: {
    error: vi.fn(),
  },
}))

async function loadRequestModule() {
  vi.resetModules()
  axiosState.requestFulfilled = undefined
  axiosState.requestRejected = undefined
  axiosState.responseFulfilled = undefined
  axiosState.responseRejected = undefined

  const instance = {
    interceptors: {
      request: {
        use: vi.fn((fulfilled: Handler, rejected: Handler) => {
          axiosState.requestFulfilled = fulfilled
          axiosState.requestRejected = rejected
        }),
      },
      response: {
        use: vi.fn((fulfilled: Handler, rejected: Handler) => {
          axiosState.responseFulfilled = fulfilled
          axiosState.responseRejected = rejected
        }),
      },
    },
  }
  axiosState.create.mockReset()
  axiosState.create.mockReturnValue(instance)

  await import('../src/api/request')
  return instance
}

describe('request interceptors', () => {
  beforeEach(() => {
    localStorage.clear()
    sessionStorage.clear()
    vi.clearAllMocks()
  })

  it('creates an axios instance and injects bearer tokens from storage', async () => {
    localStorage.setItem('token', 'local-token')
    const instance = await loadRequestModule()

    expect(axiosState.create).toHaveBeenCalledWith({ baseURL: '', timeout: 30000 })
    expect(instance.interceptors.request.use).toHaveBeenCalledOnce()
    expect(instance.interceptors.response.use).toHaveBeenCalledOnce()

    localStorage.setItem('token', 'local-token')
    expect(axiosState.requestFulfilled!({ headers: {} }).headers.Authorization).toBe('Bearer local-token')

    localStorage.clear()
    sessionStorage.setItem('token', 'session-token')
    await expect(axiosState.requestFulfilled!({ headers: {} })).rejects.toThrow('账号已切换')
    await loadRequestModule()
    expect(axiosState.requestFulfilled!({ headers: {} }).headers.Authorization).toBe('Bearer session-token')

    sessionStorage.clear()
    await loadRequestModule()
    expect(axiosState.requestFulfilled!({ headers: {} }).headers.Authorization).toBeUndefined()
  })

  it('normalizes successful backend envelopes and rejects business errors', async () => {
    await loadRequestModule()

    await expect(axiosState.requestRejected!(new Error('request failed'))).rejects.toThrow('request failed')

    expect(axiosState.responseFulfilled!({ config: {}, data: { code: 200, data: { id: 1 } } }))
      .toEqual({ code: 200, data: { id: 1 } })
    expect(axiosState.responseFulfilled!({ config: {}, data: { code: 0, data: 'ok' } }))
      .toEqual({ code: 0, data: 'ok' })
    const attachment = { config: { responseType: 'blob' }, data: new Blob(['report']) }
    expect(axiosState.responseFulfilled!(attachment)).toBe(attachment)

    await expect(axiosState.responseFulfilled!({
      data: { code: 400, message: 'bad request' },
      config: {},
    })).rejects.toThrow('bad request')
    expect(ElMessage.error).toHaveBeenCalledWith('bad request')

    vi.mocked(ElMessage.error).mockClear()
    await expect(axiosState.responseFulfilled!({
      data: { code: 400, message: 'hidden' },
      config: { skipGlobalErrorMessage: true },
    })).rejects.toThrow('hidden')
    expect(ElMessage.error).not.toHaveBeenCalled()
  })

  it('handles http errors and respects skipGlobalErrorMessage', async () => {
    await loadRequestModule()

    const skipped = { config: { skipGlobalErrorMessage: true }, response: { status: 500 } }
    await expect(axiosState.responseRejected!(skipped)).rejects.toBe(skipped)
    expect(ElMessage.error).not.toHaveBeenCalled()

    const customMessageError = { config: {}, response: { status: 400, data: { message: 'invalid' } } }
    await expect(axiosState.responseRejected!(customMessageError)).rejects.toBe(customMessageError)
    expect(ElMessage.error).toHaveBeenCalledWith('invalid')

    for (const status of [403, 404, 500, 502, 418]) {
      vi.mocked(ElMessage.error).mockClear()
      const error = { config: {}, response: { status, data: {} } }
      await expect(axiosState.responseRejected!(error)).rejects.toBe(error)
      expect(ElMessage.error).toHaveBeenCalledOnce()
      expect(ElMessage.error).toHaveBeenCalledWith(expect.any(String))
    }

    vi.mocked(ElMessage.error).mockClear()
    const networkError = { config: {}, response: undefined }
    await expect(axiosState.responseRejected!(networkError)).rejects.toBe(networkError)
    expect(ElMessage.error).toHaveBeenCalledOnce()
    expect(ElMessage.error).toHaveBeenCalledWith(expect.any(String))
  })

  it('clears auth storage on unauthorized responses', async () => {
    await loadRequestModule()
    localStorage.setItem('token', 'token')
    localStorage.setItem('user', '{}')
    sessionStorage.setItem('token', 'token')
    sessionStorage.setItem('user', '{}')

    const error = { config: {}, response: { status: 401, data: {} } }
    const consoleError = vi.spyOn(console, 'error').mockImplementation(() => undefined)
    try {
      await expect(axiosState.responseRejected!(error)).rejects.toBe(error)
    } finally {
      consoleError.mockRestore()
    }

    expect(localStorage.getItem('token')).toBeNull()
    expect(localStorage.getItem('user')).toBeNull()
    expect(sessionStorage.getItem('token')).toBeNull()
    expect(sessionStorage.getItem('user')).toBeNull()
  })

  it.each(['http', 'business'])('expires silent %s requests and clears both role scopes', async (kind) => {
    await loadRequestModule()
    sessionStorage.setItem('token', 'expired')
    sessionStorage.setItem('user', '{"id":71}')
    sessionStorage.setItem('teaching-scope-71', '学期|88')
    sessionStorage.setItem('wenshu-student-class', '{"userId":71,"classId":88}')
    const config = { skipGlobalErrorMessage: true, headers: { Authorization: 'Bearer expired' } }
    const consoleError = vi.spyOn(console, 'error').mockImplementation(() => undefined)
    try {
      const result = kind === 'business'
        ? axiosState.responseFulfilled!({ config, data: { code: 401 } })
        : axiosState.responseRejected!({ config, response: { status: 401 } })
      await expect(result).rejects.toBeDefined()
    } finally {
      consoleError.mockRestore()
    }
    expect(sessionStorage.getItem('token')).toBeNull()
    expect(sessionStorage.getItem('user')).toBeNull()
    expect(sessionStorage.getItem('teaching-scope-71')).toBeNull()
    expect(sessionStorage.getItem('wenshu-student-class')).toBeNull()
    expect(ElMessage.error).not.toHaveBeenCalled()
  })

  it('does not invalidate a new session on a late error from the previous account', async () => {
    await loadRequestModule()
    localStorage.setItem('token', 'current')
    const config = { headers: { Authorization: 'Bearer previous' } }
    const error = { config, response: { status: 401 } }
    await expect(axiosState.responseRejected!(error)).rejects.toBe(error)
    expect(localStorage.getItem('token')).toBe('current')
  })
})
