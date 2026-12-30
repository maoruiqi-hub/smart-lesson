import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import CourseweaveEntry from './CourseweaveEntry.vue'
import { INTEGRATION_SESSION_KEY, integrationState } from '../../integration/session'

const original = process.env.VUE_APP_COURSEWEAVE_URL
const storedSession = classId => ({
  userId: 700001,
  studentNo: '7701',
  name: '演示同学',
  role: 'student',
  courseCode: '1',
  courseName: 'Python 序列基础',
  classId,
  courseId: 700
})

beforeEach(() => {
  localStorage.clear()
  integrationState.session = null
  process.env.VUE_APP_COURSEWEAVE_URL = 'http://127.0.0.1:5173'
})

afterEach(() => {
  if (original === undefined) delete process.env.VUE_APP_COURSEWEAVE_URL
  else process.env.VUE_APP_COURSEWEAVE_URL = original
})

describe('营地文枢入口', () => {
  it('按当前班级生成整页同标签的正式作业、成绩与工作区链接', () => {
    integrationState.session = storedSession(700)
    const wrapper = mount(CourseweaveEntry)
    const links = wrapper.findAll('a')
    expect(links.map(link => link.text())).toEqual(['正式作业与考试', '课程成绩', '文枢工作区'])
    expect(links.map(link => link.attributes('href'))).toEqual([
      'http://127.0.0.1:5173/student/tasks?from=camp&classId=700',
      'http://127.0.0.1:5173/student/grades?from=camp&classId=700',
      'http://127.0.0.1:5173/student/home?from=camp&classId=700'
    ])
    for (const link of links) {
      expect(link.attributes('target')).toBeUndefined()
      expect(link.attributes('href')).not.toContain('token')
      expect(link.attributes('href')).not.toContain('redirect')
    }
  })

  it('切换班级后链接同步更新，且可按已存储会话渲染', async () => {
    localStorage.setItem(INTEGRATION_SESSION_KEY, JSON.stringify(storedSession(701)))
    const wrapper = mount(CourseweaveEntry)
    expect(wrapper.findAll('a')[0].attributes('href')).toContain('classId=701')
    integrationState.session = storedSession(700)
    await wrapper.vm.$nextTick()
    expect(wrapper.findAll('a')[0].attributes('href')).toContain('classId=700')
  })

  it('未配置文枢地址或当前没有班级绑定时不显示入口', () => {
    localStorage.setItem(INTEGRATION_SESSION_KEY, JSON.stringify(storedSession(700)))
    delete process.env.VUE_APP_COURSEWEAVE_URL
    expect(mount(CourseweaveEntry).find('[data-testid="courseweave-entry"]').exists()).toBe(false)
    process.env.VUE_APP_COURSEWEAVE_URL = 'http://127.0.0.1:5173'
    localStorage.clear()
    expect(mount(CourseweaveEntry).find('[data-testid="courseweave-entry"]').exists()).toBe(false)
  })

  it('入口不发起游戏开局或成绩提交请求', () => {
    integrationState.session = storedSession(700)
    const wrapper = mount(CourseweaveEntry)
    expect(wrapper.find('nav').attributes('aria-label')).toBe('文枢学习')
    expect(wrapper.html()).not.toContain('button')
  })
})
