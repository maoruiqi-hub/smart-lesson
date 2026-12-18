import { describe, expect, it } from 'vitest'
import { validateStudentForm } from '../studentFormValidation'

describe('学生表单校验', () => {
  it('新增时拒绝空白用户名、密码和姓名', () => {
    const result = validateStudentForm({ username: ' ', password: '\t', name: '' })
    expect(result.valid).toBe(false)
    expect(result.errors).toEqual({
      username: expect.any(String), password: expect.any(String), name: expect.any(String)
    })
  })

  it('编辑时允许密码留空但仍校验核心字段', () => {
    const result = validateStudentForm({ username: ' user ', password: '', name: ' 学生 ' }, { editing: true })
    expect(result.valid).toBe(true)
    expect(result.normalized).toMatchObject({ username: 'user', name: '学生' })
  })
})
