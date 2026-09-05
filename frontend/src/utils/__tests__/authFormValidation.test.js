import { describe, expect, it } from 'vitest'
import { validateLoginForm, validateRegistrationForm } from '../authFormValidation'

describe('登录表单校验', () => {
  it('空白用户名和密码同时给出字段原因', () => {
    expect(validateLoginForm({ username: '  ', password: '\t' })).toMatchObject({
      valid: false,
      errors: { username: '请输入用户名', password: '请输入密码' }
    })
  })

  it('只缺密码时不误报用户名', () => {
    const result = validateLoginForm({ username: ' user ', password: '' })
    expect(result.errors).toEqual({ password: '请输入密码' })
    expect(result.normalized.username).toBe('user')
  })
})
describe('注册表单校验', () => {
  it.each(['student', 'teacher'])('%s 空注册校验三个共同必填字段', role => {
    const result = validateRegistrationForm({ username: '', password: ' ', name: '' }, role)
    expect(result.errors).toMatchObject({
      username: expect.any(String), password: expect.any(String), name: expect.any(String)
    })
  })

  it('只校验当前角色的可选编号', () => {
    const form = { username: 'u', password: 'p', name: 'n', studentNo: 'S-1', teacherNo: 'T-1' }
    expect(validateRegistrationForm(form, 'student').errors).toHaveProperty('studentNo')
    expect(validateRegistrationForm(form, 'student').errors).not.toHaveProperty('teacherNo')
    expect(validateRegistrationForm(form, 'teacher').errors).toHaveProperty('teacherNo')
    expect(validateRegistrationForm(form, 'teacher').errors).not.toHaveProperty('studentNo')
  })

  it('拒绝明显无效的联系电话', () => {
    const result = validateRegistrationForm({ username: 'u', password: 'p', name: 'n', phone: 'abc' })
    expect(result.errors).toHaveProperty('phone')
  })
})
