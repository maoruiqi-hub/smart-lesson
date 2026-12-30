import { describe, expect, it } from 'vitest'
import { modules, predictHabits, type ModuleId, type Visit } from '../src/components/teacher/workbench/habits'

const minute = 60_000
const day = 1440 * minute
const now = new Date(2026, 0, 19, 10, 0).getTime()
const visit = (id: ModuleId, at: number): Visit => ({ id, at })

describe('工作台入口习惯', () => {
  it('没有点击、记录无效或在未来时不生成偏好', () => {
    const empty = predictHabits([], now)
    expect(Object.keys(empty)).toEqual([...modules])
    for (const row of Object.values(empty)) {
      expect(row).toEqual({ time:0, recent:0, transition:0, similarDays:0 })
    }
    expect(predictHabits([
      visit('qa', now + minute), visit('tasks', NaN), visit('unknown' as ModuleId, now),
    ], now)).toEqual(empty)
  })

  it('每 14 天衰减一半，单条记录受平滑约束，时段偏好不会被同一天重复点击放大', () => {
    const once = predictHabits([visit('prep', now)], now).prep
    expect(once.recent).toBeCloseTo(1 / 5)
    expect(once.time).toBeCloseTo(1 / 4)
    const more = predictHabits([
      visit('prep', now), visit('prep', now - 14 * day), visit('prep', now - 28 * day),
    ], now).prep
    expect(more.recent).toBeCloseTo(1.75 / 5.75)
    expect(more.time).toBeCloseTo(1.75 / 4.75)
    expect(more.similarDays).toBe(3)
    const repeat = predictHabits([visit('prep', now), visit('prep', now - 5 * minute)], now).prep
    expect(repeat.time).toBe(once.time)
    expect(repeat.recent).toBeGreaterThan(once.recent)
    expect(repeat.similarDays).toBe(1)
    expect(repeat.transition).toBe(0)
  })

  it('兼顾相似钟点和星期，离当前时段远的点击只影响总体偏好', () => {
    const result = predictHabits([
      visit('resources', now - 7 * day), visit('tasks', now - day),
      visit('graph', now - 7 * day - 60 * minute), visit('grades', now - 6 * 60 * minute),
    ], now)
    expect(result.resources.time).toBeGreaterThan(result.tasks.time)
    expect(result.resources.time).toBeCloseTo(2 * result.graph.time)
    expect(result.grades.recent).toBeGreaterThan(result.resources.recent)
    expect(result.grades.time).toBe(0)
    expect(result.grades.similarDays).toBe(0)
  })

  it('午夜两侧对齐星期，跨日点击可进入同一次会话', () => {
    const monday = new Date(2026, 0, 19, 0, 10).getTime()
    const result = predictHabits([
      visit('qa', monday - 20 * minute), visit('prep', monday - 40 * minute),
      visit('prep', monday - 5 * minute), visit('tasks', monday - day),
    ], monday)
    expect(result.qa.time).toBeGreaterThan(result.tasks.time)
    expect(result.prep.similarDays).toBe(2)
    expect(result.qa.previous).toBe('prep')
    expect(result.qa.transition).toBeGreaterThan(0)
  })

  it('按实际先后顺序学习相邻转移，忽略短时间重复点击，保留原数组', () => {
    const history = [
      visit('graph', now - 3 * minute), visit('prep', now - 10 * minute),
      visit('prep', now - minute), visit('resources', now - 6 * minute),
    ]
    const before = [...history]
    const result = predictHabits(history, now)
    expect(history).toEqual(before)
    expect(result.resources.previous).toBe('prep')
    expect(result.resources.transition).toBeGreaterThan(0)
    expect(result.resources.transition).toBeLessThan(0.25)
    expect(result.graph.transition).toBe(0)
    expect(result.graph).not.toHaveProperty('previous')
    expect(result.prep.transition).toBe(0)
    expect(predictHabits([...history, visit('prep', now - 55_000)], now)).toEqual(result)
  })

  it('历史转移不跨会话，当前会话超过 45 分钟即停止预测下一步', () => {
    const history = [
      visit('tasks', now - day - 46 * minute), visit('grades', now - day),
      visit('tasks', now - 45 * minute),
    ]
    expect(predictHabits(history, now).grades.transition).toBe(0)
    history[0] = visit('tasks', now - day - 45 * minute)
    expect(predictHabits(history, now).grades.transition).toBeGreaterThan(0)
    expect(predictHabits(history, now + 1).grades).not.toHaveProperty('previous')
    const chain = [
      visit('qa', now - day - 50 * minute), visit('tasks', now - day - 25 * minute),
      visit('grades', now - day), visit('tasks', now),
    ]
    expect(predictHabits(chain, now).grades.transition).toBe(0)
  })

  it('同一来源的不同去向按衰减后的次数分配权重，所有分量保持在 0 到 1 之间', () => {
    const visits: Visit[] = [visit('tasks', now)]
    for (let i = 1; i <= 14; i++) {
      visits.push(visit('tasks', now - day * i - minute), visit(i === 1 ? 'qa' : 'grades', now - day * i))
    }
    const result = predictHabits(visits, now)
    expect(result.grades.transition).toBeGreaterThan(result.qa.transition)
    expect(result.grades.transition).toBeGreaterThan(0.6)
    for (const row of Object.values(result)) {
      for (const value of [row.transition, row.time, row.recent]) {
        expect(value).toBeGreaterThanOrEqual(0)
        expect(value).toBeLessThanOrEqual(1)
      }
    }
  })
})
