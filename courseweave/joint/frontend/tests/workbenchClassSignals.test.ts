import { afterEach, expect, it, vi } from 'vitest'
import { effectScope, nextTick, shallowRef } from 'vue'
import type { TeachingClass } from '../src/api/classes'
import { useClassSignals } from '../src/components/teacher/workbench/useClassSignals'

const get = vi.hoisted(() => vi.fn())
vi.mock('../src/api/request', () => ({ default:{ get } }))

function room(id:number): TeachingClass {
  return { id, className:id+'班', teacherId:1, status:'OPEN', semester:'春',
    courseInfoJson:'', startDate:'', endDate:'', inviteCode:'', createdAt:'' }
}
const start = (ids:number[]) => {
  const rooms = shallowRef(ids.map(room))
  const scope = effectScope()
  const signals = scope.run(() => useClassSignals(() => rooms.value))!
  return { rooms, scope, ...signals }
}
afterEach(() => { get.mockReset() })

it('单班不额外请求，多班先复用首班，额外请求最多同时两个', async () => {
  const { rooms, scope, pending, others } = start([1])
  await nextTick()
  expect(get).not.toHaveBeenCalled()
  let active = 0, peak = 0
  get.mockImplementation(async (url, {params:{classId}}) => {
    peak = Math.max(++active, peak)
    await Promise.resolve()
    active--
    return { data:url.endsWith('/lessons') ? [] : { classId, nodes:[], students:[{}] } }
  })
  rooms.value = [1, 2, 3, 4].map(room)
  await nextTick()
  await vi.waitFor(() => expect(pending.value).toBe(false))
  expect(get.mock.calls.map(([,config]) => config.params.classId).sort()).toEqual([2,2,3,3,4,4])
  expect(peak).toBe(2)
  expect(others.value.map(g => g.room.id)).toEqual([2,3,4])
  expect(others.value[0]).not.toHaveProperty('students')
  scope.stop()
})

it('学情班级不匹配或请求失败时保留其他结果，课表只保留对应班级', async () => {
  get.mockImplementation(async (url, {params:{classId}}) => {
    if (url.endsWith('/lessons')) {
      if (classId===3) throw new Error('无法获取课表')
      return { data:[{lesson:{classId}}, {lesson:{classId:9}}] }
    }
    return { data:{ classId:3, nodes:[] } }
  })
  const { scope, others, pending, partial } = start([1,2,3])
  await vi.waitFor(() => expect(pending.value).toBe(false))
  expect(partial.value).toBe(true)
  expect(others.value[0]?.lessons).toEqual([{ lesson:{classId:2} }])
  expect(others.value[0]?.nodes).toBeUndefined()
  expect(others.value[1]?.nodes).toEqual([])
  expect(others.value[1]?.lessons).toBeUndefined()
  scope.stop()
})

it('切换范围后丢弃旧响应，停止发出队列中的请求', async () => {
  let finish!: (response:unknown) => void
  const gate = new Promise(resolve => { finish = resolve })
  get.mockReturnValue(gate)
  const { scope, rooms, others, pending, partial } = start([1,2,3])
  await nextTick()
  expect(get).toHaveBeenCalledTimes(2)
  const signal = get.mock.calls[0]![1].signal
  rooms.value = [room(4)]
  await nextTick()
  expect(signal.aborted).toBe(true)
  finish({ data:[] })
  await nextTick()
  await nextTick()
  expect(get).toHaveBeenCalledTimes(2)
  expect(others.value).toEqual([])
  expect(partial.value || pending.value).toBe(false)
  scope.stop()
})
