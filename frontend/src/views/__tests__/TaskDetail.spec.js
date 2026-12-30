import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createRouter, createMemoryHistory } from 'vue-router'
import ElementPlus from 'element-plus'

const auth = vi.hoisted(() => ({ user: { role: 'student', studentNo: '7701', id: '7701' } }))
const apiMock = vi.hoisted(() => ({
  get: vi.fn(),
  post: vi.fn(),
  getTaskDetail: vi.fn(),
  reportBehaviorLog: vi.fn(() => Promise.resolve()),
  getCourseByCode: vi.fn(),
  submitTask: vi.fn()
}))

vi.mock('../../api', () => ({
  default: { get: apiMock.get, post: apiMock.post },
  getTaskDetail: apiMock.getTaskDetail,
  reportBehaviorLog: apiMock.reportBehaviorLog,
  getCourseByCode: apiMock.getCourseByCode,
  submitTask: apiMock.submitTask
}))
vi.mock('../../data/gameAssetManifest', () => ({ gameBackgrounds: { mapAct1: '/bg.jpg' } }))
vi.mock('../../utils/authContext', () => ({
  getCurrentUser: () => auth.user,
  getStudentId: user => String(user?.studentNo || user?.id || auth.user.studentNo || ''),
  getTeacherId: () => String(auth.user.teacherNo || auth.user.id || ''),
  getCourseId: route => String(route?.query?.courseId || route?.params?.courseCode || route?.params?.code || '')
}))

import TaskDetail from '../TaskDetail.vue'

const ok = data => ({ data: { code: 200, data } })

const mountDetail = async (taskNo, query = 'courseId=1&from=tasks') => {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/task/detail/:taskNo', name: 'TaskDetail', component: { template: '<div/>' } },
      { path: '/task/:courseCode', name: 'TaskList', component: { template: '<div/>' } },
      { path: '/task/:courseCode/submit/:taskNo', name: 'TaskSubmit', component: { template: '<div/>' } },
      { path: '/quiz/take/:taskNo', name: 'QuizTake', component: { template: '<div/>' } },
      { path: '/knowledge-point/:knowledgePointId', name: 'KnowledgePointDetail', component: { template: '<div/>' } },
      { path: '/course/:code/knowledge-graph', name: 'KnowledgeGraph', component: { template: '<div/>' } },
      { path: '/course-resource/:resourceId/preview', name: 'CourseResourcePreview', component: { template: '<div/>' } }
    ]
  })
  await router.push(`/task/detail/${taskNo}?${query}`)
  await router.isReady()
  const wrapper = mount(TaskDetail, {
    global: {
      plugins: [ElementPlus, router],
      stubs: { RouterLink: { props: ['to'], template: '<a :href="to.name"><slot /></a>' } }
    }
  })
  await flushPromises()
  return { wrapper, router }
}

describe('TaskDetail 只读记录等效路径与旧教师入口', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    auth.user = { role: 'student', studentNo: '7701', id: '7701' }
    apiMock.getCourseByCode.mockResolvedValue(ok({ courseName: 'Python 程序设计' }))
    apiMock.reportBehaviorLog.mockResolvedValue(Promise.resolve())
  })

  it('学生从任务列表进入时复用 TaskRecord 只读展示已批改提交，不暴露答题入口', async () => {
    apiMock.get.mockResolvedValue(ok({
      taskNo: '502', courseCode: '1', taskName: '切片测验', taskType: 'quiz', isQuiz: true,
      status: 'published', state: 'graded', studentStatus: 'graded', attempts: 1, maxAttempts: 1,
      score: 20, canSubmit: false,
      records: [{
        submissionId: 's2', attemptNumber: 1, status: 'graded', score: 18,
        submitTime: '2026-12-02 10:00:00', content: '我的答案', feedback: '不错'
      }]
    }))
    const { wrapper } = await mountDetail('502')
    expect(apiMock.get).toHaveBeenCalledWith('/api/student/study/tasks/502')
    const text = wrapper.text()
    expect(text).toContain('我的提交记录')
    expect(text).toContain('已批改')
    expect(text).toContain('18 分')
    expect(text).toContain('我的答案')
    expect(text).toContain('不错')
    expect(text).not.toContain('开始测验')
    expect(text).not.toContain('再次提交')
  })

  it('只剩已取代提交时按已覆盖展示，不误标为待批改', async () => {
    apiMock.get.mockResolvedValue(ok({
      taskNo: '502', courseCode: '1', taskName: '切片测验', taskType: 'quiz', isQuiz: true,
      status: 'published', state: 'pending', studentStatus: 'pending', attempts: 1, maxAttempts: 3,
      score: 20, canSubmit: false,
      records: [{
        submissionId: 's1', attemptNumber: 1, status: 'superseded', score: 10,
        submitTime: '2026-12-01 10:00:00'
      }]
    }))
    const { wrapper } = await mountDetail('502')
    const text = wrapper.text()
    expect(text).toContain('第 1 次 · 已覆盖')
    expect(text).not.toContain('待批改')
  })

  it('教师端保留旧任务详情页并从任务详情接口加载', async () => {
    auth.user = { role: 'teacher', teacherNo: '1', id: '1' }
    apiMock.getTaskDetail.mockResolvedValue(ok({
      taskNo: '503', courseCode: '1', taskType: '编程作业', description: '切片变式', status: 'published', score: 20
    }))
    const { wrapper } = await mountDetail('503', 'courseId=1')
    expect(apiMock.getTaskDetail).toHaveBeenCalledWith('503')
    expect(apiMock.get).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('切片变式')
    expect(wrapper.text()).toContain('20分')
    expect(wrapper.find('.study').exists()).toBe(false)
    expect(apiMock.reportBehaviorLog).toHaveBeenCalledWith(expect.objectContaining({ actionType: 'task_view' }))
  })
})
