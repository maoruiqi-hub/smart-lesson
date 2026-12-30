import { computed, onScopeDispose, readonly, ref, shallowRef, watch } from 'vue'
import { isFeedback, type Feedback } from './bandit'
import { duplicateWindow, modules, type ModuleId, type Visit } from './habits'

const lifetime = 60 * 24 * 60 * 60 * 1000
const limit = 300
interface History { visits: Visit[]; feedback: Feedback[] }

function recent<T extends Visit>(rows: T[], now: number) {
  return rows.filter(item => Number.isSafeInteger(item.at) && item.at >= now - lifetime && item.at <= now)
    .sort((a, b) => a.at - b.at).slice(-limit)
}

function read(raw: string | null, now: number): History | undefined {
  if (!raw) return
  let data
  try { data = JSON.parse(raw) } catch { return }
  if (data?.enabled !== true || !Array.isArray(data.visits)) return
  const visits: Visit[] = []
  for (const item of data.visits) {
    if (modules.includes(item?.id)) visits.push({ id: item.id, at: item.at })
  }
  const feedback: Feedback[] = []
  if (Array.isArray(data.feedback)) {
    for (const item of data.feedback) {
      if (!isFeedback(item)) continue
      const { id, at, kind, features } = item
      feedback.push({ id, at, kind, features })
    }
  }
  return { visits: recent(visits, now), feedback: recent(feedback, now) }
}

function append(history: History, item: Visit | Feedback) {
  const { id, at } = item
  if ('kind' in item) {
    const last = history.feedback.at(-1)
    if (last?.id !== id || last.kind !== item.kind || at - last.at >= duplicateWindow) {
      history.feedback = [...history.feedback, item].slice(-limit)
    }
    if (item.kind !== 'adopt') return
  }
  const last = history.visits.at(-1)
  if (last?.id !== id || at - last.at >= duplicateWindow) {
    history.visits = [...history.visits, { id, at }].slice(-limit)
  }
}

export function useWorkbenchHistory(scope: () => string | undefined) {
  const key = computed(() => {
    const value = scope()
    return value ? 'wenshu:workbench:v1:' + value : undefined
  })
  const available = ref(false)
  const history = shallowRef<History>()
  const enabled = computed(() => history.value !== undefined)
  const visits = computed(() => history.value?.visits ?? [])
  const feedback = computed(() => history.value?.feedback ?? [])

  function sync(action: 'load' | 'enable' | 'disable' | 'clear' | Visit | Feedback) {
    const name = key.value
    if (!name) {
      available.value = false
      history.value = undefined
      return
    }
    try {
      if (action === 'disable') {
        localStorage.removeItem(name)
        history.value = undefined
      } else {
        // Check consent again before each write in case another tab revoked it.
        const raw = localStorage.getItem(name)
        let rows = read(raw, typeof action === 'object' ? action.at : Date.now())
        if (action === 'enable') rows ??= { visits: [], feedback: [] }
        if (rows) {
          if (action === 'clear') rows = { visits: [], feedback: [] }
          if (typeof action === 'object') append(rows, action)
          const next = JSON.stringify({
            enabled: true, visits: rows.visits, feedback: rows.feedback.length ? rows.feedback : undefined,
          })
          if (next !== raw) localStorage.setItem(name, next)
        }
        history.value = rows
      }
      available.value = true
    } catch {
      available.value = false
      history.value = undefined
    }
  }

  watch(key, () => sync('load'), { immediate: true, flush: 'sync' })
  function onStorage(event: StorageEvent) {
    if (event.key === null || event.key === key.value) sync('load')
  }
  if (typeof window !== 'undefined') {
    window.addEventListener('storage', onStorage)
    onScopeDispose(() => window.removeEventListener('storage', onStorage))
  }
  function record(id: ModuleId) {
    if (enabled.value && modules.includes(id)) sync({ id, at: Date.now() })
  }
  function respond(id: ModuleId, kind: Feedback['kind'], features: readonly number[]) {
    if (!enabled.value || !Array.isArray(features)) return
    const item = { id, at: Date.now(), kind, features: [...features] }
    if (isFeedback(item)) sync(item)
  }
  function setEnabled(value: boolean) { sync(value ? 'enable' : 'disable') }
  function clear() { sync('clear') }
  return { enabled, available: readonly(available), visits, feedback, record, respond, setEnabled, clear }
}
