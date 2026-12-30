import axios from 'axios'

// 联通接口使用独立客户端，错误语义与游戏既有接口分开处理。
// 由游戏端 /practical-training 代理转发，浏览器同源携带 CAMP_SESSION Cookie。
const client = axios.create({
  baseURL: '/practical-training/api/integration',
  timeout: 10000,
  withCredentials: true,
  validateStatus: () => true
})

export const INTEGRATION_MESSAGES = Object.freeze({
  expired: '登录状态已失效，请返回文枢重新登录。',
  badRequest: '进入营地的请求参数有误，请返回文枢重新进入。',
  forbidden: '当前账号暂时无权进入营地，请返回文枢切换账号或班级。',
  forbiddenRole: '当前账号不是学生账号，无法进入营地。',
  notFound: '当前班级尚未绑定营地课程，请返回文枢工作区查看。',
  unavailable: '文枢服务暂时不可用，请稍后重试。',
  network: '网络连接中断，请检查网络后重试。',
  timeout: '连接超时，请检查网络后重试。',
  malformed: '文枢服务返回数据异常，请稍后重试。'
})

const fail = (kind, status, message) => ({ ok: false, kind, status, message })

function transportFailure(error) {
  const code = error?.code
  if (code === 'ECONNABORTED' || code === 'ETIMEDOUT') {
    return fail('unavailable', 0, INTEGRATION_MESSAGES.timeout)
  }
  return fail('unavailable', 0, INTEGRATION_MESSAGES.network)
}

function responseFailure(response) {
  const status = Number(response?.status) || 0
  const body = response?.data
  const payload = body && typeof body === 'object' && !Array.isArray(body) ? body : null
  const code = Number.isInteger(payload?.code) ? payload.code : null

  if (status === 200 && code === 200) return null
  if (status === 401 || code === 401) return fail('expired', status || code, INTEGRATION_MESSAGES.expired)
  if (status === 400 || code === 400) return fail('unavailable', status || code, INTEGRATION_MESSAGES.badRequest)
  if (status === 403 || code === 403) return fail('unavailable', status || code, INTEGRATION_MESSAGES.forbidden)
  if (status === 404 || code === 404) return fail('unavailable', status || code, INTEGRATION_MESSAGES.notFound)
  if (status === 503 || code === 503 || status >= 500 || (code !== null && code >= 500)) {
    return fail('unavailable', status || code || 503, INTEGRATION_MESSAGES.unavailable)
  }
  return fail('unavailable', status || code || 0, INTEGRATION_MESSAGES.malformed)
}

export function normalizeIntegrationSession(data) {
  if (!data || typeof data !== 'object' || Array.isArray(data)) return null
  if (data.role !== 'student') return null
  const studentNo = typeof data.studentNo === 'string' || typeof data.studentNo === 'number'
    ? String(data.studentNo).trim()
    : ''
  const courseCode = typeof data.courseCode === 'string' || typeof data.courseCode === 'number'
    ? String(data.courseCode).trim()
    : ''
  const classId = Number(data.classId)
  if (!studentNo || !courseCode || !Number.isInteger(classId) || classId <= 0) return null
  const userId = Number(data.userId)
  const courseId = Number(data.courseId)
  return {
    userId: Number.isInteger(userId) && userId > 0 ? userId : null,
    studentNo,
    name: typeof data.name === 'string' ? data.name : '',
    role: 'student',
    courseCode,
    courseName: typeof data.courseName === 'string' ? data.courseName : '',
    classId,
    courseId: Number.isInteger(courseId) && courseId > 0 ? courseId : null
  }
}

export async function fetchIntegrationSession() {
  let response
  try {
    response = await client.get('/session')
  } catch (error) {
    return transportFailure(error)
  }
  const failure = responseFailure(response)
  if (failure) return failure
  const data = response.data?.data
  if (data && typeof data === 'object' && data.role && data.role !== 'student') {
    return fail('unavailable', 403, INTEGRATION_MESSAGES.forbiddenRole)
  }
  const session = normalizeIntegrationSession(data)
  if (!session) return fail('unavailable', 200, INTEGRATION_MESSAGES.malformed)
  return { ok: true, session }
}

export async function endIntegrationSession() {
  let response
  try {
    response = await client.post('/logout')
  } catch (error) {
    return transportFailure(error)
  }
  const failure = responseFailure(response)
  if (failure) return failure
  return { ok: true }
}
