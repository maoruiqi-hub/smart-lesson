import { reactive } from 'vue'
import type { UserInfo } from '../api/auth'

export const studentClassKey = 'wenshu-student-class'

export function storedToken() {
  return localStorage.getItem('token') || sessionStorage.getItem('token') || ''
}

function storedUser(storage: Storage): UserInfo | null {
  try {
    return JSON.parse(storage.getItem('user') || 'null')
  } catch {
    return null
  }
}

export const authState = reactive({
  token: storedToken(),
  user: storedUser(localStorage.getItem('token') ? localStorage : sessionStorage),
  loading: false,
})

export function clearAuth() {
  for (const storage of [localStorage, sessionStorage]) {
    const user = storedUser(storage)
    if (user?.id) sessionStorage.removeItem('teaching-scope-' + user.id)
    storage.removeItem('token')
    storage.removeItem('user')
  }
  sessionStorage.removeItem(studentClassKey)
  sessionStorage.removeItem('student-home-ai-reply')
  authState.token = ''
  authState.user = null
}

export function expireSession(sentAuthorization?: unknown) {
  // Ignore late responses from the previous session after another login.
  if (sentAuthorization && sentAuthorization !== 'Bearer ' + storedToken()) return
  clearAuth()
  if (window.location.pathname !== '/login') window.location.reload() // The route guard carries only allowed parameters to login.
}
