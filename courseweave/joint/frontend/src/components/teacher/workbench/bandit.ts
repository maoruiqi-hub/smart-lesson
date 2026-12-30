import { modules, type Habit, type ModuleId } from './habits'

export interface Feedback {
  id: ModuleId
  at: number
  kind: 'adopt' | 'later' | 'today'
  features: number[]
}

// The stored vector encodes context only, without class names or teaching content.
const dimensions = 9
export function featuresFor(now: number, urgency: number, selected: boolean, habit: Habit): number[] {
  const date = new Date(now)
  const angle = (date.getHours() + date.getMinutes()/60) * Math.PI / 12
  const weekend = date.getDay() === 0 || date.getDay() === 6
  return [1, Math.cos(angle), Math.sin(angle), Number(weekend), Math.min(urgency, 1),
    Number(selected), habit.time, habit.transition, habit.recent]
}

export function isFeedback(value: unknown): value is Feedback {
  const item = value as Partial<Feedback> | null
  return !!item?.id && modules.includes(item.id) && Number.isSafeInteger(item.at)
    && (item.kind === 'adopt' || item.kind === 'later' || item.kind === 'today')
    && Array.isArray(item.features) && item.features.length === dimensions
    && item.features.every(n => Number.isFinite(n) && Math.abs(n) <= 1)
}

const reward = { adopt:1, later:-.25, today:-.7 }
const halfLife = 14 * 86_400_000
const dot = (a: number[], b: number[]) => a.reduce((sum, n, i) => sum + n * b[i]!, 0)
const zeros = () => Array<number>(dimensions).fill(0)

// Disjoint LinUCB. Replay the bounded local feedback window so deleting a
// record also removes its entire contribution, with no persistent model cache.
export function trainBandit(feedback: readonly Feedback[], now: number) {
  const models = new Map<ModuleId, { inverse: number[][]; b: number[] }>()
  for (const event of feedback) {
    if (!isFeedback(event) || event.at > now || now-event.at > 60*86_400_000) continue
    const { id, features:x, kind } = event
    if (!models.has(id)) {
      const identity = zeros().map((_, i) => zeros().map((_, j) => Number(i === j)))
      models.set(id, { inverse:identity, b:zeros() })
    }
    const { inverse, b } = models.get(id)!
    const weight = Math.pow(.5, (now-event.at)/halfLife)
    // Sherman-Morrison update for A = I + sum(w * x * x^T).
    const u = inverse.map(row => dot(row, x))
    const factor = weight / (1 + weight * dot(x, u))
    inverse.forEach((row, i) => {
      b[i] = b[i]! + weight * reward[kind] * x[i]!
      for (let j = 0; j < dimensions; j++) row[j] = row[j]! - factor * u[i]! * u[j]!
    })
  }
  return (id: ModuleId, x: number[]) => {
    if (!models.size) return { mean:0, bonus:0, adjustment:0 }
    const model = models.get(id)
    const u = model ? model.inverse.map(row => dot(row, x)) : x
    const mean = model ? dot(u, model.b) : 0
    const bonus = .1 * Math.sqrt(Math.max(0, dot(x, u)))
    // Bound exploration and exploitation together. Teaching needs remain primary.
    return { mean, bonus, adjustment:.24 * Math.max(-1, Math.min(1, mean + bonus)) }
  }
}
