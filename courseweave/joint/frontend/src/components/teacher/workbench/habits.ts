export const modules = ['students', 'resources', 'graph', 'prep', 'exams', 'tasks', 'grades', 'qa'] as const
export type ModuleId = typeof modules[number]
export interface Visit { id: ModuleId; at: number }
export interface Habit {
  time: number
  transition: number
  recent: number
  similarDays: number
  previous?: ModuleId
}

const minute = 60_000
const halfLife = 14 * 24 * 60 * minute
const sessionLimit = 45 * minute
export const duplicateWindow = 30_000

function perModule<T>(init: (id: ModuleId) => T): Record<ModuleId, T> {
  return Object.fromEntries(modules.map(id => [id, init(id)])) as Record<ModuleId, T>
}

// 本地钟点按圆周计算。周日 23:50 与周一 00:10 跨过午夜，星期也要随之对齐。
function timeWeight(at: Date, now: Date) {
  const delta = (at.getHours() - now.getHours()) * 60 + at.getMinutes() - now.getMinutes()
  const dayShift = Math.round(delta / 1440)
  const distance = Math.abs(delta - dayShift * 1440)
  if (distance >= 120) return 0
  const weekday = (at.getDay() + dayShift + 7) % 7
  const clock = (1 + Math.cos(Math.PI * distance / 120)) / 2
  return clock * (weekday === now.getDay() ? 1 : 0.6)
}

const sum = (values: Iterable<number>) => Array.from(values).reduce((total, n) => total + n, 0)

/** 只使用已发生的点击。三个分量均带置信度，未观察到的模块不获得虚构的先验点击。 */
export function predictHabits(visits: readonly Visit[], now: number): Record<ModuleId, Habit> {
  const today = new Date(now)
  const ordered = visits.filter(v => v && modules.includes(v.id) && Number.isFinite(v.at)
    && v.at <= today.getTime() && Number.isFinite(new Date(v.at).getTime()))
    .sort((a, b) => a.at - b.at)
  const recent = perModule(() => 0)
  const times = perModule(() => new Map<number, number>())
  const transitions = perModule(() => perModule(() => 0))
  let start = 0
  let last: Visit | undefined
  for (const visit of ordered) {
    const { id, at } = visit
    if (last && last.id === id && at - last.at < duplicateWindow) continue
    const weight = Math.pow(0.5, (now - at) / halfLife)
    recent[id] += weight

    // 同一天在同一入口来回操作，只保留最相近的一次作为时段证据。
    const date = new Date(at)
    const match = weight * timeWeight(date, today)
    if (match > 0) {
      const day = Date.UTC(date.getFullYear(), date.getMonth(), date.getDate())
      times[id].set(day, Math.max(match, times[id].get(day) ?? 0))
    }

    if (!last || at - start > sessionLimit) start = at
    else if (last.id !== id && last.at < at) transitions[last.id][id] += weight
    last = visit
  }

  const previous = last && now - start <= sessionLimit ? last.id : undefined
  const outgoing = previous ? transitions[previous] : undefined
  const temporal = perModule(id => sum(times[id].values()))
  // 经验占比乘以 n / (n + k)，稀疏记录回退给课次及待办排序。
  const recentScale = sum(Object.values(recent)) + 4
  const timeScale = sum(Object.values(temporal)) + 3
  const transitionScale = (outgoing ? sum(Object.values(outgoing)) : 0) + 3
  return perModule(id => ({
    recent: recent[id] / recentScale,
    time: temporal[id] / timeScale,
    similarDays: times[id].size,
    transition: (outgoing?.[id] ?? 0) / transitionScale,
    ...(outgoing?.[id] ? { previous } : {}),
  }))
}
