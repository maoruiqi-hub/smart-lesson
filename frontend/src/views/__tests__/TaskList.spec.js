import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createRouter, createMemoryHistory } from 'vue-router'
import ElementPlus from 'element-plus'

const auth = vi.hoisted(() => ({ user: { role: 'student', studentNo: '7701', id: '7701' } }))
const apiMock = vi.hoisted(() => ({
  get: vi.fn(),
  post: vi.fn(),
  getTaskList: vi.fn(),
  getTaskDetail: vi.fn(),
  addTask: vi.fn(),
  updateTask: vi.fn(),
  deleteTask: vi.fn(),
  toggleTaskStatus: vi.fn(),
  getCourseByCode: vi.fn(),
  submitTask: vi.fn(),
  getStudentWrongQuestions: vi.fn()
}))

vi.mock('../../api', () => ({
  default: { get: apiMock.get, post: apiMock.post },
  getTaskList: apiMock.getTaskList,
  getTaskDetail: apiMock.getTaskDetail,
  addTask: apiMock.addTask,
  updateTask: apiMock.updateTask,
  deleteTask: apiMock.deleteTask,
  toggleTaskStatus: apiMock.toggleTaskStatus,
  getCourseByCode: apiMock.getCourseByCode,
  submitTask: apiMock.submitTask,
  getStudentWrongQuestions: apiMock.getStudentWrongQuestions
}))
vi.mock('../../data/gameAssetManifest', () => ({
  gameBackgrounds: { mapAct1: '/bg.jpg' },
  referenceTokenIcons: { magicOrb: '/orb.png' }
}))
vi.mock('../../utils/authContext', () => ({
  getCurrentUser: () => auth.user,
  getStudentId: user => String(user?.studentNo || user?.id || auth.user.studentNo || ''),
  getTeacherId: () => String(auth.user.teacherNo || auth.user.id || ''),
  getCourseId: route => String(route?.query?.courseId || route?.params?.courseCode || route?.params?.code || '')
}))

import TaskList from '../TaskList.vue'

const ok = data => ({ data: { code: 200, data } })

const mountList = async path => {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/task/detail/:taskNo', name: 'TaskDetail', component: { template: '<div/>' } },
      { path: '/task/:courseCode', name: 'TaskList', component: { template: '<div/>' } },
      { path: '/quiz/take/:taskNo', name: 'QuizTake', component: { template: '<div/>' } },
      { path: '/task/:courseCode/submit/:taskNo', name: 'TaskSubmit', component: { template: '<div/>' } },
      { path: '/knowledge-point/:knowledgePointId', name: 'KnowledgePointDetail', component: { template: '<div/>' } },
      { path: '/course/:code/knowledge-graph', name: 'KnowledgeGraph', component: { template: '<div/>' } },
      { path: '/course-resource/:resourceId/preview', name: 'CourseResourcePreview', component: { template: '<div/>' } }
    ]
  })
  await router.push(path)
  await router.isReady()
  const wrapper = mount(TaskList, {
    global: {
      plugins: [ElementPlus, router],
      stubs: { RouterLink: { props: ['to'], template: '<a :href="to.name"><slot /></a>' } }
    }
  })
  await flushPromises()
  return { wrapper, router }
}

describe('TaskList 学生学习任务等效入口与旧教师列表', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    auth.user = { role: 'student', studentNo: '7701', id: '7701' }
    apiMock.getCourseByCode.mockResolvedValue(ok({ courseName: 'Python 程序设计' }))
  })

  it('学生端复用 TaskBoard，按 state 筛选并可切回全部任务', async () => {
    apiMock.get.mockResolvedValue(ok([
      { taskNo: '501', taskName: '索引练习', taskType: 'quiz', status: 'published', state: 'graded', score: 20, records: [], kpIds: [] },
      { taskNo: '503', taskName: '切片变式', taskType: '编程作业', status: 'published', state: 'returned', score: 20, records: [], kpIds: [] },
      { taskNo: '505', taskName: '分支练习', taskType: '编程作业', status: 'published', state: 'pending', score: 10, records: [], kpIds: [] }
    ]))
    const { wrapper, router } = await mountList('/task/1?state=returned')
    expect(apiMock.getTaskList).not.toHaveBeenCalled()
    expect(apiMock.get).toHaveBeenCalledWith('/api/student/study/tasks', { params: { courseCode: '1' } })
    expect(wrapper.findAll('.mission')).toHaveLength(1)
    expect(wrapper.text()).toContain('切片变式')
    expect(wrapper.text()).not.toContain('索引练习')
    const all = wrapper.findAll('button').find(b => b.text().includes('全部'))
    await all.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.query.state).toBe('all')
    expect(wrapper.findAll('.mission')).toHaveLength(3)
  })

  it('学生任务逾期状态沿用后端 state 并展示原因提示', async () => {
    apiMock.get.mockResolvedValue(ok([
      {
        taskNo: '601', taskName: '已逾期作业', taskType: '编程作业', status: 'published', state: 'pending',
        overdue: true, allowLate: 0, canSubmit: false, score: 20, deadline: '2026-12-01 10:00:00', records: [], kpIds: []
      }
    ]))
    const { wrapper } = await mountList('/task/1')
    expect(wrapper.findAll('.mission')).toHaveLength(1)
    expect(wrapper.text()).toContain('已截止，不允许迟交')
  })

  it('教师端保留旧任务列表表格与发布表单', async () => {
    auth.user = { role: 'teacher', teacherNo: '1', id: '1' }
    apiMock.getTaskList.mockResolvedValue(ok([
      { taskNo: '501', taskName: '索引练习', taskType: '编程作业', status: 'published', score: 20 }
    ]))
    const { wrapper } = await mountList('/task/1')
    expect(apiMock.getTaskList).toHaveBeenCalledWith('1', { taskType: '', status: '', studentId: '' })
    expect(apiMock.get).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('索引练习')
    expect(wrapper.text()).toContain('发布新任务')
    expect(wrapper.find('.study').exists()).toBe(false)
  })
})
