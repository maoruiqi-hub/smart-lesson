import { beforeEach, expect, it, vi } from 'vitest'
import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import StudentHomeView from '../src/views/student/StudentHomeView.vue'
import { showStudentFileName } from '../src/utils/studentFileLabel'

const api = vi.hoisted(() => ({
  tasks: vi.fn(), grade: vi.fn(), resources: vi.fn(), report: vi.fn(), reminders: vi.fn(),
  resume: vi.fn(), push: vi.fn(), join: vi.fn(), refresh: vi.fn(),
}))
vi.mock('vue-router', () => ({ useRouter: () => ({ push: api.push }) }))
vi.mock('../src/stores/user', () => ({ useUserStore: () => ({ state: { user: { id: 73 } } }) }))
vi.mock('../src/stores/studentClass', () => ({
  studentScope: { classId: 27 }, refreshStudentClasses: api.refresh,
  currentClass: { value: { className: '一班', courseInfo: { catalogNodes: [] } } },
}))
vi.mock('../src/api/classes', () => ({ joinByInviteCode: api.join }))
vi.mock('../src/api/student', () => ({
  getStudentTasks: api.tasks, getStudentReport: api.report, getContinueLearning: api.resume,
  getStudentReminders: api.reminders,
}))
vi.mock('../src/api/grades', () => ({ getGrades: api.grade }))
vi.mock('../src/api/resources', () => ({ getResources: api.resources }))

beforeEach(() => {
  vi.clearAllMocks()
  api.tasks.mockResolvedValue({ data: [
    { id: 16, taskTitle: '期末测试', studentStatus: 'IN_PROGRESS', taskType: 'EXAM' },
    { id: 17, taskTitle: '已完成的作业', studentStatus: 'GRADED', taskType: 'HOMEWORK' },
  ] })
  api.resume.mockResolvedValue({ data: { asset: 'VIDEO:8', link: '/student/reports?asset=VIDEO:8', progress: 25 } })
  api.grade.mockResolvedValue({ data: { records: [{ taskId: 17, taskTitle: '阶段测试', score: 0, totalScore: 50 }] } })
  api.resources.mockResolvedValue({ data: { records: [] } })
  api.report.mockResolvedValue({ data: { totalTasks: 2, completedTasks: 1, gradedCount: 1, averageScore: 0, completionRate: 50 } })
  const grade = { type: 'GRADE', title: '成绩已发布', description: '一班', link: '/student/grades' }
  api.reminders.mockResolvedValue({ data: [grade, grade, { ...grade, title: '成绩已更正' }] })
})

async function renderHome() {
  const view = mount(StudentHomeView, { global: { plugins: [ElementPlus], stubs: { RouterLink: RouterLinkStub } } })
  await flushPromises()
  return view
}

it('uses the selected class for every panel and retains exam, video and grade links', async () => {
  const view = await renderHome()
  for (const call of [api.tasks, api.resume, api.report, api.reminders]) expect(call).toHaveBeenCalledWith(27)
  expect(api.grade).toHaveBeenCalledWith({ classId: 27, studentId: 73 })
  expect(api.resources).toHaveBeenCalledWith(expect.objectContaining({ classId: 27 }))
  const targets = view.findAllComponents(RouterLinkStub).map(link => link.props('to'))
  expect(targets).toContain('/student/tasks/16/quiz')
  expect(targets).not.toContain('/student/tasks/17')
  expect(targets).toContain('/student/reports?asset=VIDEO:8')
  expect(targets).toContainEqual({ path: '/student/grades', query: { taskId: 17 } })
  expect(view.get('.grade-row').text()).toContain('0 / 50')
  expect(view.findAll('.timeline-item')).toHaveLength(2)
  expect(view.get('.reminders').text()).toContain('成绩已发布（2 项）')
  view.unmount()
})

it('passes an editable draft without a question in the URL', async () => {
  const view = await renderHome()
  await view.get('.ai-card textarea').setValue('  如何遍历字典？ ')
  await view.get('.ai-card').trigger('submit')
  expect(api.push).toHaveBeenCalledWith({ path: '/student/ai-assistant', state: { studentQuestionDraft: '如何遍历字典？' } })
  view.unmount()
})

it('uses the class returned by the join API before opening the course', async () => {
  api.join.mockResolvedValue({ data: { id: 35 } })
  const view = await renderHome()
  await view.get('.join-class form').trigger('submit')
  expect(api.join).not.toHaveBeenCalled()
  await view.get('.join-class input').setValue(' JOIN ')
  await view.get('.join-class form').trigger('submit')
  await flushPromises()
  expect(api.join).toHaveBeenCalledWith('JOIN')
  expect(api.refresh).toHaveBeenCalledWith(35)
  expect(api.push).toHaveBeenCalledWith('/student/courses')
  view.unmount()
})

it('hides redundant resource names and generated IDs while keeping descriptive filenames', () => {
  expect(showStudentFileName('loops.py', 'loops')).toBe(false)
  expect(showStudentFileName('b5f82075-7169-4f61-ad28-dd0a36f740f5.mp4')).toBe(false)
  expect(showStudentFileName('循环示例.py', '课堂代码')).toBe(true)
})
