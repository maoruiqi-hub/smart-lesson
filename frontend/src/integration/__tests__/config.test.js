import { afterEach, describe, expect, it } from 'vitest'
import {
  COURSEWEAVE_ROUTES,
  courseweaveAuthUrl,
  courseweaveLink,
  courseweaveUrl,
  isIntegrationEnabled
} from '../config'

const original = process.env.VUE_APP_COURSEWEAVE_URL
afterEach(() => {
  if (original === undefined) delete process.env.VUE_APP_COURSEWEAVE_URL
  else process.env.VUE_APP_COURSEWEAVE_URL = original
})

describe('文枢联接配置', () => {
  it('未配置或空白时默认关闭', () => {
    delete process.env.VUE_APP_COURSEWEAVE_URL
    expect(courseweaveUrl()).toBe('')
    expect(isIntegrationEnabled()).toBe(false)
    expect(courseweaveLink('tasks', 700)).toBe('')
    expect(courseweaveAuthUrl('expired')).toBe('')
    process.env.VUE_APP_COURSEWEAVE_URL = '   '
    expect(isIntegrationEnabled()).toBe(false)
  })

  it('只接受 http/https 固定来源', () => {
    for (const raw of ['not a url', 'javascript:alert(1)', 'ftp://127.0.0.1:5173', 'file:///tmp/x']) {
      process.env.VUE_APP_COURSEWEAVE_URL = raw
      expect(courseweaveUrl()).toBe('')
      expect(isIntegrationEnabled()).toBe(false)
    }
  })

  it('规范化为来源并生成固定路径链接', () => {
    process.env.VUE_APP_COURSEWEAVE_URL = 'http://127.0.0.1:5173/'
    expect(courseweaveUrl()).toBe('http://127.0.0.1:5173')
    expect(isIntegrationEnabled()).toBe(true)
    expect(courseweaveLink('tasks', 700)).toBe('http://127.0.0.1:5173/student/tasks?from=camp&classId=700')
    expect(courseweaveLink('grades', '700')).toBe('http://127.0.0.1:5173/student/grades?from=camp&classId=700')
    expect(courseweaveLink('workspace', 700)).toBe('http://127.0.0.1:5173/student/home?from=camp&classId=700')
    expect(courseweaveLink('tasks', 0)).toBe('http://127.0.0.1:5173/student/tasks?from=camp')
    expect(courseweaveLink('tasks', 12.5)).toBe('http://127.0.0.1:5173/student/tasks?from=camp')
    expect(courseweaveLink('unknown', 700)).toBe('')
    expect(courseweaveLink('tasks', 700)).not.toContain('//student')
    expect(COURSEWEAVE_ROUTES).toEqual({
      tasks: '/student/tasks',
      grades: '/student/grades',
      workspace: '/student/home'
    })
  })

  it('只生成固定原因的登录入口', () => {
    process.env.VUE_APP_COURSEWEAVE_URL = 'http://127.0.0.1:5173'
    expect(courseweaveAuthUrl('expired')).toBe('http://127.0.0.1:5173/login?camp=expired')
    expect(courseweaveAuthUrl('logout')).toBe('http://127.0.0.1:5173/login?camp=logout')
    expect(courseweaveAuthUrl('http://evil.example')).toBe('')
    expect(courseweaveAuthUrl('')).toBe('')
  })
})
