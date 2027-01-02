import { afterEach, expect, it, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import ElementPlus, { ElDropdown, ElInputNumber, ElMessage } from 'element-plus'
import ReportReview from '../src/components/teacher/ReportReview.vue'
import GradingRubric from '../src/components/teacher/GradingRubric.vue'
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

async function openReview(data: Desk, editable = true, max = 100) {
  request.get.mockResolvedValueOnce({ data })
  const page = mount(ReportReview, {
    attachTo: document.body,
    props: { tid: 12, id: 34, editable, url: '', filename: '', text: '检查空列表', requirement: '', max },
    global: { plugins: [ElementPlus], stubs: { ReviewTools: true } },
  })
  await flushPromises()
  return page
}

const button = (page: VueWrapper, label: string) => page.findAll('button').find(b => b.text() === label)!
const score = (page: VueWrapper) => page.getComponent(ElInputNumber).props('modelValue')
const comment = (page: VueWrapper) => page.get<HTMLTextAreaElement>('#student-comment').element.value

it('单段作答直接显示原文，个性化要求不再附带可见性小字', async () => {
  const page = await openReview({
    ...desk(), scope: '提交正文 · 1 处', blocks: [{ location: '正文第 1 段', text: '检查空列表' }],
  })
  expect(page.get('.source nav').text()).not.toContain('提交正文')
  expect(page.get('.paper').text()).toBe('检查空列表')
  expect(page.get('.composer').text()).not.toContain('学生不可见')
  expect(page.get('#student-comment').attributes('placeholder')).toContain('发布成绩后学生可见')
})

it('多段作答保留原文定位', async () => {
  const page = await openReview({
    ...desk(), blocks: [{ location: '第 1 页', text: '求和' }, { location: '第 2 页', text: '检查空列表' }],
  })
  expect(page.get('.paper').text()).toContain('第 2 页检查空列表')
})

it('评分标准仅在权重或得分点合计有误时提示', async () => {
  request.get.mockResolvedValueOnce({ data: {} })
  const page = mount(GradingRubric, {
    props: { modelValue: defaults() },
    global: { plugins: [ElementPlus], stubs: { KnowledgeTagInput: true } },
  })
  await flushPromises()
  expect(page.text()).not.toContain('权重合计')
  const rubric = defaults()
  rubric.weights.R -= 1
  await page.setProps({ modelValue: rubric })
  expect(page.get('[role="alert"]').text()).toContain('99%')
  await page.setProps({ questions: [{ id: 1, stem: '求和', maxScore: 5 }] })
  expect(page.find('[role="alert"]').exists()).toBe(false)
  await button(page, '添加得分点').trigger('click')
  expect(page.get('[role="alert"]').text()).toContain('应为 5 分')
  await page.setProps({ modelValue: { ...defaults(), points: { 1: [{ name: '求和', maxScore: 5 }] } } })
  expect(page.find('[role="alert"]').exists()).toBe(false)
})

it.each([
  ['FAILED', ''],
  ['STALE', '复核数据清洗步骤'],
  ['REJECTED', ''],
] as const)('%s 没有当前建议时显示未评估，评估保留教师手填分数和评语', async (state, note) => {
  const page = await openReview({ ...desk(), state, rounds: [first] })
  expect(page.get('.review-head b').text()).toBe('作业评分')
  expect(page.get('.summary .ai-status').text()).toBe('未评估')
  expect(page.get('.review').text()).not.toMatch(/上次|之前的评估|重新评估|建议已拒绝/)
  expect(page.get('.summary').text()).not.toContain('—')
  expect(page.get('.summary input').attributes('aria-disabled')).not.toBe('true')
  expect(button(page, '一键评估').attributes('disabled')).toBeUndefined()
  await page.get('.summary input').setValue('72')
  await page.get('#student-comment').setValue('请核对结果')
  if (note) await page.get('#grading-note').setValue(note)
  expect(request.post).not.toHaveBeenCalled()
  request.post.mockResolvedValueOnce({ data: {} })
  request.get.mockResolvedValueOnce({ data: desk(first) })
  await button(page, note ? '按要求评估' : '一键评估').trigger('click')
  await flushPromises()
  expect(request.post).toHaveBeenCalledExactlyOnceWith(url + '/generate?force=false',
    { teacherNote: note, revision: 'rev-0' }, expect.anything())
  expect(page.find('.ai-status').exists()).toBe(false)
  expect(page.get('.summary strong').text()).toContain('80')
  expect(page.get('.summary input').attributes('aria-disabled')).not.toBe('true')
  expect(score(page)).toBe(72)
  expect(comment(page)).toBe('请核对结果')
  expect(page.emitted('saved')).toBeUndefined()
})

it('有效的零分建议仍显示分数', async () => {
  const page = await openReview(desk({ ...first, score: 0 }))
  expect(page.get('.summary strong').text()).toBe('0 / 100')
  expect(page.find('.ai-status').exists()).toBe(false)
})

it('只读作业没有建议时显示未评估，不能发起评估或输入分数', async () => {
  const page = await openReview({ ...desk(), state: 'FAILED' }, false)
  expect(page.get('.ai-status').text()).toBe('未评估')
  expect(page.find('.composer').exists()).toBe(false)
  expect(page.findComponent(ElInputNumber).exists()).toBe(false)
})

it.each([
  ['GENERATING', '正在评估…'],
  ['PARSING', '正在读取作业…'],
] as const)('%s 处理期间显示实时状态，不能重复评估', async (state, status) => {
  const page = await openReview({ ...desk(), state })
  expect(page.get('.ai-status').text()).toBe(status)
  expect(page.find('.composer').exists()).toBe(false)
})

it('无需输入即可一键评估，仍由教师定分', async () => {
  const page = await openReview(desk())
  expect(page.get('.ai-status').text()).toBe('未评估')
  expect(page.text()).toContain('个性化要求（选填）')
  expect(page.get('#grading-note').attributes('aria-label')).toBe('个性化要求')
  expect(page.get('.send').findAll('button')).toHaveLength(1)
  expect(page.get('.send button').text()).toBe('一键评估')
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
  expect(page.get('.send').findAll('button')).toHaveLength(1)
  expect(page.get('.send button').text()).toBe('按要求评估')
  const generate = button(page, '按要求评估')
  await Promise.all([generate.trigger('click'), generate.trigger('click')])
  await flushPromises()
  expect(request.post).toHaveBeenCalledTimes(1)
  expect(request.post).toHaveBeenNthCalledWith(1, url + '/generate?force=false',
    { teacherNote: first.teacherNote, revision: 'rev-0' }, expect.anything())
  expect(page.text()).toContain(first.teacherReply)
  expect(note.element.value).toBe('')
  expect(page.get('.composer').isVisible()).toBe(false)
  await button(page, '追问或复评').trigger('click')
  await flushPromises()
  expect(page.get('.composer').isVisible()).toBe(true)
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
  const dropdown = page.getComponent(ElDropdown)
  dropdown.vm.$emit('command', 'score')
  await flushPromises()
  expect(score(page)).toBe(80)
  expect(comment(page)).toBe('')
  dropdown.vm.$emit('command', 'comment')
  await flushPromises()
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
  expect(request.post).not.toHaveBeenCalled()
})

it('复评失败后保留追问、上轮建议与教师未保存的修改', async () => {
  const page = await openReview(desk(first))
  request.post.mockRejectedValueOnce({ response: { data: { message: '评分服务暂时不可用' } } })
  await page.get('.summary input').setValue('72')
  await page.get('#student-comment').setValue('暂存的意见')
  await button(page, '追问或复评').trigger('click')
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

it('扣分按作业满分和各维度权重换算，保留复核标记，折叠明细不清空评语', async () => {
  const data = desk({ ...first, score: 25, teacherNote: '' })
  data.suggestion.reviewFlags = ['知识点覆盖情况不佳', '证据不足']
  data.suggestion.dimensions!.forEach((d, i) => {
    d.score = [60, 50, 40, 50][i]!
    d.issues = i === 0 ? '缺少实现细节' : ''
  })
  const page = await openReview(data, true, 50)
  expect(page.findAll('.response .row .el-tag').map(t=>t.text())).toEqual(data.suggestion.reviewFlags)
  expect(page.get('.deductions .el-collapse-item__header').text()).toContain('共扣 25 分')
  await page.get('#student-comment').setValue('教师独立意见')
  const toggle = page.get('.deductions .el-collapse-item__header')
  await toggle.trigger('click')
  await flushPromises()
  expect(page.findAll('.deduction-table th .cell').map(cell=>cell.text())).toEqual(['评分维度','详情','维度分','权重','扣分'])
  const rows=page.findAll('tr.deduction')
  expect(rows.map(row=>row.get('.el-tag').text())).toEqual(codes.map(code=>axes[code]))
  expect(rows.map(row=>row.get('.lost').text())).toEqual(['6 分','6.25 分','9 分','3.75 分'])
  expect(rows[0]!.findAll('td')[1]!.get('.detail-trigger').text()).toBe('缺少实现细节')
  expect(rows[1]!.get('.detail-trigger').text()).toBe('符合要求')
  expect(rows[0]!.get('.detail-trigger').attributes('aria-label')).toBe('查看内容相关性扣分详情')
  await toggle.trigger('click')
  expect(comment(page)).toBe('教师独立意见')
  expect(score(page)).toBeUndefined()
  expect(request.post).not.toHaveBeenCalled()
})

it('满分和零权重项不列入扣分，采纳两项前不会覆盖手填内容', async()=>{
  const data = desk(first)
  data.suggestion.dimensions![0]!.score = 100
  data.suggestion.dimensions![1]!.weight = 0
  const page = await openReview(data)
  await page.get('.deductions .el-collapse-item__header').trigger('click')
  await flushPromises()
  expect(page.findAll('.deduction')).toHaveLength(2)
  await page.get('#student-comment').setValue('自填')
  await button(page, '追问或复评').trigger('click')
  await page.get('#grading-note').setValue('检查空列表')
  await button(page, '追问或复评').trigger('click')
  await button(page, '追问或复评').trigger('click')
  expect(page.get<HTMLTextAreaElement>('#grading-note').element.value).toBe('检查空列表')
  expect(comment(page)).toBe('自填')
  await button(page, '采用评分与评语').trigger('click')
  await flushPromises()
  expect(score(page)).toBe(80)
  expect(comment(page)).toBe(first.overallComment)
  expect(request.post).not.toHaveBeenCalled()
})

it('核对原文自动展开首项依据，切回智能批改时保留教师输入',async()=>{
  const page=await openReview(desk(first))
  await page.get('#student-comment').setValue('保留手写内容')
  await button(page,'核对原文').trigger('click')
  await flushPromises()
  expect(page.get<HTMLDetailsElement>('.section details').element.open).toBe(true)
  expect(page.get('.section .evidence').text()).toContain('检查空列表')
  await page.get('#tab-智能批改').trigger('click')
  expect(comment(page)).toBe('保留手写内容')
  expect(request.post).not.toHaveBeenCalled()
})

it('只记录总分时保留零分与评语，权重不冒充分项得分', async () => {
  const page = await openReview({
    ...desk(), state:'PUBLISHED', confirmed:{score:0, comment:'需补充依据', share:false},
  })
  await page.findAll('[role="tab"]').find(t=>t.text()==='四维评分')!.trigger('click')
  await flushPromises()
  expect(page.get('.summary strong').text()).toBe('0')
  expect(page.get('.summary').text()).not.toContain('AI 建议分')
  expect(page.text()).toContain('需补充依据')
  expect(page.text()).toContain('未记录分项评分')
  expect(page.findAll('.rubric-summary dt')).toHaveLength(4)
  expect(page.find('.weighted').exists()).toBe(false)
  expect(page.findComponent(ElInputNumber).exists()).toBe(false)
})
