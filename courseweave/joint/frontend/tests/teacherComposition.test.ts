import { afterEach, expect, it, vi } from 'vitest'
import { DOMWrapper, enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import ElementPlus, { ElSelect, ElSwitch } from 'element-plus'
import { defineComponent, ref } from 'vue'
import QuestionStem from '../src/components/shared/QuestionStem.vue'
import PaperBasket from '../src/components/teacher/PaperBasket.vue'
import ExamPreview from '../src/components/teacher/ExamPreview.vue'
import QuestionImportDialog from '../src/components/teacher/QuestionImportDialog.vue'
import { getQuestionBank, type QuestionDto } from '../src/api/questions'
import { defaultRules, restoreRules, entries, groups, mapSelection, paperRow, paperStats, ruleStats, validateRows, type PaperRow } from '../src/components/teacher/paperEditor'
import { blanks, displayAnswer, formError, questionForm, questionPayload } from '../src/components/teacher/questionData'
import { usePaperGeneration } from '../src/components/teacher/usePaperGeneration'

const request = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn() }))
vi.mock('../src/api/request', () => ({ default: request }))
enableAutoUnmount(afterEach)
afterEach(() => { vi.useRealTimers(); vi.resetAllMocks() })
const global = { plugins: [ElementPlus] }
function record(id: number, questionType = 'SINGLE'): QuestionDto {
  return {
    id, questionType, stem: '求值\nprint(5 ** 2)', optionsJson:'["A. 25","B. 10"]', answerJson:'"A"',
    analysis:'幂运算', score:4, difficulty:'EASY', status:'PUBLISHED', catalogNodeId:9, createdBy:5,
    codingLanguage:'python', createdAt:'2025-01-01T09:00:00', updatedAt:'2025-01-02T11:00:00',
    validKnowledgeNodeIds:[6,7], knowledgeNodeIds:[6,7], knowledgeNodeNames:['运算符','整数'],
  }
}
const makeRows = () => [paperRow(record(84),3.2), paperRow(record(313),2.1),
  paperRow({...record(26,'JUDGE'), optionsJson:'[]', answerJson:'"错"', difficulty:'HARD'},0.7)]

it('keeps indentation, literal angle brackets and multiple Python code blocks without inserting markup', () => {
  const stem = '阅读下面代码\n~~~python\nif x < 0:\n    print("<img>")\n~~~\n第二段\n~~~\nprint(x)\n~~~'
  const page = mount(QuestionStem, {props:{ stem }})
  expect(page.findAll('pre code').map(node => node.element.textContent)).toEqual(['if x < 0:\n    print("<img>")', 'print(x)'])
  expect(page.find('img').exists()).toBe(false)
  const rich = mount(QuestionStem, {props:{ stem:'<p>旧题</p><script>bad</script><pre>if a &lt; b:\n    pass</pre>' }})
  expect(rich.get('code').element.textContent).toBe('if a < b:\n    pass')
  expect(rich.text()).not.toContain('bad')
})

it('round-trips letters and multiple equivalent answers, including historical answers', () => {
  const f = questionForm(record(8))
  expect(f.options).toEqual(['25','10'])
  expect(f.answerChoices).toEqual(['A'])
  expect(formError(f)).toBe('')
  f.type = 'multiple'
  expect(formError(f)).toContain('至少')
  f.answerChoices.push('B')
  expect(questionPayload(f)).toMatchObject({ answer:'AB', questionType:'MULTIPLE', options:['A. 25','B. 10'] })
  f.type = 'fill'
  f.fillAnswers = [['ok','OK'],['1;2','1,2']]
  const back = { ...record(9,'FILL'), answerJson:JSON.stringify(questionPayload(f).answer) }
  expect(questionForm(back).fillAnswers).toEqual(f.fillAnswers)
  expect(displayAnswer(back)).toContain('1;2 或 1,2')
  expect(blanks('第一空；第二空')).toEqual([['第一空'], ['第二空']])
  f.fillAnswers[0]!.push('')
  expect(formError(f)).toContain('每空')
})

it('validates grading criteria and retains Python metadata while editing', () => {
  const legacy = questionForm({ ...record(44), optionsJson:'["A. 正确","B. 错误"]',answerJson:'"B"' })
  expect(questionPayload(legacy)).toMatchObject({questionType:'JUDGE',answer:'错'})
  const short = questionForm({...record(12,'SHORT'), analysis:''})
  expect(formError(short)).toContain('评分要点')
  const coding = questionForm({...record(10,'CODING'), judgeConfigJson:'[{"input":1}]'})
  expect(questionPayload(coding)).toMatchObject({ testCases:'[{"input":1}]',codingLanguage:'python' })
  coding.testCases = '{'
  expect(formError(coding)).toContain('JSON')
})

it('loads all API pages even when the server caps page size', async () => {
  request.get.mockResolvedValueOnce({data:{records:[record(8),record(6)],total:3}})
    .mockResolvedValueOnce({data:{records:[record(211)],total:3}})
  expect((await getQuestionBank()).map(q => q.id)).toEqual([8,6,211])
  expect(request.get.mock.lastCall?.[1].params.page).toBe(2)
})

it('previews import row errors before sending confirmation for the original file', async () => {
  const report = { valid:1, imported:0, rows:[
    { row:2, stem:'计算幂',questionType:'SHORT',errors:[] },
    { row:3, stem:'计算模',questionType:'SINGLE',errors:['未知知识点'] },
  ] }
  request.post.mockResolvedValueOnce({data:report}).mockResolvedValueOnce({data:{...report,imported:1}})
  const dialog = mount(QuestionImportDialog, { global })
  await flushPromises()
  const page = new DOMWrapper(document.querySelector<HTMLElement>('.editor-dialog')!)
  const input = page.get('input[type=file]')
  const file = new File(['input'],'题库.xlsx')
  Object.defineProperty(input.element,'files',{value:[file]})
  await input.trigger('change')
  await flushPromises()
  expect(page.text()).toContain('未知知识点')
  expect(request.post).toHaveBeenCalledTimes(1)
  expect(request.post.mock.calls[0]![2]).toEqual({params:{confirm:false}})
  expect(dialog.emitted('imported')).toBeUndefined()
  await page.findAll('button').find(b=>b.text()==='确认导入')!.trigger('click')
  await flushPromises()
  expect(request.post.mock.calls[1]![2]).toEqual({params:{confirm:true}})
  expect(request.post.mock.calls[1]![1].get('file')).toBe(file)
  expect(dialog.emitted('imported')).toHaveLength(1)
  expect(page.text()).toContain('实际导入 1 题')
})

it('checks rule totals, empty types, ratios and the standard 20-question 100-point template', () => {
  const rule = defaultRules()
  expect(ruleStats(rule)).toEqual({ count:20,total:100,ratio:100,errors:[] })
  rule.types.SINGLE!.count--
  rule.difficultyRatios.EASY = 29
  expect(ruleStats(rule).errors).toHaveLength(2)
  expect(ruleStats(rule).total).toBe(96)
  rule.types = {}
  expect(ruleStats(rule).errors[0]).toContain('至少一道题')
})

it('preserves actual ids, order, versions and decimal scores and counts each node only once', () => {
  const rows = makeRows()
  expect(paperStats(rows)).toMatchObject({total:6, nodes:2, chapters:1, difficulty:[2,0,1]})
  expect(paperStats(rows).types[0]).toMatchObject({count:2, score:5.3})
  expect(entries(rows)[1]).toEqual({id:313,questionScore:2.1,sortOrder:2,updatedAt:'2025-01-02T11:00:00'})
  expect(validateRows([...rows,rows[0]!])).toContain('重复')
  expect(validateRows([paperRow(record(-1))])).toContain('未入库')
  expect(validateRows([paperRow(record(1),0)])).toContain('分值')
  expect(() => mapSelection(entries(rows),new Map())).toThrow('题库内容已变化')
  expect(groups([rows[0]!,rows[2]!,rows[1]!]).map(g=>g.start)).toEqual([0,1,2])
})

it('opens basket details outside the scrolling compose panels', async () => {
  const page = mount(PaperBasket, { global, props: { modelValue: makeRows(), auto: true } })
  await page.get('.basket-row .stem').trigger('click')
  await flushPromises()
  const dialog = document.body.querySelector('.el-overlay .el-dialog')
  expect(dialog?.textContent).toContain('题目详情')
  expect(dialog?.textContent).toContain('幂运算')
  expect(dialog?.querySelector('.el-dialog__headerbtn')).toBeTruthy()
  expect(page.find('.el-overlay').exists()).toBe(false)
})

it('applies a uniform type score independently of the bank, reorders and removes by identifier', async () => {
  let rows = makeRows()
  const page = mount(PaperBasket, {global,props:{modelValue:rows,'onUpdate:modelValue':(next:PaperRow[])=>{ rows=next; void page.setProps({modelValue:rows}) }}})
  page.getComponent(ElSelect).vm.$emit('update:modelValue','SINGLE')
  await flushPromises()
  await page.get('.uniform button').trigger('click')
  await flushPromises()
  expect(rows.map(q=>q.questionScore)).toEqual([5,5,0.7])
  expect(rows[0]!.score).toBe(4)
  await page.get('[data-question-id="313"] [title="上移"]').trigger('click')
  await flushPromises()
  expect(rows.map(q=>q.id)).toEqual([313,84,26])
  await page.get('[data-question-id="84"]').findAll('button').find(b=>b.text()==='移除')!.trigger('click')
  expect(page.findAll('.basket-row').map(q=>q.attributes('data-question-id'))).toEqual(['313','26'])
})

it('shows the whole paper in the requested order, with answers hidden until the teacher switches views', async () => {
  const page = mount(ExamPreview,{global: { ...global, stubs: { teleport: true } }, props:{rows:makeRows(),title:'Python 测验',minutes:8}})
  await flushPromises()
  expect(page.findAll('.printed-question').map(n=>n.attributes('data-question-id'))).toEqual(['84','313','26'])
  expect(page.findAll('.paper-preview h3')).toHaveLength(2)
  expect(page.text()).toContain('总分 6 分')
  expect(page.text()).not.toContain('幂运算')
  page.getComponent(ElSwitch).vm.$emit('update:modelValue',true)
  await flushPromises()
  expect(page.text()).toContain('幂运算')
  expect(page.text()).toContain('运算符、整数')
  expect(page.findAll('.reference')).toHaveLength(3)
  expect(page.findAll('.paper-question .ordinal').map(n=>n.text())).toEqual(['1.','2.','3.'])
  expect(page.findAll('.meta-line .score').map(n=>n.text())).toEqual(['3.2 分','2.1 分','0.7 分'])
  expect(page.get('[data-question-id="26"] .meta-line').text()).toContain('困难')
  expect(page.get('[data-question-id="84"] .answer').text()).toContain('A')
  expect(page.get('[data-question-id="84"] .analysis').text()).toContain('解析')
  expect(page.find('.question-actions').exists()).toBe(false)
})

it('keeps writing space, marking notes and snapshot topics in teacher view only', async () => {
  const short = paperRow({ ...record(10,'SHORT'), optionsJson:'[]', answerJson:'"计算结果可复用"',
    analysis:'举出有效示例', knowledgeNodeNames:['函数返回值'] },5)
  const coding = paperRow({ ...record(12,'CODING'), optionsJson:'[]', answerJson:'"print(42)"',analysis:'' },7)
  request.get.mockResolvedValueOnce({data:{hasSnapshot:true,knowledgeCount:1,chapterIds:[9],nodes:[]}})
  const page = mount(ExamPreview,{global,props:{rows:[short,coding],paperId:42,title:'函数',minutes:30}})
  await flushPromises()
  expect(request.get).not.toHaveBeenCalled()
  const toggle = page.getComponent(ElSwitch)
  toggle.vm.$emit('update:modelValue',true)
  await flushPromises()
  expect(request.get).toHaveBeenCalledWith('/api/papers/42/coverage')
  expect(page.get('[data-question-id="10"] .question-knowledge').text()).toBe('函数返回值')
  expect(page.get('[data-question-id="10"] .answer').text()).toContain('计算结果可复用')
  expect(page.get('[data-question-id="10"] .analysis').text()).toContain('评分要点')
  expect(page.findAll('[data-question-id="10"] .writing-space span')).toHaveLength(4)
  expect(page.findAll('[data-question-id="12"] .writing-space span')).toHaveLength(7)
  expect(page.find('[data-question-id="12"] .analysis').exists()).toBe(false)
  toggle.vm.$emit('update:modelValue',false)
  await flushPromises()
  expect(page.findAll('.student-question')).toHaveLength(2)
  expect(page.find('.coverage, .reference, .question-knowledge, .question-meta').exists()).toBe(false)
  expect(page.text()).not.toMatch(/函数返回值|举出有效示例|计算结果可复用|print\(42\)/)
})

it('restores partial rule data without adding default questions of unrequested types', () => {
  const original = {...defaultRules(),types:{ SINGLE:{count:4,score:25} }}
  const saved = restoreRules(JSON.stringify(original))
  expect(ruleStats(saved)).toEqual({count:4,total:100,ratio:100,errors:[]})
  expect(saved.types.JUDGE?.count).toBe(0)
})

function controller() {
  const bank = ref(new Map([84,313,773].map(id=>[id,record(id)])))
  const loaded = ref(false)
  const rows = ref<PaperRow[]>([])
  let ctl!: ReturnType<typeof usePaperGeneration>
  mount(defineComponent({ setup() {
    ctl = usePaperGeneration(true,loaded,bank,rows)
    loaded.value = true
    return () => null
  } }))
  return { ctl,rows }
}

it('discards old checks, clears success on rule changes, and recovers after API failure', async () => {
  vi.useFakeTimers()
  const { ctl } = controller()
  let complete!: (v:unknown)=>void
  request.post.mockImplementationOnce(()=>new Promise(resolve=>{ complete=resolve }))
  await vi.advanceTimersByTimeAsync(300)
  expect(ctl.checking.value).toBe(true)
  ctl.rule.value.source='PRIVATE'
  request.post.mockRejectedValueOnce(new Error('offline'))
  await vi.advanceTimersByTimeAsync(300)
  expect(ctl.problem.value).toContain('失败')
  expect(ctl.checking.value).toBe(false)
  complete({data:{feasible:true}})
  await Promise.resolve()
  expect(ctl.result.value).toBeUndefined()
  request.post.mockResolvedValueOnce({data:{feasible:true}})
  ctl.scheduleCheck()
  await vi.advanceTimersByTimeAsync(300)
  expect(request.post.mock.lastCall?.[1]).toMatchObject({action:'CHECK',source:'PRIVATE'})
  expect(ctl.problem.value).toBe('')
  expect(ctl.result.value?.feasible).toBe(true)
  ctl.rule.value.totalScore = 99
  expect(ctl.result.value).toBeUndefined()
  await ctl.generate()
  expect(ctl.problem.value).toContain('不一致')
  expect(request.post).toHaveBeenCalledTimes(3)
})

it('submits locks and seed to replacement, revalidates a changed score, and keeps rows after a conflict', async () => {
  vi.useFakeTimers()
  const { ctl,rows }=controller()
  const selected = [{id:84,questionScore:4},{id:313,questionScore:4}]
  request.post.mockResolvedValueOnce({data:{feasible:true,seed:1919,questions:selected}})
  await ctl.generate()
  expect(request.post.mock.lastCall?.[1]).toMatchObject({action:'GENERATE',questions:[]})
  expect(ctl.configuring.value).toBe(false)
  ctl.toggleLock(84)
  request.post.mockResolvedValueOnce({data:{feasible:false,messages:['无法替换']}})
  await ctl.generate(313)
  expect(request.post.mock.lastCall?.[1]).toMatchObject({action:'REPLACE',replaceId:313,seed:1919,lockedQuestionIds:[84],questions:selected})
  expect(ctl.problem.value).toBe('无法替换')
  expect(rows.value.map(q=>q.id)).toEqual([84,313])
  request.post.mockResolvedValueOnce({data:{feasible:true,seed:9191,questions:[selected[0],{id:773,questionScore:4}]}})
  await ctl.generate(313)
  expect(rows.value.map(q=>q.id)).toEqual([84,773])
  expect(ctl.rule.value.seed).toBe(9191)
  rows.value[0]!.questionScore = 50
  expect(ctl.result.value).toBeUndefined()
  request.post.mockResolvedValueOnce({data:{feasible:false,messages:['总分不符']}})
  await vi.advanceTimersByTimeAsync(300)
  expect(request.post.mock.lastCall?.[1]).toMatchObject({action:'VALIDATE',questions:[{id:84,questionScore:50},{id:773,questionScore:4}]})
  expect(ctl.result.value?.feasible).toBe(false)
})

it('separates personal feedback from the teacher answer and labels marked options', async () => {
  const { default: Preview } = await import('../src/components/shared/QuestionPreview.vue')
  const page = mount(Preview, { props:{
    stem:'选择输出', options:['A. <0>', 'B. <1>'], response:'A', responseLabel:'我的作答', comment:'再看起点',
  } })
  expect(page.text()).toContain('我的作答')
  expect(page.text()).toContain('再看起点')
  expect(page.find('.reference').exists()).toBe(false)
  expect(page.find('.marks').exists()).toBe(false)
  await page.setProps({answer:'B', selected:(option:string)=>option.startsWith('A.'), correct:(option:string)=>option.startsWith('B.')})
  expect(page.findAll('.marks').map(mark=>mark.text())).toEqual(['学生选择','正确答案'])
  expect(page.get('.question-response').text()).toBe('A')
  expect(page.get('.answer').text()).toBe('B')
})
