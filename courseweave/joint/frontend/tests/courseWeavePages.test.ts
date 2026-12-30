import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, RouterLinkStub, type VueWrapper } from '@vue/test-utils'
import ElementPlus, { ElSelect } from 'element-plus'

const routerMock = vi.hoisted(() => ({
  push: vi.fn(),
  replace: vi.fn(),
  resolve: vi.fn(() => ({ matched: [] })),
  currentRoute: { value: { query: {} as Record<string, unknown> } },
  route: { query: {} as Record<string, unknown>, path: '/student/home', name: 'student-home' },
}))

vi.mock('vue-router', async () => {
  const { reactive } = await import('vue')
  routerMock.route = reactive(routerMock.route)
  return {
    useRouter: () => routerMock,
    useRoute: () => routerMock.route,
  }
})

const userMock = vi.hoisted(() => ({
  state: { user: null as any, token: '' },
  login: vi.fn(),
  fetchUser: vi.fn(),
  logout: vi.fn(),
}))
vi.mock('../src/stores/user', () => ({ useUserStore: () => userMock }))

const campApi = vi.hoisted(() => ({
  enabled: false,
  post: vi.fn(),
  logout: vi.fn(),
  open: vi.fn(),
}))
vi.mock('../src/api/camp', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/api/camp')>()
  return {
    ...actual,
    isCampEnabled: () => campApi.enabled,
    postCampSession: campApi.post,
    logoutCampSession: campApi.logout,
    openCamp: campApi.open,
  }
})

const classesApi = vi.hoisted(() => ({ getStudentClasses: vi.fn(), joinByInviteCode: vi.fn() }))
vi.mock('../src/api/classes', () => ({
  getStudentClasses: classesApi.getStudentClasses,
  joinByInviteCode: classesApi.joinByInviteCode,
}))

vi.mock('../src/api/student', () => ({ getWeeklyOverview: async () => ({ data: {} }) }))
vi.mock('../src/api/notifications', () => ({ getNotifications: async () => ({ data: [] }) }))
vi.mock('../src/api/messages', () => ({ getConversations: async () => ({ data: [] }) }))
vi.mock('../src/api/qa', () => ({ getStudentQaMeetings: async () => ({ data: [] }) }))
vi.mock('../src/components/shared/WorkspaceShell.vue', () => ({
  default: {
    template: '<div class="layout"><slot name="context" /><slot name="account" /><main><slot /></main></div>',
  },
}))

import { CampIntegrationError } from '../src/api/camp'
import { campBridge, resetCampBridge } from '../src/stores/campBridge'
import { resetStudentClass, studentScope } from '../src/stores/studentClass'
import LoginView from '../src/views/auth/LoginView.vue'
import StudentLayout from '../src/views/student/StudentLayout.vue'

const demoStudent = {
  id: 42001,
  username: 'demo02',
  realName: '演示同学',
  userType: 'STUDENT' as const,
  email: 'demo02@example.com',
  avatarUrl: '',
  profile: { studentNo: '7702' },
}
const demoTeacher = { ...demoStudent, id: 1, username: 'teacher', realName: '张老师', userType: 'TEACHER' as const }
const session = {
  userId: 42001,
  studentNo: '7702',
  name: '演示同学',
  role: 'student',
  courseCode: '1',
  courseName: 'Python 序列基础',
  classId: 700,
  courseId: 700,
}
const classA = { id: 700, status: 'OPEN', className: 'Python 一班', semester: '2026 秋' }
const classB = { id: 701, status: 'OPEN', className: 'Python 二班', semester: '2026 秋' }

let mounted: VueWrapper[] = []

function setRoute(query: Record<string, unknown> = {}, path = '/login', name = 'login') {
  routerMock.currentRoute.value = { query: { ...query } }
  Object.assign(routerMock.route, { query: { ...query }, path, name })
}

function mockStudentLogin(student = demoStudent, token = 'wen-token') {
  userMock.login.mockImplementation(async () => {
    userMock.state = { user: student, token }
    localStorage.setItem('token', token)
    localStorage.setItem('user', JSON.stringify(student))
    return student
  })
}

async function renderLogin(query: Record<string, unknown> = {}) {
  setRoute(query)
  const wrapper = mount(LoginView, {
    global: {
      plugins: [ElementPlus],
      stubs: { RouterLink: RouterLinkStub, RouterView: { template: '<div />' } },
    },
  })
  mounted.push(wrapper)
  await flushPromises()
  return wrapper
}

async function submitLogin(wrapper: VueWrapper, username = 'demo02', password = 'pw') {
  await wrapper.get('input[name="account"]').setValue(username)
  await wrapper.get('input[name="password"]').setValue(password)
  await wrapper.get('form.login-form').trigger('submit')
  await flushPromises()
}

async function renderLayout(query: Record<string, unknown> = {}) {
  setRoute(query, '/student/home', 'student-home')
  userMock.state = { user: demoStudent, token: 'wen-token' }
  localStorage.setItem('token', 'wen-token')
  localStorage.setItem('user', JSON.stringify(demoStudent))
  userMock.fetchUser.mockResolvedValue(demoStudent)
  const wrapper = mount(StudentLayout, {
    global: {
      plugins: [ElementPlus],
      stubs: {
        RouterView: { template: '<div />' },
        ProfileMenu: true,
        JoinClassForm: true,
      },
    },
  })
  mounted.push(wrapper)
  await flushPromises()
  return wrapper
}

describe('login page with camp integration', () => {
  beforeEach(() => {
    localStorage.clear()
    sessionStorage.clear()
    vi.clearAllMocks()
    campApi.enabled = false
    userMock.state = { user: null, token: '' }
    resetStudentClass()
    resetCampBridge()
  })

  afterEach(() => {
    for (const wrapper of mounted) wrapper.unmount()
    mounted = []
  })

  it('offers student and teacher entries and keeps the existing teacher deep link', async () => {
    setRoute({ next: 'keys' })
    const wrapper = mount(LoginView, {
      global: {
        plugins: [ElementPlus],
        stubs: { RouterLink: RouterLinkStub, RouterView: { template: '<div />' } },
      },
    })
    mounted.push(wrapper)
    await flushPromises()
    expect(wrapper.text()).toContain('学生入口')
    expect(wrapper.text()).toContain('教师入口')
    expect(wrapper.text()).toContain('教师登录')
    userMock.login.mockResolvedValueOnce(demoTeacher)
    await submitLogin(wrapper, 'teacher', 'pw')
    expect(userMock.login).toHaveBeenCalledWith({ username: 'teacher', password: 'pw' }, true, true)
    expect(routerMock.replace).toHaveBeenCalledWith('/teacher/api-keys')
  })

  it('lets users switch to the student entry on the same login page', async () => {
    const wrapper = await renderLogin()
    expect(wrapper.find('.role-option.active').text()).toBe('学生入口')
    const teacherTab = wrapper.findAll('.role-option').find(button => button.text() === '教师入口')!
    await teacherTab.trigger('click')
    expect(wrapper.text()).toContain('教师登录')
    const studentTab = wrapper.findAll('.role-option').find(button => button.text() === '学生入口')!
    await studentTab.trigger('click')
    expect(wrapper.text()).toContain('登录文枢')
  })

  it('exchanges the class session and opens the camp data center after a normal student login', async () => {
    campApi.enabled = true
    classesApi.getStudentClasses.mockResolvedValue({ data: [classA] })
    campApi.post.mockResolvedValue(session)
    mockStudentLogin()
    const wrapper = await renderLogin()

    await submitLogin(wrapper)

    expect(campApi.post).toHaveBeenCalledWith('wen-token', 700)
    expect(campApi.open).toHaveBeenCalledWith(session)
    expect(routerMock.push).not.toHaveBeenCalled()
    expect(routerMock.replace).not.toHaveBeenCalled()
  })

  it('stays in the WenShu workspace with a readable retryable reason when the class is unbound', async () => {
    campApi.enabled = true
    classesApi.getStudentClasses.mockResolvedValue({ data: [classA] })
    campApi.post.mockRejectedValue(new CampIntegrationError(404, 404, 'not_found'))
    mockStudentLogin()
    const wrapper = await renderLogin()

    await submitLogin(wrapper)

    expect(campApi.open).not.toHaveBeenCalled()
    expect(routerMock.replace).toHaveBeenCalledWith('/student/home')
    expect(campBridge.status).toBe('failed')
    expect(campBridge.reason).toBe('unbound')
    expect(campBridge.message).toContain('尚未绑定')
  })

  it('keeps multi-class students in WenShu to pick a class before entering camp', async () => {
    campApi.enabled = true
    classesApi.getStudentClasses.mockResolvedValue({ data: [classA, classB] })
    mockStudentLogin()
    const wrapper = await renderLogin()

    await submitLogin(wrapper)

    expect(campApi.post).not.toHaveBeenCalled()
    expect(campBridge.autoEnter).toBe(true)
    expect(campBridge.reason).toBe('no-class')
    expect(routerMock.replace).toHaveBeenCalledWith('/student/home')
  })

  it('prefers explicit student deep links and fixed camp return targets over camp entry', async () => {
    campApi.enabled = true
    mockStudentLogin()
    const chat = await renderLogin({ next: 'chat' })
    await submitLogin(chat)
    expect(routerMock.push).toHaveBeenCalledWith('/student/ai-assistant')
    expect(campApi.post).not.toHaveBeenCalled()

    routerMock.push.mockClear()
    mockStudentLogin()
    const campReturn = await renderLogin({ next: 'camp', target: 'tasks', classId: '700' })
    await submitLogin(campReturn)
    expect(routerMock.push).toHaveBeenCalledWith({ path: '/student/tasks', query: { from: 'camp', classId: '700' } })
    expect(classesApi.getStudentClasses).not.toHaveBeenCalled()
    expect(campApi.post).not.toHaveBeenCalled()
  })

  it('keeps independent login navigation when the camp URL is not configured', async () => {
    campApi.enabled = false
    mockStudentLogin()
    const wrapper = await renderLogin()

    await submitLogin(wrapper)

    expect(classesApi.getStudentClasses).not.toHaveBeenCalled()
    expect(campApi.post).not.toHaveBeenCalled()
    expect(routerMock.push).toHaveBeenCalledWith('/student/home')
  })
})

describe('student workspace camp controls', () => {
  beforeEach(() => {
    localStorage.clear()
    sessionStorage.clear()
    vi.clearAllMocks()
    campApi.enabled = false
    userMock.state = { user: null, token: '' }
    resetStudentClass()
    resetCampBridge()
  })

  afterEach(() => {
    for (const wrapper of mounted) wrapper.unmount()
    mounted = []
  })

  it('re-exchanges the current class from the return-to-camp button', async () => {
    campApi.enabled = true
    classesApi.getStudentClasses.mockResolvedValue({ data: [classA] })
    campApi.post.mockResolvedValue(session)
    const wrapper = await renderLayout()

    const button = wrapper.findAll('button').find(item => item.text() === '返回营地')
    expect(button).toBeTruthy()
    await button!.trigger('click')
    await flushPromises()

    expect(campApi.post).toHaveBeenCalledWith('wen-token', 700)
    expect(campApi.open).toHaveBeenCalledWith(session)
  })

  it('shows the failure reason with a retry action and opens camp after a successful retry', async () => {
    campApi.enabled = true
    classesApi.getStudentClasses.mockResolvedValue({ data: [classA] })
    campApi.post.mockRejectedValueOnce(new CampIntegrationError(503, 503, 'unavailable'))
    const wrapper = await renderLayout()

    const returnButton = wrapper.findAll('button').find(item => item.text() === '返回营地')!
    await returnButton.trigger('click')
    await flushPromises()

    expect(wrapper.get('.camp-notice').text()).toContain('暂时不可用')
    campApi.post.mockResolvedValueOnce(session)
    const retryButton = wrapper.findAll('button').find(item => item.text() === '重试')!
    await retryButton.trigger('click')
    await flushPromises()

    expect(campApi.post).toHaveBeenCalledTimes(2)
    expect(campApi.open).toHaveBeenCalledWith(session)
  })

  it('rebinds the camp session when returning from camp with another selectable class', async () => {
    campApi.enabled = true
    classesApi.getStudentClasses.mockResolvedValue({ data: [classA, classB] })
    sessionStorage.setItem('wenshu-student-class', JSON.stringify({ userId: demoStudent.id, classId: 700 }))
    campApi.logout.mockResolvedValue(undefined)
    campApi.post.mockResolvedValue({ ...session, classId: 701 })

    await renderLayout({ from: 'camp', classId: '701' })

    expect(campApi.logout).toHaveBeenCalledOnce()
    expect(campApi.post).toHaveBeenCalledWith('wen-token', 701)
    expect(campApi.open).not.toHaveBeenCalled()
    expect(studentScope.classId).toBe(701)
    expect(routerMock.replace).toHaveBeenCalledWith({ path: '/student/home', query: {} })
  })

  it('rejects a camp return class outside the student classes and shows the reason', async () => {
    campApi.enabled = true
    classesApi.getStudentClasses.mockResolvedValue({ data: [classA] })
    const wrapper = await renderLayout({ from: 'camp', classId: '999' })

    expect(campApi.post).not.toHaveBeenCalled()
    expect(campBridge.reason).toBe('bad-request')
    expect(wrapper.get('.camp-notice').text()).toContain('无效')
    expect(studentScope.classId).toBe(700)
  })

  it('opens camp after the first multi-class selection when auto entry is pending', async () => {
    campApi.enabled = true
    classesApi.getStudentClasses.mockResolvedValue({ data: [classA, classB] })
    campApi.post.mockResolvedValue(session)
    const wrapper = await renderLayout()
    campBridge.autoEnter = true

    wrapper.findComponent(ElSelect).vm.$emit('change', 700)
    await flushPromises()

    expect(campApi.post).toHaveBeenCalledWith('wen-token', 700)
    expect(campApi.open).toHaveBeenCalledWith(session)
  })

  it('revalidates and rebinds when a camp return query arrives inside the SPA', async () => {
    campApi.enabled = true
    classesApi.getStudentClasses.mockResolvedValue({ data: [classA, classB] })
    sessionStorage.setItem('wenshu-student-class', JSON.stringify({ userId: demoStudent.id, classId: 700 }))
    campApi.logout.mockResolvedValue(undefined)
    campApi.post.mockResolvedValue({ ...session, classId: 701 })
    await renderLayout()
    expect(studentScope.classId).toBe(700)

    routerMock.route.query = { from: 'camp', classId: '701' }
    await flushPromises()

    expect(classesApi.getStudentClasses).toHaveBeenCalledTimes(2)
    expect(campApi.logout).toHaveBeenCalledOnce()
    expect(campApi.post).toHaveBeenCalledWith('wen-token', 701)
    expect(campApi.open).not.toHaveBeenCalled()
    expect(studentScope.classId).toBe(701)
    expect(routerMock.replace).toHaveBeenCalledWith({ path: '/student/home', query: {} })
  })
})
