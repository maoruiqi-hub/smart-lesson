import { describe, it, expect } from 'vitest'
import {
  filterTasksByState,
  normalizeTaskStateFilter,
  studentTaskState
} from '../taskState'

const tasks = [
  { taskNo: '501', status: 'published', studentStatus: 'completed' },
  { taskNo: '502', status: 'published', studentStatus: 'submitted' },
  { taskNo: '503', status: 'published', studentStatus: 'returned' },
  { taskNo: '504', status: 'published', studentStatus: 'overdue' },
  { taskNo: '505', status: 'published', studentStatus: 'pending' },
  { taskNo: '506', status: 'closed' }
]

describe('taskState', () => {
  it('normalizeTaskStateFilter 归一化别名并拒绝未知值', () => {
    expect(normalizeTaskStateFilter('awaitingReview')).toBe('submitted')
    expect(normalizeTaskStateFilter('returned')).toBe('returned')
    expect(normalizeTaskStateFilter('overdue')).toBe('overdue')
    expect(normalizeTaskStateFilter('pending')).toBe('pending')
    expect(normalizeTaskStateFilter('bogus')).toBe('')
    expect(normalizeTaskStateFilter(undefined)).toBe('')
  })

  it('studentTaskState 兼容 studentStatus 与 state 字段', () => {
    expect(studentTaskState({ studentStatus: 'completed' })).toBe('completed')
    expect(studentTaskState({ state: 'graded' })).toBe('completed')
    expect(studentTaskState({ state: 'submitted' })).toBe('submitted')
    expect(studentTaskState({ studentStatus: 'returned' })).toBe('returned')
    expect(studentTaskState({ studentStatus: 'overdue' })).toBe('overdue')
    expect(studentTaskState({ status: 'published' })).toBe('pending')
    expect(studentTaskState({ status: 'closed' })).toBe('closed')
    const now = Date.parse('2026-12-18T12:00:00+08:00')
    expect(studentTaskState({ status: 'published', studentStatus: 'pending', deadline: '2026-12-18 11:00:00' }, now)).toBe('overdue')
    expect(studentTaskState({ status: 'published', studentStatus: 'pending', deadline: '2026-12-18 13:00:00' }, now)).toBe('pending')
    expect(studentTaskState({ status: 'published', studentStatus: 'returned', deadline: '2026-12-18 11:00:00' }, now)).toBe('returned')
    expect(filterTasksByState([
      { taskNo: '601', status: 'published', studentStatus: 'pending', deadline: '2026-12-18 11:00:00' },
      { taskNo: '602', status: 'published', studentStatus: 'pending', deadline: '2026-12-18 13:00:00' }
    ], 'overdue', now).map(t => t.taskNo)).toEqual(['601'])
  })

  it('filterTasksByState 按状态筛选且不混入教师发布状态', () => {
    expect(filterTasksByState(tasks, 'returned').map(t => t.taskNo)).toEqual(['503'])
    expect(filterTasksByState(tasks, 'overdue').map(t => t.taskNo)).toEqual(['504'])
    expect(filterTasksByState(tasks, 'submitted').map(t => t.taskNo)).toEqual(['502'])
    expect(filterTasksByState(tasks, 'pending').map(t => t.taskNo)).toEqual(['505'])
    expect(filterTasksByState(tasks, 'completed').map(t => t.taskNo)).toEqual(['501'])
    expect(filterTasksByState(tasks, '').map(t => t.taskNo)).toEqual(['501', '502', '503', '504', '505', '506'])
    expect(filterTasksByState(null, 'pending')).toEqual([])
  })
})
