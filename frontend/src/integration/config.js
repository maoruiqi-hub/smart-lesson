// 文枢与星火营地联合演示的固定入口配置。
// 只有配置了 VUE_APP_COURSEWEAVE_URL 才启用联通入口；默认关闭时保留各自登录和导航。

export const COURSEWEAVE_ROUTES = Object.freeze({
  tasks: '/student/tasks',
  grades: '/student/grades',
  workspace: '/student/home'
})

export function courseweaveUrl() {
  const raw = String(process.env.VUE_APP_COURSEWEAVE_URL || '').trim()
  if (!raw) return ''
  try {
    const parsed = new URL(raw)
    if (!['http:', 'https:'].includes(parsed.protocol) || !parsed.host) return ''
    return parsed.origin
  } catch {
    return ''
  }
}

export const isIntegrationEnabled = () => Boolean(courseweaveUrl())

// 只允许跳转到契约约定的固定路径，不拼接任意返回地址或凭据。
export function courseweaveLink(kind, classId) {
  const base = courseweaveUrl()
  const path = COURSEWEAVE_ROUTES[kind]
  if (!base || !path) return ''
  const id = Number(classId)
  const query = Number.isInteger(id) && id > 0
    ? `from=camp&classId=${id}`
    : 'from=camp'
  return `${base}${path}?${query}`
}

export function courseweaveAuthUrl(reason) {
  const base = courseweaveUrl()
  if (!base || !['expired', 'logout'].includes(reason)) return ''
  return `${base}/login?camp=${reason}`
}
