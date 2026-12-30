const LOGIN_NOTICE_KEY = 'wenshu-login-notice'

// Stored in sessionStorage so a message survives the WenShu logout redirect
// while still disappearing after the login page consumes it.
export function setLoginNotice(message: string) {
  if (!message) return
  try {
    sessionStorage.setItem(LOGIN_NOTICE_KEY, message)
  } catch {
    // Storage can be unavailable in private/embedded contexts.
  }
}

export function consumeLoginNotice() {
  try {
    const message = sessionStorage.getItem(LOGIN_NOTICE_KEY) || ''
    sessionStorage.removeItem(LOGIN_NOTICE_KEY)
    return message
  } catch {
    return ''
  }
}

export function clearLoginNotice() {
  try {
    sessionStorage.removeItem(LOGIN_NOTICE_KEY)
  } catch {
    // Ignore storage failures.
  }
}
