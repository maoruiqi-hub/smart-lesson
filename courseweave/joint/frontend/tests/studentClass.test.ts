import { beforeEach, describe, expect, it, vi } from 'vitest'
import { currentClass, refreshStudentClasses, resetStudentClass, selectStudentClass, studentScope } from '../src/stores/studentClass'

const { getClasses, user } = vi.hoisted(() => ({ getClasses: vi.fn(), user: { id: 17 } }))
vi.mock('../src/api/classes', () => ({ getStudentClasses: getClasses }))
vi.mock('../src/stores/user', () => ({ useUserStore: () => ({ state: { user } }) }))

const a = { id: 45, status: 'OPEN', className: '一班', semester: '春季' }
const b = { ...a, id: 46, semester: '秋季' }

describe('学生教学班选择', () => {
  beforeEach(() => {
    resetStudentClass()
    getClasses.mockReset()
    user.id = 17
  })

  it('单班自动进入，多班允许切换，失效后移出已存班级', async () => {
    getClasses.mockResolvedValueOnce({ data: [a, { ...b, status: 'CLOSED' }] })
    await refreshStudentClasses()
    expect(currentClass.value).toEqual(a)
    getClasses.mockResolvedValueOnce({ data: [a, b] })
    await refreshStudentClasses()
    selectStudentClass(b.id)
    expect(currentClass.value).toEqual(b)
    getClasses.mockResolvedValueOnce({ data: [] })
    await refreshStudentClasses()
    expect(currentClass.value).toBeUndefined()
    expect(sessionStorage.getItem('wenshu-student-class')).toBeNull()
  })

  it('多班无历史选择时等待用户选择，账号切换后不复用旧选择', async () => {
    getClasses.mockResolvedValue({ data: [a, b] })
    await refreshStudentClasses()
    expect(currentClass.value).toBeUndefined()
    selectStudentClass(a.id)
    selectStudentClass(9999)
    expect(currentClass.value).toEqual(a)
    user.id = 22
    await refreshStudentClasses()
    expect(currentClass.value).toBeUndefined()
  })

  it('刷新时保留刚切换的教学班，退出后忽略旧请求', async () => {
    getClasses.mockResolvedValue({ data: [a, b] })
    await refreshStudentClasses(a.id)
    const pending = refreshStudentClasses()
    selectStudentClass(b.id)
    await pending
    expect(currentClass.value).toEqual(b)
    const late = refreshStudentClasses()
    resetStudentClass()
    await late
    expect(studentScope.classes).toEqual([])
    expect(currentClass.value).toBeUndefined()
  })
})
