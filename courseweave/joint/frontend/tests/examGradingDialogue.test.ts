import { afterEach, expect, it, vi } from 'vitest'
import { DOMWrapper, enableAutoUnmount, flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import ElementPlus, { ElMessage } from 'element-plus'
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
afterEach(() => { ElMessage.closeAll(); vi.resetAllMocks() })

const url = '/api/grading/tasks/17/items/81'
const nextUrl = '/api/grading/tasks/17/items/82'
const rubricUrl = '/api/grading/tasks/17/rubric'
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

async function openExam(initial = desk(), taskType = 'EXAM', objective = {
  stem: '选择函数名', questionType: 'SINGLE', optionsJson: '[]', answerJson: '"A"', studentAnswer: 'A',
}) {
  const { studentAnswer, ...question } = objective
  const published = initial.state === 'PUBLISHED'
  const graded = published || initial.state === 'CONFIRMED'
  const records = [11, 12].map(id => ({ id, studentNo: String(id), name: '学生' + id, classId: 3 }))
  const attempts = records.map(({ id }) => ({
    id: id + 70, studentId: id, submittedAt: '2026-10-20T12:10:00', saveRevision: 6,
    status: graded ? 'GRADED' : 'SUBMITTED', totalScore: graded ? 11 : null,
    answerJson: JSON.stringify([
      { questionId: 21, answer: studentAnswer, correct: true, score: 2 },
      { questionId: 22, answer: '空列表求和是零。', score: graded ? 5 : null, comment: published ? '请补充非空示例' : undefined },
      { questionId: 23, answer: '使用 sum。', score: graded ? 4 : null },
    ]),
  }))
  const resources: Record<string, unknown> = {
    '/api/tasks/17': { id: 17, classId: 3, taskTitle: '函数测验', taskType, totalScore: 12, status: published ? 'GRADED' : 'PUBLISHED' },
    [rubricUrl]: initial.rubric,
    '/api/tasks/17/exam-paper': {
      paperTitle: 'Python 测验', totalScore: 12,
      questions: [
        { id: 21, ...question, questionScore: 2 },
        { id: 22, stem: '说明空列表求和的结果', questionType: 'SHORT', questionScore: 5, answerJson: '"sum([]) 返回 0。"' },
        { id: 23, stem: '如何求和？', questionType: 'SHORT', questionScore: 5 },
      ],
    },
    '/api/tasks/17/exam-attempts': attempts,
    '/api/tasks/17/submissions': taskType === 'HOMEWORK'
      ? [{ id: 81, studentId: 11, status: 'SUBMITTED', submittedAt: '2026-10-20T12:10:00', submitText: '检查空列表' }]
      : [],
    '/api/teacher/students': { records, total: 2 },
    [url]: initial, [nextUrl]: { ...desk(), revision: 'other' },
  }
  request.get.mockImplementation(async (path: string) => ({ data: resources[path] }))
  request.post.mockResolvedValue({ data: {} })
  const page = mount(TeacherTaskSubmissionsView, {
    global: {
      plugins: [ElementPlus], provide: { showTeacherToast: vi.fn() },
      stubs: { ReviewBatch: true, ReviewTools: true },
    },
  })
  await flushPromises()
  return { page, resources }
}

const button = (page: VueWrapper, label: string) => page.findAll('button').find(b => b.text() === label)!
const note = (page: VueWrapper) => page.get<HTMLTextAreaElement>('#grading-note')
const marks = (page: VueWrapper) => page.findAll<HTMLInputElement>('.plain-score-input input')
const comments = (page: VueWrapper) => page.findAll<HTMLTextAreaElement>('.exam-question textarea')

it.each(['HOMEWORK', 'EXAM'])('%s 保存整体批改要求后保留教师输入，个性化要求随新版本单独提交', async taskType => {
  const initial = desk()
  initial.rubric = { ...defaults(), version: 5, reference: '参考解法', requirements: '核对算法' }
  const { page, resources } = await openExam(initial, taskType)
  expect(page.get('.task-requirements').text()).toContain('核对算法')
  expect(note(page).attributes('aria-label')).toBe('个性化要求')
  await note(page).setValue('检查这份答案的第二段')
  if (taskType === 'HOMEWORK') {
    await page.get('.summary input').setValue('8')
    await page.get('#student-comment').setValue('手写评语')
  } else await marks(page)[0]!.setValue('4')
  await page.get('.task-requirements button').trigger('click')
  await flushPromises()
  const dialog = new DOMWrapper(document.body).get('[role="dialog"]')
  const input = dialog.get<HTMLTextAreaElement>('textarea[aria-label="任务批改要求"]')
  expect(input.element.value).toBe('核对算法')
  await input.setValue('  接受等价解法  ')
  const updated = { ...initial.rubric, requirements: '接受等价解法' }
  const saved = { ...updated, version: 6 }
  request.put.mockResolvedValueOnce({ data: saved })
  resources[url] = { ...desk(), revision: 'after-save', rubric: saved }
  await dialog.get('button.el-button--primary').trigger('click')
  await flushPromises()
  expect(request.put).toHaveBeenCalledExactlyOnceWith(rubricUrl, updated, expect.anything())
  expect(request.post).not.toHaveBeenCalled()
  expect(page.get('.task-requirements button').text()).toBe('接受等价解法')
  expect(note(page).element.value).toBe('检查这份答案的第二段')
  if (taskType === 'HOMEWORK') {
    expect(Number(page.get<HTMLInputElement>('.summary input').element.value)).toBe(8)
    expect(page.get<HTMLTextAreaElement>('#student-comment').element.value).toBe('手写评语')
  } else expect(marks(page)[0]!.element.value).toBe('4')
  await button(page, '按要求评估').trigger('click')
  await flushPromises()
  expect(request.post).toHaveBeenCalledExactlyOnceWith(url + '/generate?force=false',
    { revision: 'after-save', teacherNote: '检查这份答案的第二段' }, expect.anything())
  await note(page).setValue('上一份的补充')
  await button(page, '下一份').trigger('click')
  await flushPromises()
  expect(page.get('.task-requirements button').text()).toBe('接受等价解法')
  expect(page.text()).not.toContain('上一份的补充')
  if (taskType === 'EXAM') expect(note(page).element.value).toBe('')
})

it('没有选中提交时仍可清空任务要求，保存失败后可重试', async () => {
  const initial = desk()
  initial.rubric = { ...defaults(), version: 3, requirements: '核对算法' }
  const { page } = await openExam(initial, 'HOMEWORK')
  await page.get('input[aria-label="学生姓名或学号"]').setValue('无匹配学生')
  expect(page.find('#grading-note').exists()).toBe(false)
  await page.get('.task-requirements button').trigger('click')
  await flushPromises()
  const dialog = new DOMWrapper(document.body).get('[role="dialog"]')
  const save = dialog.get('button.el-button--primary')
  expect(save.attributes('disabled')).toBeDefined()
  await dialog.get('textarea').setValue('  ')
  request.put.mockRejectedValueOnce(new Error('保存失败'))
  await save.trigger('click')
  await flushPromises()
  expect(dialog.get('[role="alert"]').text()).toBe('保存失败')
  expect(page.get('.task-requirements button').text()).toBe('核对算法')
  request.put.mockResolvedValueOnce({ data: { ...initial.rubric, version: 4, requirements: '' } })
  await save.trigger('click')
  await flushPromises()
  expect(request.put).toHaveBeenLastCalledWith(rubricUrl, { ...initial.rubric, requirements: '' }, expect.anything())
  expect(page.get('.task-requirements button').text()).toContain('设置本任务')
  expect(request.post).not.toHaveBeenCalled()
})

it('只读任务可查看批改要求，其他类型任务不显示入口', async () => {
  const { page } = await openExam({ ...desk(), state: 'PUBLISHED' })
  await page.get('.task-requirements button').trigger('click')
  await flushPromises()
  const dialog = new DOMWrapper(document.body).get('[role="dialog"]')
  expect(dialog.get('textarea[aria-label="任务批改要求"]').attributes('readonly')).toBeDefined()
  expect(dialog.text()).not.toContain('保存批改要求')
  expect((await openExam(desk(), 'READING')).page.find('.task-requirements').exists()).toBe(false)
})

it.each(['HOMEWORK', 'EXAM'])('%s 批改页保留联合版任务标题、班级、学号与个人状态', async taskType => {
  const { page } = await openExam(desk(), taskType)
  expect(page.get('.submission-topbar').text()).toMatch(/返回任务中心.*函数测验.*Python/)
  expect(page.get('.submission-list-head').text()).toContain('学生目录')
  expect(page.get('.submission-student-main em').text()).toBe('11')
  expect(page.get('.profile-status-group').text()).toContain('待批改')
})

it('选择题逐行显示完整选项，学生答案与参考答案独立展示', async () => {
  const { page } = await openExam(desk(), 'EXAM', {
    stem: '屏幕上最终输出什么？', questionType: 'SINGLE',
    optionsJson: JSON.stringify(['A. <1>', { text: 'B. <1><2>' }, '<0><1><2>', { text: '<1><2><3>' }]),
    answerJson: '"B"', studentAnswer: 'B',
  })
  await page.get('[data-value="all"]').trigger('click')
  const item = page.get('.exam-question')
  const options = item.get('.exam-options')
  expect(options.findAll('div.option').map(o => o.text().replace(/\s+/g, ''))).toEqual([
    'A.<1>', 'B.<1><2>', 'C.<0><1><2>', 'D.<1><2><3>',
  ])
  expect(options.text()).not.toMatch(/学生选择|正确答案/)
  expect(item.get('.student-answer').text()).toContain('B')
  expect(item.find('.writing-space').exists()).toBe(false)
  expect(item.get('.reference-answer').text()).toContain('B')
  expect(item.find('.analysis').exists()).toBe(false)
})

it('填空题按空区分学生作答和参考答案中的多个备选值', async () => {
  const { page } = await openExam(desk(), 'EXAM', {
    stem: '填入布尔值与返回值', questionType: 'FILL', optionsJson: '[]',
    answerJson: JSON.stringify([['True', '1'], ['None']]), studentAnswer: JSON.stringify(['1', 'None']),
  })
  await page.get('[data-value="all"]').trigger('click')
  const item = page.get('.exam-question')
  expect(item.get('.student-answer').text()).toMatch(/第\s*1\s*空\s*1\s*第\s*2\s*空\s*None/)
  expect(item.get('.reference-answer').text()).toMatch(/第\s*1\s*空\s*True\s*或\s*1\s*第\s*2\s*空\s*None/)
})

it('简答题在答题横线上展示一次学生作答，保留下方的参考答案', async () => {
  const { page } = await openExam()
  const answers = page.findAll('.exam-question .student-answer.writing-space')
  expect(answers).toHaveLength(2)
  expect(answers[0]!.text()).toContain('空列表求和是零。')
  expect(answers[1]!.text()).toContain('使用 sum。')
  const item = page.findAll('.exam-question').find(q => q.text().includes('说明空列表求和的结果'))!
  expect(item.text().match(/空列表求和是零。/g)).toHaveLength(1)
  expect(item.get('.reference-answer').text()).toContain('sum([]) 返回 0。')
})

it('评分点按钮切换和收起依据时保留教师输入，仅采用评语不改分数或其他题目', async () => {
  const initial = desk(first)
  const suggestion = initial.suggestion.questions![0]!
  suggestion.gradingPoints = [
    { name: '说明返回值', score: 3, maxScore: 3, reason: '准确说明了计算结果', evidence: '空列表求和是零', issue: '无' },
    { name: '调用示例', score: 0, maxScore: 2, reason: '未演示调用过程', evidence: '', issue: '缺少输入数据' },
  ]
  suggestion.missingPoints = ['非空示例']
  suggestion.improvements = ['补充一组测试数据']
  suggestion.reviewFlags = ['请核对末句表述']
  const { page } = await openExam(initial)
  const review = page.get('.ai-grading-reason')
  const points = review.findAll('button.el-button.grading-point')
  expect(points).toHaveLength(2)
  expect(points[0]!.text()).toContain('说明返回值')
  expect(points[0]!.text()).toMatch(/3\s*\/\s*3/)
  expect(points[0]!.text()).not.toContain('空列表求和是零')
  expect(points[1]!.text()).toContain('调用示例')
  expect(points[1]!.text()).toMatch(/0\s*\/\s*2/)
  expect(review.find('.point-detail').exists()).toBe(false)
  expect(review.find('.advice-notes').exists()).toBe(false)
  expect(review.text()).not.toMatch(/教师评分要点|补充一组测试数据|有待补充/)
  expect(review.get('.review-flags').text()).toMatch(/复核.*请核对末句表述/s)
  await marks(page)[0]!.setValue('4.5')
  await comments(page)[0]!.setValue('教师原评语')
  await comments(page)[1]!.setValue('独立评语')
  await points[0]!.trigger('click')
  const firstDetail = review.get('.point-detail').text()
  expect(firstDetail).toContain('准确说明了计算结果')
  expect(firstDetail).toContain('空列表求和是零')
  expect(firstDetail).not.toMatch(/无|未演示调用过程/)
  await points[1]!.trigger('click')
  expect(review.findAll('.point-detail')).toHaveLength(1)
  const secondDetail = review.get('.point-detail').text()
  expect(secondDetail).toContain('未演示调用过程')
  expect(secondDetail).toContain('缺少输入数据')
  expect(secondDetail).not.toContain('空列表求和是零')
  await points[1]!.trigger('click')
  expect(review.find('.point-detail').exists()).toBe(false)
  expect(marks(page).map(m => m.element.value)).toEqual(['4.5', ''])
  expect(comments(page).map(c => c.element.value)).toEqual(['教师原评语', '独立评语'])
  const summary = review.get('.summary-toggle')
  await summary.trigger('click')
  expect(summary.attributes('aria-expanded')).toBe('true')
  const notes = review.get('.advice-notes').text()
  expect(notes).toContain('教师评分要点')
  expect(notes).toContain('有待补充')
  expect(notes).toContain('非空示例')
  expect(notes).toContain('补充一组测试数据')
  await points[1]!.trigger('click')
  expect(review.find('.advice-notes').exists()).toBe(false)
  expect(review.find('.point-detail').exists()).toBe(true)
  expect(review.get('.review-flags').text()).toContain('请核对末句表述')
  await summary.trigger('click')
  expect(review.find('.point-detail').exists()).toBe(false)
  await summary.trigger('click')
  expect(summary.attributes('aria-expanded')).toBe('false')
  expect(review.find('.advice-notes').exists()).toBe(false)
  await button(page, '仅采用评语').trigger('click')
  expect(comments(page).map(c => c.element.value)).toEqual([suggestion.comment, '独立评语'])
  expect(review.find('.suggested-comment').exists()).toBe(false)
  expect(marks(page).map(m => m.element.value)).toEqual(['4.5', ''])
  expect(request.post).not.toHaveBeenCalled()
  expect(request.put).not.toHaveBeenCalled()
})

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
  await page.get('.grading-point').trigger('click')
  expect(page.find('.point-detail').exists()).toBe(true)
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
  expect(page.find('.point-detail').exists()).toBe(false)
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
  const publishedItem = page.get('.exam-question[data-question-id="22"]')
  expect(publishedItem.get('.teacher-comment').text()).toContain('请补充非空示例')
  expect(publishedItem.find('.suggested-comment').exists()).toBe(false)
  expect(page.text()).not.toContain('采用')
  expect(marks(page)).toHaveLength(2)
  for (const field of [...marks(page), ...comments(page)]) expect(field.element.disabled).toBe(true)
  expect(request.post).not.toHaveBeenCalled()
  expect(request.put).not.toHaveBeenCalled()
})
