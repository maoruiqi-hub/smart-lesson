import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createRouter, createMemoryHistory } from 'vue-router'
import ElementPlus from 'element-plus'

vi.mock('../../api', () => ({
  getTaskList: vi.fn(),
  getMySubmissions: vi.fn(),
  addTask: vi.fn(),
  updateTask: vi.fn(),
  deleteTask: vi.fn(),
  toggleTaskStatus: vi.fn()
}))
vi.mock('../../data/gameAssetManifest', () => ({
  gameBackgrounds: { mapAct1: '/bg.jpg' },
  referenceTokenIcons: { magicOrb: '/orb.png' }
}))
vi.mock('../../utils/authContext', () => ({
  getCurrentUser: () => ({ role: 'student', studentNo: '7701', id: '7701' }),
  getStudentId: () => '7701'
}))

import { getTaskList, getMySubmissions } from '../../api'
import TaskList from '../TaskList.vue'

const tasks = [
  { taskNo: '501', taskName: '索引练习', taskType: 'quiz', status: 'published', studentStatus: 'completed', score: 20 },
  { taskNo: '503', taskName: '切片变式', taskType: '编程作业', status: 'published', studentStatus: 'returned', score: 20 },
  { taskNo: '505', taskName: '分支练习', taskType: '编程作业', status: 'published', studentStatus: 'pending', score: 10 }
]

const mountList = async (path, taskRows = tasks) => {
  getTaskList.mockResolvedValue({ data: { code: 200, data: taskRows.map(t => ({ ...t })) } })
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/task/:courseCode', name: 'TaskList', component: { template: '<div/>' } },
      { path: '/quiz/take/:taskNo', name: 'QuizTake', component: { template: '<div/>' } },
      { path: '/task/:courseCode/submit/:taskNo', name: 'TaskSubmit', component: { template: '<div/>' } }
    ]
  })
  await router.push(path)
  await router.isReady()
  const wrapper = mount(TaskList, { global: { plugins: [ElementPlus, router] } })
  await flushPromises()
  return { wrapper, router }
}

describe('TaskList 学生学习状态筛选', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getMySubmissions.mockResolvedValue({ data: { code: 200, data: [] } })
  })

  it('state=returned 只展示被退回任务，并可清除筛选查看全部', async () => {
    const { wrapper, router } = await mountList('/task/1?state=returned&from=home')
    expect(wrapper.find('[data-testid="task-state-filter"]').text()).toContain('已退回')
    expect(wrapper.findAll('.challenge-card')).toHaveLength(1)
    expect(wrapper.text()).toContain('切片变式')
    expect(wrapper.text()).not.toContain('索引练习')

    const clear = wrapper.findAll('button').find(b => b.text().includes('清除筛选'))
    await clear.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.query.state).toBeUndefined()
    expect(wrapper.findAll('.challenge-card')).toHaveLength(3)
  })

  it('state=overdue 没有匹配任务时显示空态提示', async () => {
    const { wrapper } = await mountList('/task/1?state=overdue')
    expect(wrapper.findAll('.challenge-card')).toHaveLength(0)
    expect(wrapper.find('.challenge-empty').text()).toContain('没有“已逾期”状态的任务')
  })

  it('真实任务响应无 studentStatus 时由本人最新提交与截止时间推导筛选状态', async () => {
    const realTasks = [
      { taskNo: '601', taskName: '已批改作业', taskType: '编程作业', status: 'published', deadline: '2026-12-01 10:00:00' },
      { taskNo: '602', taskName: '被退回作业', taskType: '编程作业', status: 'published', deadline: '2026-12-01 10:00:00' },
      { taskNo: '603', taskName: '待批改作业', taskType: '编程作业', status: 'published' },
      { taskNo: '604', taskName: '已逾期作业', taskType: '编程作业', status: 'published', deadline: '2026-12-01 10:00:00' }
    ]
    getMySubmissions.mockResolvedValue({
      data: {
        code: 200,
        data: [
          { taskNo: '601', submissionId: 's1', attemptNumber: 1, status: 'graded', submitTime: '2026-11-30 09:00:00' },
          { taskNo: '602', submissionId: 's2', attemptNumber: 1, status: 'returned', submitTime: '2026-11-30 09:00:00' },
          { taskNo: '603', submissionId: 's3', attemptNumber: 1, status: 'submitted', submitTime: '2026-12-10 09:00:00' }
        ]
      }
    })
    const overdue = await mountList('/task/1?state=overdue', realTasks)
    expect(overdue.wrapper.findAll('.challenge-card')).toHaveLength(1)
    expect(overdue.wrapper.text()).toContain('已逾期作业')
    overdue.wrapper.unmount()

    const returned = await mountList('/task/1?state=returned', realTasks)
    expect(returned.wrapper.findAll('.challenge-card')).toHaveLength(1)
    expect(returned.wrapper.text()).toContain('被退回作业')
    returned.wrapper.unmount()

    const submitted = await mountList('/task/1?state=submitted', realTasks)
    expect(submitted.wrapper.findAll('.challenge-card')).toHaveLength(1)
    expect(submitted.wrapper.text()).toContain('待批改作业')
    submitted.wrapper.unmount()

    const completed = await mountList('/task/1?state=completed', realTasks)
    expect(completed.wrapper.findAll('.challenge-card')).toHaveLength(1)
    expect(completed.wrapper.text()).toContain('已批改作业')
    expect(completed.wrapper.text()).not.toContain('已逾期作业')
    completed.wrapper.unmount()
  })
})
