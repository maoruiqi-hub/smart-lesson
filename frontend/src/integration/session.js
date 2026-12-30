import { reactive } from 'vue'
import {
  clearCourse,
  clearIdentity,
  clearStudentDrafts,
  getCurrentUser,
  getStudentId,
  rememberCourse
} from '../utils/authContext'
import { INTEGRATION_MESSAGES, fetchIntegrationSession, normalizeIntegrationSession } from './api'
import { isIntegrationEnabled } from './config'

export const INTEGRATION_SESSION_KEY = 'camp.courseweave.session'

export const integrationState = reactive({
  status: 'idle',
  message: '',
  session: null
})

function readStored() {
  try {
    const raw = localStorage.getItem(INTEGRATION_SESSION_KEY)
    if (!raw) return null
    return normalizeIntegrationSession(JSON.parse(raw))
  } catch {
    return null
  }
}

function writeStored(session) {
  try {
    localStorage.setItem(INTEGRATION_SESSION_KEY, JSON.stringify(session))
  } catch { /* 存储不可用时仍可在本次导航内使用服务端返回的身份。 */ }
}

function clearUserState() {
  clearIdentity()
  clearStudentDrafts()
  clearCourse()
  try {
    localStorage.removeItem('tower.goal.changed')
    for (const key of Object.keys(sessionStorage)) {
      if (key.startsWith('hall:')) sessionStorage.removeItem(key)
    }
  } catch { /* 存储不可用时忽略临时状态清理。 */ }
}

export function getIntegrationSession() {
  return readStored()
}

// 只有明确从文枢进入（URL 标记或已建立的联通会话）才应用联动退出与过期跳转，
// 避免影响营地原生登录与既有存档。
export function hasExplicitIntegrationContext(route) {
  if (!isIntegrationEnabled()) return false
  const from = route?.query?.from
  if (from === 'courseweave' || (Array.isArray(from) && from.includes('courseweave'))) return true
  return Boolean(readStored())
}

export function applyIntegrationSession(rawSession) {
  const next = normalizeIntegrationSession(rawSession)
  if (!next) return { switched: false, session: null }
  const previous = readStored()
  const existingUser = getCurrentUser()
  const existingStudentNo = getStudentId(existingUser)
  const switchedStudent = Boolean(existingStudentNo && existingStudentNo !== next.studentNo)
  const switchedBinding = Boolean(previous && (
    previous.studentNo !== next.studentNo ||
    (previous.userId && next.userId && previous.userId !== next.userId)
  ))
  const switchedRole = Boolean(existingUser?.role && existingUser.role !== 'student')
  const switched = switchedStudent || switchedBinding || switchedRole
  if (switched) clearUserState()

  const user = { role: 'student', studentNo: next.studentNo, name: next.name || next.studentNo }
  if (next.userId) user.userId = next.userId
  try {
    localStorage.setItem('user', JSON.stringify(user))
  } catch { /* 存储不可用时仍复用内存中的会话状态。 */ }
  rememberCourse({ courseCode: next.courseCode, courseName: next.courseName }, user)
  writeStored(next)
  integrationState.session = next
  return { switched, session: next }
}

export function clearIntegrationState() {
  clearUserState()
  try {
    localStorage.removeItem(INTEGRATION_SESSION_KEY)
  } catch { /* 忽略存储清理失败。 */ }
  integrationState.session = null
  integrationState.status = 'idle'
  integrationState.message = ''
}

// 本地登录成功后只解除旧联通标记与提示，不清理同用户已有草稿；
// 残留的联通标记会让后续路由守卫把本地会话误判为文枢过期。
export function forgetIntegrationSession() {
  try {
    localStorage.removeItem(INTEGRATION_SESSION_KEY)
  } catch { /* 存储不可用时没有可清理的联通标记。 */ }
  integrationState.session = null
  integrationState.status = 'idle'
  integrationState.message = ''
}

export async function restoreIntegrationSession() {
  if (!isIntegrationEnabled()) return { status: 'disabled' }
  const result = await fetchIntegrationSession()
  if (result.ok) {
    const applied = applyIntegrationSession(result.session)
    if (!applied.session) {
      return { status: 'unavailable', message: INTEGRATION_MESSAGES.malformed }
    }
    return { status: 'ready', session: applied.session, switched: applied.switched }
  }
  if (result.kind === 'expired') return { status: 'expired', message: result.message }
  return { status: 'unavailable', message: result.message, statusCode: result.status }
}
