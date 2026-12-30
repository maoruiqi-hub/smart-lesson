import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { effectScope, isReadonly, ref } from 'vue'
import { useWorkbenchHistory } from '../src/components/teacher/workbench/useWorkbenchHistory'

const now = Date.UTC(2026, 11, 29, 10)
const day = 86_400_000
const first = '1/10/autumn/11'
const features = [1, -1, 0, 0, 0.75, 1, 0.25, 0.1, 0] as const
let effects: ReturnType<typeof effectScope>

beforeEach(() => {
  effects = effectScope()
  vi.useFakeTimers()
  vi.setSystemTime(now)
})
afterEach(() => {
  effects.stop()
  vi.useRealTimers()
  vi.restoreAllMocks()
  localStorage.clear()
})

function open(scope = ref<string | undefined>(first)) {
  return effects.run(() => useWorkbenchHistory(() => scope.value))!
}

it('默认不写入，无反馈时保留原存储格式，清空保留授权，关闭同时删除授权', () => {
  const history = open()
  expect([history.enabled, history.available, history.visits, history.feedback].every(isReadonly)).toBe(true)
  expect(history.enabled.value).toBe(false)
  history.record('prep')
  history.respond('qa', 'adopt', features)
  history.clear()
  expect(localStorage.length).toBe(0)
  history.setEnabled(true)
  history.record('graph')
  const key = localStorage.key(0)!
  expect(JSON.parse(localStorage.getItem(key)!)).toEqual({ enabled: true, visits: [{ id: 'graph', at: now }] })
  expect(open().visits.value).toEqual(history.visits.value)
  history.respond('qa', 'later', features)
  history.clear()
  expect(JSON.parse(localStorage.getItem(key)!)).toEqual({ enabled: true, visits: [] })
  expect(open().enabled.value).toBe(true)
  expect(open().visits.value).toEqual([])
  expect(history.feedback.value).toEqual([])
  history.respond('prep', 'adopt', features)
  history.setEnabled(false)
  history.record('tasks')
  expect(history.enabled.value).toBe(false)
  expect(history.feedback.value).toEqual([])
  expect(localStorage.length).toBe(0)
})

it('切换教师、课程、学期和班级时同步隔离记录，缺少范围时禁用', () => {
  const scope = ref<string>()
  const history = open(scope)
  expect(history.available.value).toBe(false)
  history.setEnabled(true)
  expect(localStorage.length).toBe(0)
  scope.value = first
  expect(history.available.value).toBe(true)
  history.setEnabled(true)
  history.record('grades')
  history.respond('qa', 'today', features)
  for (const value of ['2/10/autumn/11', '1/20/autumn/11', '1/10/spring/11', '1/10/autumn/12']) {
    scope.value = value
    expect(history.enabled.value).toBe(false)
    expect(history.visits.value).toEqual([])
    expect(history.feedback.value).toEqual([])
    history.setEnabled(true)
    history.respond('qa', 'adopt', features)
  }
  history.setEnabled(false)
  scope.value = first
  expect(history.visits.value).toEqual([{ id: 'grades', at: now }])
  expect(history.feedback.value).toEqual([{ id: 'qa', at: now, kind: 'today', features }])
  scope.value = undefined
  expect(history.visits.value).toEqual([])
  expect(history.feedback.value).toEqual([])
  expect(history.enabled.value).toBe(false)
})

it('采纳时在同一次写入保存点击和反馈，连续触发不会重复记账', () => {
  const history = open()
  history.setEnabled(true)
  const write = vi.spyOn(Storage.prototype, 'setItem')
  const vector = [...features]
  history.respond('tasks', 'adopt', vector)
  vector.pop()
  vi.setSystemTime(now + 1000)
  history.record('tasks')
  history.respond('tasks', 'adopt', features)
  expect(write).toHaveBeenCalledTimes(1)
  expect(history.visits.value).toEqual([{ id: 'tasks', at: now }])
  expect(history.feedback.value).toEqual([{ id: 'tasks', at: now, kind: 'adopt', features }])
  const restored = open()
  expect(restored.visits.value).toEqual(history.visits.value)
  expect(restored.feedback.value).toEqual(history.feedback.value)
})

it('已有点击仍可补记采纳，两种暂缓反馈都不产生点击', () => {
  const history = open()
  history.setEnabled(true)
  history.record('tasks')
  history.respond('tasks', 'adopt', features)
  history.respond('qa', 'later', features)
  history.respond('qa', 'today', features)
  expect(history.visits.value).toEqual([{ id: 'tasks', at: now }])
  expect(history.feedback.value.map(f => f.kind)).toEqual(['adopt', 'later', 'today'])
})

it('丢弃损坏或超期的反馈，不写入额外字段，不影响历史点击', () => {
  const key = 'wenshu:workbench:v1:' + first
  const visits = [{ id: 'graph', at: now }]
  const valid = { id: 'resources', kind: 'later', at: now - 59 * day, features }
  localStorage.setItem(key, JSON.stringify({ enabled: true, visits, feedback: [
    null, { ...valid, id: 'unknown' }, { ...valid, kind: 'open' }, { ...valid, at: now + 1 },
    { ...valid, at: now - 61 * day }, { ...valid, features: [1] }, { ...valid, extra: 'ignore' },
  ] }))
  const history = open()
  for (const invalid of [[], [...features, 1], [NaN, ...features.slice(1)], [-2, ...features.slice(1)]]) {
    history.respond('grades', 'adopt', invalid)
  }
  expect(history.feedback.value).toEqual([valid])
  expect(history.visits.value).toEqual(visits)
  expect(JSON.parse(localStorage.getItem(key)!)).toEqual({ enabled: true, visits, feedback: [valid] })
  vi.setSystemTime(now + 2 * day)
  history.record('qa')
  expect(history.feedback.value).toEqual([])
  localStorage.setItem(key, JSON.stringify({ enabled: true, visits, feedback: 'invalid' }))
  expect(open().visits.value).toEqual(visits)
  expect(open().feedback.value).toEqual([])
})

it('过滤短时间内的连续点击，切换模块和超过间隔后允许再次记录', () => {
  const history = open()
  history.setEnabled(true)
  history.record('prep')
  vi.setSystemTime(now + 1000)
  history.record('prep')
  history.record('tasks')
  vi.setSystemTime(now + 31_000)
  history.record('tasks')
  expect(history.visits.value).toEqual([
    { id: 'prep', at: now }, { id: 'tasks', at: now + 1000 }, { id: 'tasks', at: now + 31_000 },
  ])
})

it('拒绝无效授权和错误格式，清理未知模块、非法时间、额外字段及超过 60 天的记录', () => {
  const history = open()
  history.setEnabled(true)
  const key = localStorage.key(0)!
  for (const text of ['{', 'null', '{"visits":[]}', '{"enabled":"true","visits":[]}']) {
    localStorage.setItem(key, text)
    expect(open().enabled.value).toBe(false)
  }
  localStorage.setItem(key, JSON.stringify({ enabled: true, visits: [
    null, { id: 'other', at: now }, { id: 'prep', at: String(now) }, { id: 'graph', at: now + 1 },
    { id: 'resources', at: now - 61 * day }, { id: 'qa', at: now, extra: 'ignore' },
    { id: 'prep', at: now - 59 * day },
  ] }))
  const restored = open()
  expect(restored.visits.value).toEqual([{ id: 'prep', at: now - 59 * day }, { id: 'qa', at: now }])
  expect(JSON.parse(localStorage.getItem(key)!).visits).toEqual(restored.visits.value)
  vi.setSystemTime(now + 2 * day)
  restored.record('grades')
  expect(restored.visits.value.map(v => v.id)).toEqual(['qa', 'grades'])
})

it('点击和反馈分别保留最近 300 条记录', () => {
  const history = open()
  history.setEnabled(true)
  const key = localStorage.key(0)!
  const visits = Array.from({ length: 301 }, (_, i) => ({ id: 'prep', at: now - (i + 1) * 60_000 }))
  const feedback = visits.map(v => ({ ...v, kind: 'later', features }))
  localStorage.setItem(key, JSON.stringify({ enabled: true, visits, feedback }))
  const restored = open()
  expect(restored.visits.value).toEqual(visits.slice(0, 300).reverse())
  expect(restored.feedback.value).toEqual(feedback.slice(0, 300).reverse())
  restored.respond('resources', 'adopt', features)
  expect(JSON.parse(localStorage.getItem(key)!).visits).toEqual([
    ...visits.slice(0, 299).reverse(), { id: 'resources', at: now },
  ])
  expect(JSON.parse(localStorage.getItem(key)!).feedback).toEqual([
    ...feedback.slice(0, 299).reverse(), { id: 'resources', at: now, kind: 'adopt', features },
  ])
})

it('另一页面关闭记录后，旧页面不会重新写入或恢复授权', () => {
  const history = open()
  history.setEnabled(true)
  history.record('prep')
  open().setEnabled(false)
  history.respond('qa', 'adopt', features)
  history.record('graph')
  expect(history.enabled.value).toBe(false)
  expect(history.visits.value).toEqual([])
  expect(localStorage.length).toBe(0)
})

it('同步其他标签页的新增点击、清空和撤销授权，不必再次操作旧页面', () => {
  const history = open()
  const other = open()
  other.setEnabled(true)
  const key = localStorage.key(0)
  const notify = () => window.dispatchEvent(new StorageEvent('storage', { key }))
  other.record('resources')
  other.respond('qa', 'today', features)
  notify()
  expect(history.visits.value).toEqual([{ id:'resources', at:now }])
  expect(history.feedback.value).toEqual([{ id: 'qa', at: now, kind: 'today', features }])
  other.clear()
  notify()
  expect(history.visits.value).toEqual([])
  expect(history.feedback.value).toEqual([])
  expect(history.enabled.value).toBe(true)
  other.setEnabled(false)
  notify()
  expect(history.enabled.value).toBe(false)
})

it('存储读写受限时安全停用，不影响页面操作', () => {
  vi.spyOn(Storage.prototype, 'getItem').mockImplementationOnce(() => { throw new Error('blocked') })
  const history = open()
  expect(history.available.value).toBe(false)
  history.setEnabled(true)
  expect(history.enabled.value).toBe(true)
  history.record('prep')
  vi.spyOn(Storage.prototype, 'setItem').mockImplementationOnce(() => { throw new Error('quota') })
  history.respond('tasks', 'adopt', features)
  expect(history.available.value).toBe(false)
  expect(history.enabled.value).toBe(false)
  expect(history.visits.value).toEqual([])
  expect(history.feedback.value).toEqual([])
  expect(open().visits.value).toEqual([{ id: 'prep', at: now }])
})
