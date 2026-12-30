import { courseweaveAuthUrl, isIntegrationEnabled } from './config'
import { redirectFullPage, reloadPage } from './navigation'
import {
  clearIntegrationState,
  hasExplicitIntegrationContext,
  integrationState,
  restoreIntegrationSession
} from './session'

let pendingTarget = null
let watchersInstalled = false

const publicRoute = route =>
  route?.meta?.integrationPublic || route?.name === 'Login' || route?.name === 'Register'

export function handleExpiredSession(message) {
  clearIntegrationState()
  pendingTarget = null
  const url = courseweaveAuthUrl('expired')
  if (url) {
    redirectFullPage(url)
    return true
  }
  integrationState.status = 'unavailable'
  integrationState.message = message || '登录状态已失效，请返回文枢重新登录。'
  return false
}

// 受保护的游戏接口返回 401 时，只有明确联通上下文才联动返回文枢过期入口，
// 避免在营地内部落回本地登录页或影响原生营地登录。
export function handleIntegrationAuthFailure(route) {
  if (!isIntegrationEnabled() || !hasExplicitIntegrationContext(route)) return false
  return handleExpiredSession('登录状态已失效，请返回文枢重新登录。')
}

// 放在既有 entryGuard 之前：先向游戏后端恢复联通会话并写入 user/课程缓存，
// 再由旧守卫按服务端确认的身份导航。
export async function integrationGuard(to, from) {
  if (!isIntegrationEnabled()) return true
  if (publicRoute(to)) return true
  const explicit = hasExplicitIntegrationContext(to)
  if (!to?.meta?.requiresAuth && !explicit) return true

  integrationState.status = 'checking'
  const result = await restoreIntegrationSession()
  if (result.status === 'ready') {
    integrationState.status = 'idle'
    integrationState.message = ''
    integrationState.session = result.session
    pendingTarget = null
    if (result.switched && from?.name) {
      // 已挂载的应用仍持有旧用户对象，整页重载目标地址以彻底隔离新用户视图与临时状态。
      redirectFullPage(to.fullPath)
      return false
    }
    return true
  }
  if (result.status === 'expired') {
    if (explicit) {
      handleExpiredSession(result.message)
      return false
    }
    integrationState.status = 'idle'
    return true
  }
  if (result.status === 'disabled') {
    integrationState.status = 'idle'
    return true
  }
  // 服务不可用：已有明确联通上下文时保留原地址于内存并展示重试页，地址栏不携带返回地址。
  integrationState.status = 'idle'
  if (explicit) {
    pendingTarget = to.fullPath
    integrationState.status = 'unavailable'
    integrationState.message = result.message
    return { name: 'IntegrationUnavailable', replace: true }
  }
  return true
}

export async function retryIntegrationSession(router) {
  if (!isIntegrationEnabled()) return { status: 'disabled' }
  integrationState.status = 'checking'
  integrationState.message = ''
  const result = await restoreIntegrationSession()
  if (result.status === 'ready') {
    integrationState.status = 'idle'
    integrationState.message = ''
    integrationState.session = result.session
    const target = pendingTarget
    pendingTarget = null
    const current = router?.currentRoute?.value
    if (result.switched && current && current.name !== 'IntegrationUnavailable') {
      reloadPage()
      return result
    }
    if (router && current?.name === 'IntegrationUnavailable') {
      await router.replace(target || { name: 'DataCenter', query: { courseId: result.session.courseCode } })
    } else if (router && target && current?.fullPath !== target) {
      await router.replace(target)
    }
    return result
  }
  if (result.status === 'expired') {
    handleExpiredSession(result.message)
    return result
  }
  if (result.status === 'disabled') {
    integrationState.status = 'idle'
    return result
  }
  integrationState.status = 'unavailable'
  integrationState.message = result.message
  return result
}

export async function checkActiveSession(router) {
  if (!isIntegrationEnabled()) return { status: 'disabled' }
  const route = router?.currentRoute?.value
  if (route && publicRoute(route)) return { status: 'skipped' }
  if (!hasExplicitIntegrationContext(route)) return { status: 'skipped' }
  const result = await restoreIntegrationSession()
  if (result.status === 'ready') {
    integrationState.status = 'idle'
    integrationState.message = ''
    integrationState.session = result.session
    if (result.switched) reloadPage()
    return result
  }
  if (result.status === 'expired') {
    handleExpiredSession(result.message)
    return result
  }
  if (result.status === 'unavailable') {
    integrationState.status = 'unavailable'
    integrationState.message = result.message
  }
  return result
}

// 切回标签页、浏览器后退恢复（bfcache）时复核当前联通身份。
export function installIntegrationWatchers(router) {
  if (watchersInstalled) return () => {}
  watchersInstalled = true
  const onVisibility = () => {
    if (typeof document !== 'undefined' && document.visibilityState === 'visible') {
      checkActiveSession(router)
    }
  }
  const onPageShow = event => {
    if (event?.persisted) checkActiveSession(router)
  }
  document.addEventListener('visibilitychange', onVisibility)
  window.addEventListener('pageshow', onPageShow)
  const dispose = () => {
    watchersInstalled = false
    document.removeEventListener('visibilitychange', onVisibility)
    window.removeEventListener('pageshow', onPageShow)
  }
  return dispose
}
