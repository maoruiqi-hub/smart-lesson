import { reactive } from 'vue'
import {
  CampIntegrationError,
  isCampEnabled,
  logoutCampSession,
  postCampSession,
  type CampSession,
} from '../api/camp'
import { expireSession, storedToken } from './authStorage'
import { setLoginNotice } from './loginNotice'
import { currentClass, refreshStudentClasses, selectStudentClass, studentScope } from './studentClass'

export type CampBridgeReason =
  | 'disabled'
  | 'cancelled'
  | 'no-class'
  | 'no-classes'
  | 'classes-failed'
  | 'unbound'
  | 'forbidden'
  | 'bad-request'
  | 'unavailable'
  | 'unauthorized'
  | 'invalid'

type CampFailureResult = { ok: false; reason: CampBridgeReason; message: string }

export type CampEntryResult =
  | { ok: true; session: CampSession }
  | CampFailureResult

export type CampBridgeStatus = 'idle' | 'connecting' | 'connected' | 'failed'

export const campBridge = reactive({
  enabled: false,
  status: 'idle' as CampBridgeStatus,
  reason: '' as CampBridgeReason | '',
  message: '',
  session: null as CampSession | null,
  autoEnter: false,
})

const REASON_MESSAGES: Record<Exclude<CampBridgeReason, 'disabled' | 'cancelled'>, string> = {
  'no-class': '请先选择教学班后再进入星火营地',
  'no-classes': '尚未加入教学班，无法进入星火营地',
  'classes-failed': '未能获取教学班信息，请稍后重试',
  unbound: '本班尚未绑定星火营地学号，或课程记录缺失，请联系教师完成绑定',
  forbidden: '当前账号无权进入星火营地（仅限本班学生）',
  'bad-request': '所选教学班无效或不可用，请重新选择教学班',
  unavailable: '星火营地服务暂时不可用，请稍后重试',
  unauthorized: '文枢登录已失效，请重新登录',
  invalid: '星火营地返回了无法识别的响应',
}

const FAILURE_REASONS = new Set<CampBridgeReason>([
  'no-class', 'no-classes', 'classes-failed', 'unbound', 'forbidden',
  'bad-request', 'unavailable', 'unauthorized', 'invalid',
])

let generation = 0

export function syncCampEnabled() {
  campBridge.enabled = isCampEnabled()
  return campBridge.enabled
}

export function resetCampBridge() {
  ++generation
  Object.assign(campBridge, {
    enabled: isCampEnabled(),
    status: 'idle',
    reason: '',
    message: '',
    session: null,
    autoEnter: false,
  })
}

function fail(reason: CampBridgeReason): CampFailureResult {
  if (!FAILURE_REASONS.has(reason)) return { ok: false, reason, message: '' }
  const message = REASON_MESSAGES[reason as keyof typeof REASON_MESSAGES]
  campBridge.status = 'failed'
  campBridge.reason = reason
  campBridge.message = message
  campBridge.session = null
  return { ok: false, reason, message }
}

export function setCampReason(reason: Exclude<CampBridgeReason, 'disabled' | 'cancelled'>): CampEntryResult {
  campBridge.enabled = isCampEnabled()
  if (!campBridge.enabled) return { ok: false, reason: 'disabled', message: '' }
  return fail(reason)
}

function reasonForError(error: CampIntegrationError): CampBridgeReason {
  switch (error.kind) {
    case 'bad_request': return 'bad-request'
    case 'unauthorized': return 'unauthorized'
    case 'forbidden': return 'forbidden'
    case 'not_found': return 'unbound'
    case 'invalid': return 'invalid'
    default: return 'unavailable'
  }
}

export async function connectCamp(classId: number, token = storedToken()): Promise<CampEntryResult> {
  campBridge.enabled = isCampEnabled()
  if (!campBridge.enabled) return { ok: false, reason: 'disabled', message: '' }
  if (!token) {
    const result = fail('unauthorized')
    expireSession()
    return result
  }
  const ticket = ++generation
  campBridge.status = 'connecting'
  campBridge.reason = ''
  campBridge.message = ''
  try {
    const session = await postCampSession(token, classId)
    if (ticket !== generation || storedToken() !== token) {
      return { ok: false, reason: 'cancelled', message: '' }
    }
    campBridge.status = 'connected'
    campBridge.reason = ''
    campBridge.message = ''
    campBridge.session = session
    campBridge.autoEnter = false
    return { ok: true, session }
  } catch (err) {
    if (ticket !== generation || storedToken() !== token) {
      return { ok: false, reason: 'cancelled', message: '' }
    }
    const error = err instanceof CampIntegrationError
      ? err
      : new CampIntegrationError(0, 0, 'unavailable')
    const result = fail(reasonForError(error))
    if (result.reason === 'unauthorized') {
      setLoginNotice(result.message)
      expireSession(`Bearer ${token}`)
    }
    return result
  }
}

async function exchangeCurrentClass(): Promise<CampEntryResult> {
  campBridge.enabled = isCampEnabled()
  if (!campBridge.enabled) return { ok: false, reason: 'disabled', message: '' }
  if (!studentScope.ready || studentScope.failed) {
    await refreshStudentClasses()
  }
  if (studentScope.failed) return fail('classes-failed')
  if (!studentScope.classes.length) return fail('no-classes')
  const classId = studentScope.classId
  if (!classId || !currentClass.value) return fail('no-class')
  return connectCamp(classId, storedToken())
}

export async function retryCampEntry(): Promise<CampEntryResult> {
  return exchangeCurrentClass()
}

export async function returnToCamp(): Promise<CampEntryResult> {
  return exchangeCurrentClass()
}

export async function logoutCampBestEffort(): Promise<boolean> {
  campBridge.enabled = isCampEnabled()
  if (!campBridge.enabled) return true
  try {
    await logoutCampSession()
    campBridge.session = null
    campBridge.status = 'idle'
    campBridge.reason = ''
    campBridge.message = ''
    return true
  } catch {
    campBridge.session = null
    return false
  }
}

// Apply a camp-originated WenShu link (?from=camp&classId=...) after the
// caller has refreshed the student's own classes.
export async function syncCampReturn(
  requestedClass: number | undefined,
  previousClass: number | undefined,
): Promise<CampEntryResult | null> {
  campBridge.enabled = isCampEnabled()
  if (!campBridge.enabled) return null
  // Fallback workspace links may omit classId when no bound session is known;
  // keep the current selection instead of reporting an invalid class.
  if (requestedClass === undefined) return null
  if (!requestedClass || !studentScope.classes.some(c => c.id === requestedClass)) {
    return fail('bad-request')
  }
  if (previousClass !== undefined && previousClass !== requestedClass) {
    await logoutCampBestEffort()
    if (studentScope.classId !== requestedClass) selectStudentClass(requestedClass)
    return connectCamp(requestedClass, storedToken())
  }
  if (studentScope.classId !== requestedClass) selectStudentClass(requestedClass)
  return null
}

export async function switchCampClass(
  classId: number,
  previousClass: number | undefined,
): Promise<CampEntryResult | null> {
  campBridge.enabled = isCampEnabled()
  if (!campBridge.enabled) {
    selectStudentClass(classId)
    return null
  }
  if (!studentScope.classes.some(c => c.id === classId)) {
    return fail('bad-request')
  }
  if (previousClass !== undefined && previousClass !== classId) {
    await logoutCampBestEffort()
  }
  selectStudentClass(classId)
  const result = await connectCamp(classId, storedToken())
  if (!result.ok) campBridge.autoEnter = false
  return result
}
