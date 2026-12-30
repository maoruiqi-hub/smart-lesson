// Browser-same-origin client for the camp integration endpoints proxied by Vite.
// It deliberately has no interceptor shared with the WenShu account client: a
// normal binding error must never clear the WenShu login state.

export const CAMP_INTEGRATION_PATH = '/practical-training/api/integration'
export const CAMP_TIMEOUT_MS = 15000

export interface CampSession {
  userId: number
  studentNo: string
  name: string
  role: string
  courseCode: string
  courseName: string
  classId: number
  courseId: number
}

export type CampFailureKind = 'bad_request' | 'unauthorized' | 'forbidden' | 'not_found' | 'unavailable' | 'invalid'

const KIND_MESSAGES: Record<CampFailureKind, string> = {
  bad_request: '班级参数无效，请重新选择教学班',
  unauthorized: '文枢登录已失效，请重新登录',
  forbidden: '当前账号无权进入星火营地（仅限本班学生）',
  not_found: '本班尚未绑定星火营地学号，或课程记录缺失，请联系教师完成绑定',
  unavailable: '星火营地服务暂时不可用，请稍后重试',
  invalid: '星火营地返回了无法识别的响应',
}

function kindForStatus(status: number): CampFailureKind {
  if (status === 400) return 'bad_request'
  if (status === 401) return 'unauthorized'
  if (status === 403) return 'forbidden'
  if (status === 404) return 'not_found'
  return 'unavailable'
}

export class CampIntegrationError extends Error {
  readonly status: number
  readonly code: number
  readonly kind: CampFailureKind

  constructor(status: number, code: number, kind: CampFailureKind) {
    super(KIND_MESSAGES[kind])
    this.name = 'CampIntegrationError'
    this.status = status
    this.code = code
    this.kind = kind
  }
}

function errorForStatus(status: number, code: number) {
  return new CampIntegrationError(status, code, kindForStatus(status))
}

// Only the configured fixed origin is used. Credentials, query strings and
// arbitrary return addresses in the configuration or URL are never reused.
export function campBaseUrl() {
  const raw = String(import.meta.env.VITE_CAMP_URL || '').trim()
  if (!raw) return ''
  try {
    const url = new URL(raw)
    if (url.protocol !== 'http:' && url.protocol !== 'https:') return ''
    if (url.username || url.password) return ''
    return url.origin
  } catch {
    return ''
  }
}

export function isCampEnabled() {
  return campBaseUrl() !== ''
}

export function campDataCenterUrl(courseCode: string) {
  const base = campBaseUrl()
  if (!base || !courseCode) return ''
  return `${base}/data-center?courseId=${encodeURIComponent(courseCode)}&from=courseweave`
}

export function openCamp(session: Pick<CampSession, 'courseCode'>) {
  const url = campDataCenterUrl(session.courseCode)
  if (!url) return false
  window.location.href = url
  return true
}

async function campRequest<T>(
  method: 'GET' | 'POST',
  path: string,
  options: { token?: string; body?: unknown } = {},
): Promise<T> {
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), CAMP_TIMEOUT_MS)
  let response: Response
  try {
    const headers: Record<string, string> = {}
    if (options.token) headers.Authorization = `Bearer ${options.token}`
    if (options.body !== undefined) headers['Content-Type'] = 'application/json'
    response = await fetch(CAMP_INTEGRATION_PATH + path, {
      method,
      credentials: 'include',
      cache: 'no-store',
      headers,
      body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
      signal: controller.signal,
    })
  } catch {
    throw new CampIntegrationError(0, 0, 'unavailable')
  } finally {
    clearTimeout(timer)
  }

  let payload: unknown
  try {
    payload = await response.json()
  } catch {
    payload = undefined
  }
  const body = payload && typeof payload === 'object' ? payload as { code?: unknown; data?: unknown } : undefined
  const bodyCode = typeof body?.code === 'number' ? body.code : undefined
  const httpOk = response.ok
  if (!httpOk || bodyCode !== 200) {
    const status = !httpOk ? response.status : bodyCode ?? 0
    throw errorForStatus(status, bodyCode ?? 0)
  }
  if (!body || !('data' in body)) {
    throw new CampIntegrationError(response.status, bodyCode, 'invalid')
  }
  return body.data as T
}

function parseSession(data: unknown): CampSession {
  const value = data && typeof data === 'object' ? data as Record<string, unknown> : undefined
  if (!value ||
      typeof value.userId !== 'number' ||
      typeof value.classId !== 'number' ||
      typeof value.courseId !== 'number' ||
      typeof value.studentNo !== 'string' || !value.studentNo ||
      typeof value.courseCode !== 'string' || !value.courseCode ||
      typeof value.name !== 'string' ||
      typeof value.role !== 'string' ||
      typeof value.courseName !== 'string') {
    throw new CampIntegrationError(200, 200, 'invalid')
  }
  return {
    userId: value.userId,
    studentNo: value.studentNo,
    name: value.name,
    role: value.role,
    courseCode: value.courseCode,
    courseName: value.courseName,
    classId: value.classId,
    courseId: value.courseId,
  }
}

export async function postCampSession(token: string, classId: number): Promise<CampSession> {
  if (!Number.isSafeInteger(classId) || classId <= 0) {
    throw new CampIntegrationError(400, 400, 'bad_request')
  }
  if (!token) {
    throw new CampIntegrationError(401, 401, 'unauthorized')
  }
  const data = await campRequest<unknown>('POST', '/session', { token, body: { classId } })
  return parseSession(data)
}

export async function getCampSession(): Promise<CampSession> {
  const data = await campRequest<unknown>('GET', '/session')
  return parseSession(data)
}

export async function logoutCampSession(): Promise<void> {
  await campRequest<null>('POST', '/logout')
}
