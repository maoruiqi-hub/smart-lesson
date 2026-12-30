import { afterEach, expect, it, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import TeacherTaskSubmissionsView from '../src/views/teacher/TeacherTaskSubmissionsView.vue'
import { defaults, type Desk, type ExamAdvice, type ReviewRound } from '../src/api/grading'

const request = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn(), put: vi.fn() }))
vi.mock('../src/api/request', () => ({ default: request }))
vi.mock('vue-router', () => ({
  onBeforeRouteLeave: vi.fn(), onBeforeRouteUpdate: vi.fn(),
  useRoute: () => ({ params: { taskId: '17' }, query: {} }),
  useRouter: () => ({ back: vi.fn(), push: vi.fn() }),
}))
vi.mock('../src/stores/user', () => ({ useUserStore: () => ({ state: { user: { id: 9 } } }) }))
vi.mock('../src/stores/teaching', () => ({
  teaching: { classes: [{ id: 3, className: 'Python 01 班', semester: '2026-1' }] },
}))
enableAutoUnmount(afterEach)
afterEach(() => { vi.resetAllMocks() })

const url = '/api/grading/tasks/17/items/81'
const nextUrl = '/api/grading/tasks/17/items/82'
const first: ReviewRound = {
  suggestionId: 41, teacherNote: '检查边界条件', teacherReply: '第 2 题缺少空列表的示例。', score: 7, overallComment: '请补充测试。',
}
const second: ReviewRound = {
  suggestionId: 48, teacherNote: '第 2 题最后一句举例了吗？', teacherReply: '末句说明了空列表，应补回 1 分。', score: 8, overallComment: '示例合理。',
}
function advice(questionId: number, score: number, comment: string): ExamAdvice {
  return {
    questionId, score, maxScore: 5, comment, analysis: '有待补充', basis: '教师评分要点',
    gradingPoints: [{ name: '边界条件', score, maxScore: 5, reason: '提到了空列表', evidence: '空列表', issue: '无' }],
    missingPoints: [], improvements: [], reviewFlags: [],
  }
}
function desk(...rounds: ReviewRound[]): Desk {
  const latest = rounds.at(-1)
  return {
    revision: 'v' + rounds.length, state: latest ? 'SUGGESTED' : 'PENDING', history: [], scope: '主观题静态评阅',
    blocks: [], warning: '', rubric: defaults(), rounds,
    suggestion: latest ? {
      suggestionId: latest.suggestionId, score: latest.score, overallComment: latest.overallComment,
      questions: [advice(22, latest.score - 4, '请补充非空示例'), advice(23, 4, '请说明返回值')],
    } : {},
  }
}

async function openExam(initial = desk()) {
  const published = initial.state === 'PUBLISHED'
  const graded = published || initial.state === 'CONFIRMED'
  const records = [11, 12].map(id => ({ id, studentNo: String(id), name: '学生' + id, classId: 3 }))
  const attempts = records.map(({ id }) => ({
    id: id + 70, studentId: id, submittedAt: '2026-10-20T12:10:00', saveRevision: 6,
    status: graded ? 'GRADED' : 'SUBMITTED', totalScore: graded ? 11 : null,
    answerJson: JSON.stringify([
      { questionId: 21, answer: 'A', correct: true, score: 2 },
      { questionId: 22, answer: '空列表求和是零。', score: graded ? 5 : null },
      { questionId: 23, answer: '使用 sum。', score: graded ? 4 : null },
    ]),
  }))
  const resources: Record<string, unknown> = {
    '/api/tasks/17': { id: 17, classId: 3, taskTitle: '函数测验', taskType: 'EXAM', status: published ? 'GRADED' : 'PUBLISHED' },
    '/api/tasks/17/exam-paper': {
      paperTitle: 'Python 测验', totalScore: 12,
      questions: [
        { id: 21, stem: '选择函数名', questionType: 'SINGLE', questionScore: 2, answerJson: '"A"' },
        { id: 22, stem: '说明空列表求和的结果', questionType: 'SHORT', questionScore: 5 },
        { id: 23, stem: '如何求和？', questionType: 'SHORT', questionScore: 5 },
      ],
    },
    '/api/tasks/17/exam-attempts': attempts,
    '/api/tasks/17/submissions': [],
    '/api/teacher/students': { records, total: 2 },
    [url]: initial, [nextUrl]: { ...desk(), revision: 'other' },
  }
  request.get.mockImplementation(async (path: string) => ({ data: resources[path] }))
  request.post.mockResolvedValue({ data: {} })
  const page = mount(TeacherTaskSubmissionsView, {
    global: {
      plugins: [ElementPlus], provide: { showTeacherToast: vi.fn() },
      stubs: { ReviewBatch: true, ReviewTools: true, ReportReview: true },
    },
  })
  await flushPromises()
  return { page, resources }
}

const button = (page: VueWrapper, label: string) => page.findAll('button').find(b => b.text() === label)!
const note = (page: VueWrapper) => page.get<HTMLTextAreaElement>('#grading-note')
const marks = (page: VueWrapper) => page.findAll<HTMLInputElement>('.plain-score-input input')
const comments = (page: VueWrapper) => page.findAll<HTMLTextAreaElement>('.exam-question textarea')

it('混合卷可一键评估，给出主观题小计，教师分与客观题判分保持独立', async () => {
  const { page, resources } = await openExam()
  expect(request.post).not.toHaveBeenCalled()
  expect(page.get('.exam-review').text()).toContain('简答题智能批改')
  expect(page.get('.exam-paper-head').text()).toContain('客观题 2 分')
  expect(button(page, '按要求评估').attributes('disabled')).toBeDefined()
  resources[url] = desk({ ...first, teacherNote: '' })
  await button(page, '一键评估').trigger('click')
  await flushPromises()
  expect(request.post).toHaveBeenCalledExactlyOnceWith(url + '/generate?force=false',
    { revision: 'v0', teacherNote: '' }, expect.anything())
  expect(page.get('.exam-scores').text()).toContain('7 / 10')
  expect(page.get('.response').text()).toContain(first.teacherReply)
  expect(page.get('.exam-paper-footer').text()).toContain('待评 2 题')
  expect(marks(page).map(m => m.element.value)).toEqual(['', ''])
  await button(page, '采用建议分').trigger('click')
  expect(marks(page).map(m => m.element.value)).toEqual(['3', ''])
  expect(comments(page)[0]!.element.value).toBe('')
  await button(page, '采用全部建议分').trigger('click')
  expect(page.get('.exam-paper-footer').text()).toContain('全卷 9 / 12')
  expect(request.post).toHaveBeenCalledTimes(1)
  expect(request.put).not.toHaveBeenCalled()
})

it('按要求评估和追问使用最新版本，保留教师修改，明确采纳并确认后只提交主观题', async () => {
  const { page, resources } = await openExam()
  await note(page).setValue('  ' + first.teacherNote + '  ')
  expect(button(page, '一键评估').attributes('disabled')).toBeDefined()
  resources[url] = desk(first)
  await button(page, '按要求评估').trigger('click')
  await flushPromises()
  expect(request.post).toHaveBeenNthCalledWith(1, url + '/generate?force=false',
    { revision: 'v0', teacherNote: first.teacherNote }, expect.anything())
  expect(button(page, '发送并复评').attributes('disabled')).toBeDefined()
  await marks(page)[0]!.setValue('4.5')
  await comments(page)[0]!.setValue('教师手动点评')
  await note(page).setValue(second.teacherNote)
  resources[url] = desk(first, second)
  await button(page, '发送并复评').trigger('click')
  await flushPromises()
  expect(request.post).toHaveBeenNthCalledWith(2, url + '/generate?force=true',
    { revision: 'v1', suggestionId: first.suggestionId, teacherNote: second.teacherNote }, expect.anything())
  expect(page.get('.earlier').text()).toContain(first.teacherReply)
  expect(page.get('.response').text()).toContain(second.teacherReply)
  expect(marks(page)[0]!.element.value).toBe('4.5')
  expect(comments(page)[0]!.element.value).toBe('教师手动点评')
  expect(note(page).element.value).toBe('')
  await button(page, '采用评分与评语').trigger('click')
  expect(marks(page).map(m => m.element.value)).toEqual(['4', '4'])
  expect(comments(page).map(m => m.element.value)).toEqual(['请补充非空示例', '请说明返回值'])
  await marks(page)[0]!.setValue('5')
  await comments(page)[0]!.setValue('已核实示例')
  expect(page.get('.exam-paper-footer').text()).toContain('全卷 11 / 12')
  expect(request.post).toHaveBeenCalledTimes(2)
  resources[url] = { ...desk(first, second), state: 'CONFIRMED' }
  await button(page, '确认评分').trigger('click')
  await flushPromises()
  expect(request.post).toHaveBeenCalledTimes(3)
  expect(request.post).toHaveBeenNthCalledWith(3, url + '/confirmed', {
    revision: 'v2', suggestionId: second.suggestionId, examRevision: 6, share: false,
    answers: [
      { questionId: 22, score: 5, comment: '已核实示例' },
      { questionId: 23, score: 4, comment: '请说明返回值' },
    ],
  }, expect.anything())
  expect(request.put).not.toHaveBeenCalled()
  expect(page.find('#grading-note').exists()).toBe(false)
})

it('切换答卷时清空追问，不将迟到的评估结果带入下一位学生', async () => {
  const { page, resources } = await openExam(desk(first))
  let finish!: (value: unknown) => void
  request.post.mockReturnValueOnce(new Promise(resolve => { finish = resolve }))
  await note(page).setValue(second.teacherNote)
  await button(page, '发送并复评').trigger('click')
  await button(page, '下一份').trigger('click')
  await flushPromises()
  expect(page.get('.submission-name').text()).toContain('学生12')
  expect(note(page).element.value).toBe('')
  resources[url] = desk(first, second)
  finish({ data: {} })
  await flushPromises()
  expect(page.find('.response').exists()).toBe(false)
  expect(page.find('.ai-grading-reason').exists()).toBe(false)
  await button(page, '一键评估').trigger('click')
  await flushPromises()
  expect(request.post).toHaveBeenLastCalledWith(nextUrl + '/generate?force=false',
    { revision: 'other', teacherNote: '' }, expect.anything())
})

it('复评失败不重置教师输入和上一轮建议', async () => {
  const { page } = await openExam(desk(first))
  request.post.mockRejectedValueOnce({ response: { data: { message: '评分服务暂不可用' } } })
  await marks(page)[0]!.setValue('2')
  await note(page).setValue(second.teacherNote)
  await button(page, '发送并复评').trigger('click')
  await flushPromises()
  expect(page.get('[role="alert"]').text()).toContain('评分服务暂不可用')
  expect(note(page).element.value).toBe(second.teacherNote)
  expect(page.get('.response').text()).toContain(first.teacherReply)
  expect(marks(page)[0]!.element.value).toBe('2')
  expect(button(page, '发送并复评').attributes('disabled')).toBeUndefined()
})

it('已发布的考试只展示建议与分数，禁止评估、采纳和保存', async () => {
  const { page } = await openExam({ ...desk(first), state: 'PUBLISHED' })
  expect(page.get('.exam-review').text()).toContain('成绩已发布')
  expect(page.get('.response').text()).toContain(first.teacherReply)
  expect(page.find('#grading-note').exists()).toBe(false)
  expect(page.find('.exam-paper-footer button').exists()).toBe(false)
  expect(page.text()).not.toContain('采用')
  expect(marks(page)).toHaveLength(2)
  for (const field of [...marks(page), ...comments(page)]) expect(field.element.disabled).toBe(true)
  expect(request.post).not.toHaveBeenCalled()
  expect(request.put).not.toHaveBeenCalled()
})
