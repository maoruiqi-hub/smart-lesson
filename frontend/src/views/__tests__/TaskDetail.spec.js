import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createRouter, createMemoryHistory } from 'vue-router'
import ElementPlus from 'element-plus'

vi.mock('../../api', () => ({
  getTaskDetail: vi.fn(),
  getMySubmissions: vi.fn(() => Promise.resolve({ data: { code: 200, data: [] } })),
  reportBehaviorLog: vi.fn(() => Promise.resolve())
}))
vi.mock('../../data/gameAssetManifest', () => ({ gameBackgrounds: { mapAct1: '/bg.jpg' } }))
vi.mock('../../utils/authContext', () => ({
  getCurrentUser: () => ({ role: 'student', studentNo: '7701', id: '7701' }),
  getStudentId: () => '7701',
  getTeacherId: () => '1'
}))

import { getTaskDetail, getMySubmissions } from '../../api'
import TaskDetail from '../TaskDetail.vue'

const mountDetail = async (taskNo, task, query = 'courseId=1&from=home') => {
  getTaskDetail.mockResolvedValue({ data: { code: 200, data: task } })
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/task/detail/:taskNo', name: 'TaskDetail', component: { template: '<div/>' } },
      { path: '/quiz/take/:taskNo', name: 'QuizTake', component: { template: '<div/>' } },
      { path: '/task/:courseCode/submit/:taskNo', name: 'TaskSubmit', component: { template: '<div/>' } }
    ]
  })
  await router.push(`/task/detail/${taskNo}?${query}`)
  await router.isReady()
  const wrapper = mount(TaskDetail, { global: { plugins: [ElementPlus, router] } })
  await flushPromises()
  return { wrapper, router }
}

describe('TaskDetail 任务完成入口', () => {
  beforeEach(() => { vi.clearAllMocks() })

  it('普通任务可跳转到提交页', async () => {
    const { wrapper, router } = await mountDetail('503', {
      taskNo: '503', taskType: '编程作业', taskName: '切片变式', status: 'published', score: 20
    })
    const button = wrapper.find('.task-actions button')
    expect(button.text()).toContain('去完成作业')
    await button.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.name).toBe('TaskSubmit')
    expect(router.currentRoute.value.params).toMatchObject({ courseCode: '1', taskNo: '503' })
  })

  it('测验任务可跳转到答题页', async () => {
    const { wrapper, router } = await mountDetail('502', {
      taskNo: '502', taskType: 'quiz', taskName: '切片测验', status: 'published', score: 20
    })
    const button = wrapper.find('.task-actions button')
    expect(button.text()).toContain('开始答题')
    await button.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.name).toBe('QuizTake')
    expect(router.currentRoute.value.params.taskNo).toBe('502')
  })

  it('已关闭任务禁用完成按钮并说明原因', async () => {
    const { wrapper } = await mountDetail('504', {
      taskNo: '504', taskType: '编程作业', taskName: '关闭任务', status: 'closed', score: 10
    })
    const button = wrapper.find('.task-actions button')
    expect(button.attributes('disabled')).toBeDefined()
    expect(wrapper.find('.task-hint').text()).toContain('已关闭')
  })

  it('从任务列表查看完成的测验记录时只读展示本人提交，不提供进入答题页的入口', async () => {
    getMySubmissions.mockResolvedValue({ data: { code: 200, data: [
      { submissionId: 's1', taskNo: '502', attemptNumber: 1, status: 'superseded', score: 10, submitTime: '2026-12-01 10:00:00' },
      { submissionId: 's2', taskNo: '502', attemptNumber: 2, status: 'graded', score: 18, submitTime: '2026-12-02 10:00:00', content: '我的答案', feedback: '不错' },
      { submissionId: 's3', taskNo: '999', attemptNumber: 1, status: 'graded', score: 99, submitTime: '2026-12-03 10:00:00' }
    ] } })
    const { wrapper } = await mountDetail('502', {
      taskNo: '502', taskType: 'quiz', taskName: '切片测验', status: 'published', score: 20
    }, 'courseId=1&from=tasks')
    expect(wrapper.find('.task-actions').exists()).toBe(false)
    expect(wrapper.find('.task-record').text()).toContain('我的提交记录（只读）')
    expect(wrapper.find('.task-record').text()).toContain('已批改')
    expect(wrapper.find('.task-record').text()).toContain('18分')
    expect(wrapper.find('.task-record').text()).toContain('我的答案')
    expect(wrapper.find('.task-record').text()).toContain('不错')
    expect(wrapper.find('.task-record').text()).not.toContain('99分')
  })
})
