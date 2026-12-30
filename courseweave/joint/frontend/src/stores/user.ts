import { readonly } from 'vue'
import { authState as state, clearAuth, storedToken } from './authStorage'
import { login as loginApi, register as registerApi, getMe } from '../api/auth'
import { isCampEnabled, logoutCampSession } from '../api/camp'
import { setLoginNotice } from './loginNotice'
import type { LoginParams, RegisterParams, UserInfo } from '../api/auth'

function authStorage(remember = true) {
  return remember ? localStorage : sessionStorage
}

function setToken(token: string, remember = true) {
  state.token = token
  authStorage(remember).setItem('token', token)
}

function setUser(user: UserInfo, remember = true) {
  state.user = user
  authStorage(remember).setItem('user', JSON.stringify(user))
}

async function logoutCampForStudent(wasStudent: boolean) {
  if (!wasStudent || !isCampEnabled()) return true
  try {
    await logoutCampSession()
    return true
  } catch {
    return false
  }
}

async function login(params: LoginParams, remember = true, teacherOnly = false) {
  state.loading = true
  try {
    const res = await loginApi(params)
    if (teacherOnly && res.data.user.userType !== 'TEACHER') {
      throw new Error('这是学生账号，请使用教师工号登录。')
    }
    // A successful login may replace an earlier WenShu account whose in-memory
    // state is already gone; always clear the shared camp session best-effort.
    await logoutCampForStudent(true)
    clearAuth()
    setToken(res.data.token, remember)
    setUser(res.data.user, remember)
    return res.data.user
  } finally {
    state.loading = false
  }
}

async function register(params: RegisterParams) {
  state.loading = true
  try {
    const res = await registerApi(params)
    return res.data
  } finally {
    state.loading = false
  }
}

async function fetchUser() {
  const token = state.token
  if (!token) return null
  try {
    const res = await getMe()
    if (token !== storedToken()) return null
    setUser(res.data, Boolean(localStorage.getItem('token')))
    return res.data
  } catch {
    if (token === storedToken()) clearAuth()
    return null
  }
}

function logout() {
  const token = state.token
  const wasStudent = state.user?.userType === 'STUDENT'
  if (token && typeof window.fetch === 'function') {
    void window.fetch((import.meta.env.VITE_API_BASE_URL || '') + '/api/auth/logout', {
      method:'POST', headers: {Authorization:'Bearer ' + token}, keepalive:true,
    }).catch(() => undefined)
  }
  clearAuth()
  const finish = () => { window.location.href = '/login' }
  if (!wasStudent || !isCampEnabled()) {
    finish()
    return
  }
  // Invalidate the camp session before leaving the shared origin.
  void logoutCampSession().then(finish).catch(() => {
    setLoginNotice('星火营地会话注销失败，请稍后在营地重新退出或重试')
    finish()
  })
}

export function useUserStore() {
  return {
    state: readonly(state),
    login,
    register,
    fetchUser,
    logout,
    clearAuth,
  }
}
