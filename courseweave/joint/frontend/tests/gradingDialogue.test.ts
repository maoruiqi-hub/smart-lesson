import { afterEach, expect, it, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import ElementPlus, { ElInputNumber, ElMessage } from 'element-plus'
import ReportReview from '../src/components/teacher/ReportReview.vue'
import { axes, codes, defaults, type Desk, type ReviewRound } from '../src/api/grading'

const request = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn() }))
vi.mock('../src/api/request', () => ({ default: request }))
enableAutoUnmount(afterEach)
afterEach(() => {
  ElMessage.closeAll()
  vi.resetAllMocks()
})

const url = '/api/grading/tasks/12/items/34'
const first: ReviewRound = {
  suggestionId: 51, teacherNote: '是否考虑了空列表？', teacherReply: '正文中没有提到空列表。',
  score: 80, overallComment: '请补充空列表测试。',
}
const second: ReviewRound = {
  suggestionId: 56, teacherNote: '请复核第二段。', teacherReply: '第二段已检查空列表，仍缺少异常输入测试。',
  score: 90, overallComment: '请补充异常输入测试。',
}

function desk(...rounds: ReviewRound[]): Desk {
  const rubric = defaults()
  const latest = rounds.at(-1)
  return {
    revision: 'rev-' + rounds.length, state: latest ? 'SUGGESTED' : 'PENDING', scope: '正文',
    blocks: [], warning: '', rubric, rounds, history: [],
    suggestion: latest ? {
      suggestionId: latest.suggestionId, score: latest.score, overallComment: latest.overallComment,
      dimensions: codes.map(k => ({
        dimensionCode: k, dimensionName: axes[k], score: latest.score, weight: rubric.weights[k],
        contribution: latest.score * rubric.weights[k] / 100, reason: '符合要求', issues: '', strengths: '',
        location: '正文第 2 段', evidence: '检查空列表', improvement: '',
      })),
    } : {},
  }
}

async function openReview(data: Desk, editable = true) {
  request.get.mockResolvedValueOnce({ data })
  const page = mount(ReportReview, {
    props: { tid: 12, id: 34, editable, url: '', filename: '', text: '检查空列表', requirement: '', max: 100 },
    global: { plugins: [ElementPlus], stubs: { ReviewTools: true } },
  })
  await flushPromises()
  return page
}

const button = (page: VueWrapper, label: string) => page.findAll('button').find(b => b.text() === label)!
const score = (page: VueWrapper) => page.getComponent(ElInputNumber).props('modelValue')
const comment = (page: VueWrapper) => page.get<HTMLTextAreaElement>('#student-comment').element.value

it('无需输入即可一键评估，仍由教师定分', async () => {
  const page = await openReview(desk())
  expect(page.text()).toContain('批改要求（选填）')
  expect(button(page, '按要求评估').attributes('disabled')).toBeDefined()
  request.post.mockResolvedValueOnce({ data: {} })
  request.get.mockResolvedValueOnce({ data: desk({ ...first, teacherNote: '' }) })
  await button(page, '一键评估').trigger('click')
  await flushPromises()
  expect(request.post).toHaveBeenCalledExactlyOnceWith(url + '/generate?force=false',
    { teacherNote: '', revision: 'rev-0' }, expect.anything())
  expect(page.text()).toContain(first.teacherReply)
  expect(score(page)).toBeUndefined()
})

it('按本次提交版本发送点评和追问，展示两轮依据，不改动教师分数与评语', async () => {
  const page = await openReview({ ...desk(), draft: { score: 75, comment: '教师手写评语', share: false } })
  request.post.mockResolvedValue({ data: {} })
  request.get.mockResolvedValueOnce({ data: desk(first) }).mockResolvedValueOnce({ data: desk(first, second) })
  expect(request.post).not.toHaveBeenCalled()
  const note = page.get<HTMLTextAreaElement>('#grading-note')
  await note.setValue('  ' + first.teacherNote + '  ')
  expect(button(page, '一键评估').attributes('disabled')).toBeDefined()
  const generate = button(page, '按要求评估')
  await Promise.all([generate.trigger('click'), generate.trigger('click')])
  await flushPromises()
  expect(request.post).toHaveBeenCalledTimes(1)
  expect(request.post).toHaveBeenNthCalledWith(1, url + '/generate?force=false',
    { teacherNote: first.teacherNote, revision: 'rev-0' }, expect.anything())
  expect(page.text()).toContain(first.teacherReply)
  expect(note.element.value).toBe('')
  expect(button(page, '发送并复评').attributes('disabled')).toBeDefined()
  expect(score(page)).toBe(75)
  expect(comment(page)).toBe('教师手写评语')

  await note.setValue(second.teacherNote)
  await button(page, '发送并复评').trigger('click')
  await flushPromises()
  expect(request.post).toHaveBeenCalledTimes(2)
  expect(request.post).toHaveBeenNthCalledWith(2, url + '/generate?force=true',
    { teacherNote: second.teacherNote, revision: 'rev-1', suggestionId: first.suggestionId }, expect.anything())
  expect(page.get('.earlier').text()).toContain(first.teacherReply)
  expect(page.get('.response').text()).toContain(second.teacherReply)
  expect(page.get('.summary').text()).toContain('90')
  expect(score(page)).toBe(75)
  expect(comment(page)).toBe('教师手写评语')
  expect(page.emitted('saved')).toBeUndefined()
})

it('分别采纳分数和评语，调整后须填写理由并明确确认，教师对话不随成绩提交', async () => {
  const page = await openReview(desk(first))
  await button(page, '采用建议分').trigger('click')
  expect(score(page)).toBe(80)
  expect(comment(page)).toBe('')
  await button(page, '仅采用评语').trigger('click')
  expect(comment(page)).toBe(first.overallComment)
  await page.get('.summary input').setValue('85')
  await button(page, '确认评分').trigger('click')
  expect(request.post).not.toHaveBeenCalled()
  expect(page.emitted('saved')).toBeUndefined()
  await page.get('footer input').setValue('补充测试通过')
  request.post.mockResolvedValueOnce({ data: {} })
  request.get.mockResolvedValueOnce({ data: { ...desk(first), state: 'CONFIRMED' } })
  await button(page, '确认评分').trigger('click')
  await flushPromises()
  expect(request.post).toHaveBeenCalledExactlyOnceWith(url + '/confirmed', {
    revision: 'rev-1', suggestionId: first.suggestionId, share: false, dimensions: { R: 80, L: 80, K: 80, I: 80 },
    score: 85, comment: first.overallComment, adjustment: '补充测试通过',
  }, expect.anything())
  expect(page.emitted('saved')).toEqual([[85, first.overallComment]])
  expect(page.find('#grading-note').exists()).toBe(false)
})

it.each([
  ['PUBLISHED', true, '成绩已发布'],
  ['SUGGESTED', false, '仅供查看'],
] as const)('只读状态 %s 可查看已有依据但不能重新生成、采纳或确认', async (state, editable, notice) => {
  const page = await openReview({ ...desk(first), state }, editable)
  expect(page.text()).toContain(notice)
  expect(page.text()).toContain(first.teacherReply)
  expect(page.find('#grading-note').exists()).toBe(false)
  expect(page.find('footer').exists()).toBe(false)
  expect(page.findComponent(ElInputNumber).exists()).toBe(false)
  expect(page.text()).not.toContain('采用建议分')
  await button(page, '智能批改').trigger('keydown', { key: 'ArrowRight' })
  expect(button(page, '四维评分').attributes('aria-pressed')).toBe('true')
  expect(page.findAll('.dimension-score')).toHaveLength(codes.length)
  expect(page.findComponent(ElInputNumber).exists()).toBe(false)
  expect(request.post).not.toHaveBeenCalled()
})

it('复评失败后保留追问、上轮建议与教师未保存的修改', async () => {
  const page = await openReview(desk(first))
  request.post.mockRejectedValueOnce({ response: { data: { message: '评分服务暂时不可用' } } })
  await page.get('.summary input').setValue('72')
  await page.get('#student-comment').setValue('暂存的意见')
  const note = page.get<HTMLTextAreaElement>('#grading-note')
  await note.setValue(second.teacherNote)
  await button(page, '发送并复评').trigger('click')
  await flushPromises()
  expect(page.get('[role="alert"]').text()).toContain('评分服务暂时不可用')
  expect(note.element.value).toBe(second.teacherNote)
  expect(button(page, '发送并复评').attributes('disabled')).toBeUndefined()
  expect(page.text()).toContain(first.teacherReply)
  expect(score(page)).toBe(72)
  expect(comment(page)).toBe('暂存的意见')
  expect(page.emitted('saved')).toBeUndefined()
})

it('只记录总分时保留零分与评语，权重不冒充分项得分', async () => {
  const page = await openReview({
    ...desk(), state:'PUBLISHED', confirmed:{score:0, comment:'需补充依据', share:false},
  })
  await button(page, '四维评分').trigger('click')
  expect(page.get('.summary strong').text()).toBe('0')
  expect(page.get('.summary').text()).not.toContain('AI 建议分')
  expect(page.text()).toContain('需补充依据')
  expect(page.text()).toContain('未记录分项评分')
  expect(page.findAll('.rubric-summary dt')).toHaveLength(4)
  expect(page.find('.weighted').exists()).toBe(false)
  expect(page.findComponent(ElInputNumber).exists()).toBe(false)
})
