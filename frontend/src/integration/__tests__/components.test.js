import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'

const { retryIntegrationSession, routeState, routerMock } = vi.hoisted(() => ({
  retryIntegrationSession: vi.fn(),
  routeState: { name: 'DataCenter' },
  routerMock: { replace: vi.fn() }
}))
vi.mock('vue-router', () => ({
  useRoute: () => routeState,
  useRouter: () => routerMock
}))
vi.mock('../guard', async importOriginal => {
  const actual = await importOriginal()
  return { ...actual, retryIntegrationSession }
})

import IntegrationBanner from '../components/IntegrationBanner.vue'
import IntegrationUnavailable from '../../views/IntegrationUnavailable.vue'
import { INTEGRATION_SESSION_KEY, integrationState } from '../session'

const original = process.env.VUE_APP_COURSEWEAVE_URL
const storedSession = {
  userId: 700001,
  studentNo: '7701',
  name: '演示同学',
  role: 'student',
  courseCode: '1',
  courseName: 'Python 序列基础',
  classId: 700,
  courseId: 700
}

beforeEach(() => {
  localStorage.clear()
  sessionStorage.clear()
  integrationState.status = 'idle'
  integrationState.message = ''
  integrationState.session = null
  routeState.name = 'DataCenter'
  retryIntegrationSession.mockReset().mockResolvedValue({ status: 'ready' })
  process.env.VUE_APP_COURSEWEAVE_URL = 'http://127.0.0.1:5173'
})

afterEach(() => {
  if (original === undefined) delete process.env.VUE_APP_COURSEWEAVE_URL
  else process.env.VUE_APP_COURSEWEAVE_URL = original
})

describe('联通降级界面', () => {
  it('横幅仅在服务不可用且非提示页时出现，并提供重试与文枢工作区固定链接', async () => {
    const wrapper = mount(IntegrationBanner)
    expect(wrapper.find('[data-testid="courseweave-banner"]').exists()).toBe(false)

    integrationState.status = 'unavailable'
    integrationState.message = '文枢服务暂时不可用，请稍后重试。'
    integrationState.session = storedSession
    await wrapper.vm.$nextTick()
    expect(wrapper.text()).toContain('文枢服务暂时不可用，请稍后重试。')
    const link = wrapper.find('a')
    expect(link.text()).toBe('文枢工作区')
    expect(link.attributes('href')).toBe('http://127.0.0.1:5173/student/home?from=camp&classId=700')
    expect(link.attributes('target')).toBeUndefined()
    await wrapper.find('button').trigger('click')
    expect(retryIntegrationSession).toHaveBeenCalledWith(routerMock)

    integrationState.status = 'checking'
    await wrapper.vm.$nextTick()
    expect(wrapper.find('[data-testid="courseweave-banner"]').exists()).toBe(false)

    integrationState.status = 'unavailable'
    routeState.name = 'IntegrationUnavailable'
    await wrapper.vm.$nextTick()
    expect(wrapper.find('[data-testid="courseweave-banner"]').exists()).toBe(false)
  })

  it('提示页展示本地原因、重试按钮与工作区入口，没有班级时仍使用固定路径', async () => {
    integrationState.session = storedSession
    integrationState.status = 'unavailable'
    integrationState.message = '当前班级尚未绑定营地课程，请返回文枢工作区查看。'
    const wrapper = mount(IntegrationUnavailable)
    expect(wrapper.find('[data-testid="integration-unavailable"]').exists()).toBe(true)
    expect(wrapper.find('[role="alert"]').text()).toContain('当前班级尚未绑定营地课程')
    expect(wrapper.find('a').attributes('href')).toBe('http://127.0.0.1:5173/student/home?from=camp&classId=700')
    integrationState.status = 'checking'
    await wrapper.vm.$nextTick()
    expect(wrapper.find('button').attributes('disabled')).toBeDefined()
    expect(wrapper.find('button').text()).toBe('正在重试…')
    integrationState.status = 'unavailable'
    await wrapper.vm.$nextTick()
    await wrapper.find('button').trigger('click')
    expect(retryIntegrationSession).toHaveBeenCalledWith(routerMock)

    integrationState.session = null
    integrationState.message = ''
    await wrapper.vm.$nextTick()
    expect(wrapper.find('[role="alert"]').text()).toContain('文枢服务暂时不可用，请稍后重试。')
    expect(wrapper.find('a').attributes('href')).toBe('http://127.0.0.1:5173/student/home?from=camp')
  })
})
