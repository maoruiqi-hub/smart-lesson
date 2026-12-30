import { afterEach, expect, it, vi } from 'vitest'
import { refreshTeaching, scopedClasses, selectScope, teaching } from '../src/stores/teaching'

vi.mock('../src/api/courses', () => ({ getCourse: async () => ({ data: { id: 42 } }) }))
vi.mock('../src/api/classes', () => ({
  getClasses: async () => ({ data: { total: 2, records: [
    { id: 94, className: 'Python 数据分析 02 班', semester: '2026-2027-1', status: 'OPEN' },
    { id: 93, className: 'Python 数据分析 01 班', semester: '2026-2027-1', status: 'OPEN' },
  ] } }),
}))

afterEach(() => sessionStorage.clear())

it('defaults to the open Python 01 class even when the previous class was removed', async () => {
  await refreshTeaching(5)
  expect(teaching.classId).toBe(93)
  expect(teaching.semester).toBe('2026-2027-1')
  for (const selection of ['2026-2027-1|600', '2025-2026-2|602', '2026-2027-1|']) {
    sessionStorage.setItem('teaching-scope-5', selection)
    await refreshTeaching(5)
    expect(scopedClasses.value.map(c => c.id)).toEqual([93])
  }
})

it('respects manual switches, including all classes, within the teacher session', async () => {
  selectScope(5, '2026-2027-1', 94)
  await refreshTeaching(5)
  expect(teaching.classId).toBe(94)
  selectScope(5, '2026-2027-1', null)
  await refreshTeaching(5)
  expect(teaching.classId).toBeNull()
  expect(scopedClasses.value).toHaveLength(2)
  await refreshTeaching(6)
  expect(teaching.classId).toBe(93)
})
