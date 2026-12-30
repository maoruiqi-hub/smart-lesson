import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createRouter, createMemoryHistory } from 'vue-router'
import ElementPlus from 'element-plus'

const apiMock = vi.hoisted(() => ({
  studentLogin: vi.fn(),
  teacherLogin: vi.fn(),
  searchCourse: vi.fn()
}))
vi.mock('../../api', () => ({
  studentLogin: apiMock.studentLogin,
  teacherLogin: apiMock.teacherLogin,
  searchCourse: apiMock.searchCourse
}))
vi.mock('element-plus', async importOriginal => {
  const actual = await importOriginal()
  return { ...actual, ElMessage: { success: vi.fn(), warning: vi.fn(), error: vi.fn() } }
})

import Login from '../../views/Login.vue'
import { INTEGRATION_SESSION_KEY, integrationState } from '../session'

const original = process.env.VUE_APP_COURSEWEAVE_URL

const oldSession = {
  userId: 42001,
  studentNo: '7702',
  name: '演示同学',
  role: 'student',
  courseCode: '1',
  courseName: 'Python 序列基础',
  classId: 701,
  courseId: 700
}

function seedStaleIntegration() {
  localStorage.setItem('user', JSON.stringify({ role: 'student', studentNo: '7701' }))
  localStorage.setItem('courseId', '1')
  localStorage.setItem('courseName', 'Python 序列基础')
  localStorage.setItem('courseStudentNo', '7701')
  localStorage.setItem(INTEGRATION_SESSION_KEY, JSON.stringify(oldSession))
  integrationState.session = oldSession
  integrationState.status = 'unavailable'
  integrationState.message = '旧联通提示'
}

async function mountLogin() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/login', name: 'Login', component: { template: '<div/>' } },
      { path: '/data-center', name: 'DataCenter', meta: { requiresAuth: true, roles: ['student'] }, component: { template: '<div/>' } },
      { path: '/courses', name: 'CourseList', meta: { requiresAuth: true }, component: { template: '<div/>' } },
      { path: '/dashboard', name: 'Dashboard', meta: { requiresAuth: true }, component: { template: '<div/>' } }
    ]
  })
  await router.push('/login')
  await router.isReady()
  const wrapper = mount(Login, { global: { plugins: [ElementPlus, router] } })
  return { wrapper, router }
}

async function submit(wrapper, username, password = 'pw') {
  const inputs = wrapper.findAll('input')
  await inputs[0].setValue(username)
  await inputs[1].setValue(password)
  await wrapper.find('form').trigger('submit')
  await flushPromises()
}

beforeEach(() => {
  localStorage.clear()
  sessionStorage.clear()
  vi.clearAllMocks()
  integrationState.session = null
  integrationState.status = 'idle'
  integrationState.message = ''
  process.env.VUE_APP_COURSEWEAVE_URL = 'http://127.0.0.1:5173'
  apiMock.searchCourse.mockResolvedValue({
    data: { code: 200, data: [{ courseCode: '1', courseName: 'Python 序列基础' }] }
  })
})

afterEach(() => {
  if (original === undefined) delete process.env.VUE_APP_COURSEWEAVE_URL
  else process.env.VUE_APP_COURSEWEAVE_URL = original
})

describe('营地本地登录清理旧联通标记', () => {
  it('学生本地登录成功后不保留旧联通会话，避免路由守卫误判为文枢过期', async () => {
    seedStaleIntegration()
    apiMock.studentLogin.mockResolvedValue({
      data: { code: 200, data: { studentNo: '7702', name: '第二位同学', role: 'student' } }
    })
    const { wrapper, router } = await mountLogin()

    await submit(wrapper, 'study7702')

    expect(apiMock.studentLogin).toHaveBeenCalledOnce()
    expect(localStorage.getItem(INTEGRATION_SESSION_KEY)).toBeNull()
    expect(integrationState.session).toBeNull()
    expect(integrationState.message).toBe('')
    expect(JSON.parse(localStorage.getItem('user'))).toMatchObject({ studentNo: '7702' })
    expect(router.currentRoute.value.name).toBe('DataCenter')
  })

  it('教师本地登录同样清理旧联通标记', async () => {
    window.history.replaceState({ registeredRole: 'teacher' }, '')
    seedStaleIntegration()
    apiMock.teacherLogin.mockResolvedValue({
      data: { code: 200, data: { id: 1, username: 'teacher', name: '老师', role: 'teacher' } }
    })
    const { wrapper, router } = await mountLogin()

    await submit(wrapper, 'teacher')

    expect(apiMock.teacherLogin).toHaveBeenCalledOnce()
    expect(localStorage.getItem(INTEGRATION_SESSION_KEY)).toBeNull()
    expect(integrationState.session).toBeNull()
    expect(JSON.parse(localStorage.getItem('user'))).toMatchObject({ role: 'teacher' })
    expect(router.currentRoute.value.path).toBe('/dashboard')
  })
})
