import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { LoginParams, RegisterParams, UserInfo } from '../src/api/auth'

const authMock = vi.hoisted(() => ({
  login: vi.fn(),
  register: vi.fn(),
  getMe: vi.fn(),
}))

vi.mock('../src/api/auth', () => ({
  login: authMock.login,
  register: authMock.register,
  getMe: authMock.getMe,
}))

const user: UserInfo = {
  id: 1,
  username: 'alice',
  realName: 'Alice',
  userType: 'STUDENT',
  email: 'alice@example.com',
  avatarUrl: '/avatar.png',
  profile: { studentNo: 's001' },
}

async function loadStore() {
  vi.resetModules()
  return import('../src/stores/user')
}

describe('useUserStore', () => {
  beforeEach(() => {
    localStorage.clear()
    sessionStorage.clear()
    vi.clearAllMocks()
    window.history.pushState({}, '', '/')
  })

  it('keeps the existing session when a student signs in at the teacher entry', async () => {
    sessionStorage.setItem('token', 'existing')
    sessionStorage.setItem('user', JSON.stringify(user))
    const store = (await loadStore()).useUserStore()
    authMock.login.mockResolvedValue({data: {token:'other', user}})
    await expect(store.login({username:'alice', password:'pw'}, true, true)).rejects.toThrow('教师工号')
    expect(sessionStorage.getItem('token')).toBe('existing')
    expect(localStorage.getItem('token')).toBeNull()
    expect(store.state.token).toBe('existing')
  })

  it('initializes auth state from persistent storage', async () => {
    localStorage.setItem('token', 'local-token')
    localStorage.setItem('user', JSON.stringify(user))

    const { useUserStore } = await loadStore()
    const store = useUserStore()

    expect(store.state.token).toBe('local-token')
    expect(store.state.user).toEqual(user)
  })

  it('logs in and stores remembered users in localStorage', async () => {
    const { useUserStore } = await loadStore()
    const store = useUserStore()
    const params: LoginParams = { username: 'alice', password: 'pw' }
    authMock.login.mockResolvedValue({ data: { token: 'token-1', user } })

    await expect(store.login(params, true)).resolves.toEqual(user)

    expect(authMock.login).toHaveBeenCalledWith(params)
    expect(localStorage.getItem('token')).toBe('token-1')
    expect(localStorage.getItem('user')).toBe(JSON.stringify(user))
    expect(sessionStorage.getItem('token')).toBeNull()
    expect(store.state.loading).toBe(false)
  })

  it('logs in and stores non-remembered users in sessionStorage', async () => {
    const { useUserStore } = await loadStore()
    const store = useUserStore()
    authMock.login.mockResolvedValue({ data: { token: 'token-2', user } })

    await store.login({ username: 'alice', password: 'pw' }, false)

    expect(sessionStorage.getItem('token')).toBe('token-2')
    expect(sessionStorage.getItem('user')).toBe(JSON.stringify(user))
    expect(localStorage.getItem('token')).toBeNull()
    expect(store.state.loading).toBe(false)
  })

  it('resets loading after failed login and register calls', async () => {
    const { useUserStore } = await loadStore()
    const store = useUserStore()
    authMock.login.mockRejectedValueOnce(new Error('bad credentials'))
    authMock.register.mockRejectedValueOnce(new Error('duplicate'))

    await expect(store.login({ username: 'alice', password: 'bad' })).rejects.toThrow('bad credentials')
    expect(store.state.loading).toBe(false)

    const registerParams: RegisterParams = {
      userType: 'STUDENT',
      school: 'NEU',
      studentNo: 's001',
      email: 'alice@example.com',
      code: '482910',
      password: 'pw',
      confirmPassword: 'pw',
    }
    await expect(store.register(registerParams)).rejects.toThrow('duplicate')
    expect(authMock.register).toHaveBeenCalledWith(registerParams)
    expect(store.state.loading).toBe(false)
  })

  it('registers users and returns backend data without mutating auth state', async () => {
    const { useUserStore } = await loadStore()
    const store = useUserStore()
    const data = { token: 'new-token', user }
    authMock.register.mockResolvedValue({ data })

    await expect(store.register({
      userType: 'STUDENT',
      school: 'NEU',
      studentNo: 's001',
      email: 'alice@example.com',
      code: '482910',
      password: 'pw',
      confirmPassword: 'pw',
    })).resolves.toEqual(data)

    expect(store.state.token).toBe('')
    expect(store.state.user).toBeNull()
    expect(store.state.loading).toBe(false)
  })

  it('fetches current users and clears auth when refresh fails', async () => {
    const { useUserStore } = await loadStore()
    let store = useUserStore()

    await expect(store.fetchUser()).resolves.toBeNull()
    expect(authMock.getMe).not.toHaveBeenCalled()

    localStorage.setItem('token', 'token')
    localStorage.setItem('user', JSON.stringify(user))
    const reloaded = await loadStore()
    store = reloaded.useUserStore()
    const updated = { ...user, realName: 'Alice Updated' }
    authMock.getMe.mockResolvedValueOnce({ data: updated })

    await expect(store.fetchUser()).resolves.toEqual(updated)
    expect(localStorage.getItem('user')).toBe(JSON.stringify(updated))

    authMock.getMe.mockRejectedValueOnce(new Error('expired'))
    await expect(store.fetchUser()).resolves.toBeNull()
    expect(localStorage.getItem('token')).toBeNull()
    expect(sessionStorage.getItem('token')).toBeNull()
    expect(store.state.user).toBeNull()
  })

  it('clears auth on demand and during logout', async () => {
    localStorage.setItem('token', 'token')
    localStorage.setItem('user', JSON.stringify(user))

    const { useUserStore } = await loadStore()
    const store = useUserStore()

    store.clearAuth()
    expect(store.state.token).toBe('')
    expect(store.state.user).toBeNull()
    expect(localStorage.getItem('token')).toBeNull()

    localStorage.setItem('token', 'token')
    localStorage.setItem('user', JSON.stringify(user))
    const consoleError = vi.spyOn(console, 'error').mockImplementation(() => undefined)
    try {
      store.logout()
    } finally {
      consoleError.mockRestore()
    }
    expect(localStorage.getItem('token')).toBeNull()
    expect(localStorage.getItem('user')).toBeNull()
  })
})
