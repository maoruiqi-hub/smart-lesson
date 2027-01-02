import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { DOMWrapper, enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import ElementPlus, { ElSelect, ElButton, ElDropdownItem, ElTreeSelect } from 'element-plus'
import TeacherExamsView from '../src/views/teacher/TeacherExamsView.vue'
import QuestionContent from '../src/components/teacher/QuestionContent.vue'
import QuestionPreview from '../src/components/teacher/QuestionPreview.vue'
import TeacherPaperComposeView from '../src/views/teacher/TeacherPaperComposeView.vue'
import QuestionEditorFields from '../src/components/teacher/QuestionEditorFields.vue'
import KnowledgeTagInput from '../src/components/teacher/KnowledgeTagInput.vue'
import { teaching } from '../src/stores/teaching'
import { authState } from '../src/stores/authStorage'
import { clearKnowledge } from '../src/stores/knowledgeHub'

const request = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn(), put: vi.fn() }))
const route = vi.hoisted(() => ({ query: { knowledgeNodeId: '14' } }))
vi.mock('../src/api/request', () => ({ default: request }))
vi.mock('vue-router', () => ({ onBeforeRouteLeave: vi.fn(), useRoute: () => route, useRouter: () => ({ push: vi.fn() }) }))
vi.mock('@wangeditor/editor-for-vue', () => ({ Editor: { template: '<div />' }, Toolbar: { template: '<div />' } }))
enableAutoUnmount(afterEach)

const toast = vi.fn()
const global = { plugins: [ElementPlus], provide: { showTeacherToast: toast } }
const questions = [
  { id: 1, stem: '循环练习', analysis: '说明有限次重复。', questionType: 'SHORT', score: 10, answerJson: '"原答案"', optionsJson: 'null',
    knowledgeNodeIds: [14, 28, 31], catalogNodeId: 101 },
  { id: 2, stem: '条件练习', questionType: 'SHORT', score: 5, knowledgeNodeIds: [31] },
  { id: 3, stem: '旧练习', questionType: 'SHORT', score: 5, knowledgeNodeIds: [] },
]
beforeEach(() => {
  vi.resetAllMocks()
  clearKnowledge()
  authState.user = { id: 21, username: 'teacher', realName: 'teacher', userType: 'TEACHER',
    email: '', avatarUrl: '', profile: {} }
  teaching.course = {
    id: 28, courseName: 'Python', courseCode: 'P', revision: 1, canEdit: true,
    catalogNodes: [{ id: 101, courseId: 28, title: '控制结构', nodeType: '章', parentId: null,
      code: 'C', published: true, sortOrder: 1 }],
  }
  request.get.mockImplementation(async (url: string) => {
    if (url === '/api/knowledge/graph') return { data: {
      nodes: ['for循环', '列表推导式', '条件判断'].map((name, i) => ({ id: [14, 28, 31][i], courseId: 28,
        catalogNodeId: 101, status: 'CONFIRMED', nodeName: name })), edges: [], counts: {},
    } }
    if (url === '/api/questions') return { data: { records: questions, total: questions.length } }
    if (url === '/api/papers') return { data: [] }
    throw new Error('Unexpected GET ' + url)
  })
})
it('offers more actions on both sources while keeping public questions read-only',async()=>{
  const records=[questions[0],{...questions[0],id:10,bankCode:'P10',status:'PUBLISHED'}]
  const get=request.get.getMockImplementation()!
  request.get.mockImplementation((url:string)=>url==='/api/questions'
    ? Promise.resolve({data:{records,total:records.length}}) : get(url))
  const page=mount(TeacherExamsView,{global})
  await flushPromises()
  const rows=page.findAll('.bank-table tbody tr')
  expect(rows).toHaveLength(2)
  expect(rows[0]!.text()).toContain('编辑')
  expect(rows[1]!.text()).toContain('复制')
  expect(rows[1]!.text()).not.toContain('编辑')
  expect(page.findAll('.bank-table [aria-label="更多操作"]')).toHaveLength(2)
  const entries=page.findAllComponents(ElDropdownItem).map(item=>item.text())
  expect(entries.filter(t=>t==='删除题目')).toHaveLength(1)
  expect(entries.filter(t=>t==='导出题目')).toHaveLength(2)
  expect(entries.filter(t=>t==='加入试题篮')).toHaveLength(2)
})

it('shows a complete numbered question with its answer and metadata directly in the bank',async()=>{
  const record={...questions[0],difficulty:'MEDIUM',questionType:'SINGLE',score:4,
    stem:'输出是什么？\nfor tag in ["a", "b"]:\n    print(f"<{tag}>")',
    optionsJson:JSON.stringify(['A. <a>,<b>', 'B. a,b', 'C. <b>,<a>', 'D. b,a']),answerJson:'"A"'}
  const get=request.get.getMockImplementation()!
  request.get.mockImplementation((url:string)=>url==='/api/questions'
    ? Promise.resolve({data:{records:[record],total:1}}) : get(url))
  const page=mount(TeacherExamsView,{global})
  await flushPromises()
  const item=page.get('.bank-table .paper-question')
  expect(item.get('.ordinal').text()).toBe('1.')
  expect(item.get('.question-stem pre code').text()).toBe('for tag in ["a", "b"]:\n    print(f"<{tag}>")')
  expect(item.findAll('.options > div').map(n=>n.text())).toEqual(['A. <a>,<b>','B. a,b','C. <b>,<a>','D. b,a'])
  expect(item.get('.answer .math-text').text()).toBe('A')
  expect(item.get('.meta-line').text()).toMatch(/4 分.*中等.*控制结构/)
  expect(item.findAll('.question-knowledge .el-tag').map(tag=>tag.text())).toEqual(['for循环','列表推导式','条件判断'])
  expect(item.text()).not.toMatch(/预览|正确率|评分要点|说明有限次重复/)
  expect(item.findAll('button').map(button=>button.text())).not.toContain('加入')
  expect(page.findComponent(QuestionPreview).exists()).toBe(false)
})

it('shows the full question inline in manual composition and keeps preview in the basket',async()=>{
  const page=mount(TeacherPaperComposeView,{global})
  await flushPromises()
  const item=page.get('.bank-table .paper-question')
  expect(item.get('.ordinal').text()).toBe('1.')
  expect(item.get('.question-stem').text()).toBe('循环练习')
  expect(item.findAll('.writing-space > span')).toHaveLength(4)
  expect(item.get('.answer .math-text').text()).toBe('原答案')
  expect(item.text()).not.toMatch(/编辑|复制|评分要点|说明有限次重复/)
  expect(page.find('.bank-table .stem-link').exists()).toBe(false)
  expect(page.findComponent(QuestionPreview).exists()).toBe(false)

  const action=()=>page.get('.bank-table').findAll('button').find(button=>['加入','已加入'].includes(button.text()))!
  expect(action().text()).toBe('加入')
  await action().trigger('click')
  await flushPromises()
  expect(page.get('.basket-row').attributes('data-question-id')).toBe('1')
  expect(action().text()).toBe('已加入')
  expect(action().attributes('disabled')).toBeDefined()

  await page.get('.basket-row .stem').trigger('click')
  await flushPromises()
  const dialog=page.getComponent(QuestionPreview)
  const preview=dialog.getComponent(QuestionContent)
  expect(preview.get('.ordinal').text()).toBe('1.')
  expect(preview.get('.question-stem').text()).toBe('循环练习')
  expect(preview.findAll('.question-read + .writing-space > span')).toHaveLength(4)
  expect(preview.get('.answer').text()).toContain('原答案')
  expect(preview.text()).not.toMatch(/知识点|引用|正确率/)
  expect(preview.get('.analysis').text()).toContain('说明有限次重复')
  dialog.vm.$emit('close')
  await flushPromises()
  await page.get('.basket-row').findAll('button').find(button=>button.text()==='移除')!.trigger('click')
  expect(page.find('.basket-row').exists()).toBe(false)
  expect(action().text()).toBe('加入')
  expect(action().attributes('disabled')).toBeUndefined()
})

it('renders choices and answers in the selector and adds checked questions across pages',async()=>{
  const records=Array.from({length:11},(_,i)=>({
    ...questions[0], id:100+i, stem:'单选练习 '+(i+1), questionType:'SINGLE',
    optionsJson:'["甲","乙"]', answerJson:'"B"', status:'PUBLISHED',
  }))
  const get=request.get.getMockImplementation()!
  request.get.mockImplementation((url:string)=>url==='/api/questions'
    ? Promise.resolve({data:{records,total:records.length}}) : get(url))
  const page=mount(TeacherPaperComposeView,{global})
  await flushPromises()
  const first=page.get('.bank-table .paper-question')
  expect(first.findAll('.options > div').map(option=>option.text())).toEqual(['A. 甲','B. 乙'])
  expect(first.get('.answer .math-text').text()).toBe('B')
  expect(first.find('.writing-space').exists()).toBe(false)
  const check=()=>page.get('.bank-table tbody input[type=checkbox]').setValue(true)
  await check()
  await page.get('.question-list .btn-next').trigger('click')
  await flushPromises()
  expect(page.get('.bank-table .ordinal').text()).toBe('11.')
  expect(page.get('.bank-table .question-stem').text()).toBe('单选练习 11')
  await check()
  await page.get('.selection-tools').findAll('button').find(button=>button.text()==='加入试题篮')!.trigger('click')
  await flushPromises()
  expect(page.findAll('.basket-row').map(row=>row.attributes('data-question-id'))).toEqual(['100','110'])
  expect(page.find('.selection-tools').exists()).toBe(false)
})

it('leaves extra writing room for code and keeps multiple-choice previews compact',async()=>{
  const preview=mount(QuestionPreview,{global,props:{ordinal:1,question:{
    questionType:'CODING',stem:'输出整数之和',answerJson:'"print(a + b)"',
  }}})
  await flushPromises()
  expect(preview.findAll('.writing-space > span')).toHaveLength(7)
  await preview.setProps({question:{questionType:'SINGLE',stem:'请选择',optionsJson:'["甲","乙"]',answerJson:'"B"'}})
  expect(preview.find('.writing-space').exists()).toBe(false)
  expect(preview.findAll('.options > div')).toHaveLength(2)
  expect(preview.get('.answer').text()).toContain('B')
})

it('groups sections under selectable chapters and retains the question chapter when searching all knowledge',async()=>{
  const chapter=teaching.course!.catalogNodes[0]!
  teaching.course!.catalogNodes.unshift({...chapter,id:102,parentId:101,nodeType:'节',title:'循环条件'})
  const page=mount(TeacherExamsView,{global})
  await flushPromises()
  await page.findAllComponents(ElButton).find(b=>b.text()==='新增题目')!.trigger('click')
  await flushPromises()
  const editor=page.getComponent(QuestionEditorFields)
  const tree=editor.getComponent(ElTreeSelect)
  expect(tree.props('data')).toMatchObject([{value:101,children:[{value:102,label:'循环条件'}]}])
  expect(tree.props('checkStrictly')).toBe(true)
  tree.vm.$emit('update:modelValue',102)
  await flushPromises()
  const picker=editor.getComponent(KnowledgeTagInput)
  expect(picker.props('chapterId')).toBe(102)
  await picker.get('input[type=checkbox]').setValue(false)
  expect(editor.props('chapter')).toBe(102)
  expect(picker.findComponent(ElTreeSelect).exists()).toBe(false)
})

it('applies graph navigation, any/all and unlinked filters to actual question ID arrays', async () => {
  const page = mount(TeacherExamsView, { global })
  await flushPromises()
  expect(page.text()).toContain('循环练习')
  expect(page.text()).not.toContain('条件练习')
  const picker = page.getComponent(KnowledgeTagInput)
  expect(picker.props('modelValue')).toEqual([14])
  picker.vm.$emit('update:modelValue', [14, 31])
  await flushPromises()
  expect(page.text()).toContain('条件练习')
  const mode = page.findAllComponents(ElSelect).find(select => select.props('modelValue') === 'any')!
  mode.vm.$emit('update:modelValue', 'all')
  await flushPromises()
  expect(page.text()).toContain('循环练习')
  expect(page.text()).not.toContain('条件练习')
  mode.vm.$emit('update:modelValue', 'unlinked')
  await flushPromises()
  expect(page.text()).toContain('旧练习')
  expect(page.text()).not.toContain('循环练习')
})

it('groups the entire filtered bank before paging and keeps checked questions across types', async () => {
  const mixed = Array.from({ length: 12 }, (_, i) => ({
    ...questions[0], id: i + 10, stem: '选择 ' + i, questionType: 'SINGLE', optionsJson: '["甲","乙"]',
  }))
  // Older true/false questions were stored as two-option single choice.
  const judge = { ...mixed[0], id: 30, stem: '判断练习', optionsJson: '["对","错"]', answerJson: '"A"' }
  const records = [questions[0], ...mixed, judge, questions[1]]
  const get = request.get.getMockImplementation()!
  request.get.mockImplementation((url: string) => url === '/api/questions'
    ? Promise.resolve({ data: { records, total: records.length } }) : get(url))
  const page = mount(TeacherExamsView, { global })
  await flushPromises()
  const tab = (type: string) => page.get('[data-question-type="' + type + '"]')
  const rows = () => page.findAll('.bank-table .question-stem')
  const pick = () => page.get('.bank-table tbody input[type=checkbox]').setValue(true)
  expect(tab('all').text()).toContain('14')
  expect(tab('SINGLE').text()).toContain('12')
  expect(tab('JUDGE').text()).toContain('1')
  expect(rows().map(row => row.text())).toEqual(mixed.slice(0, 10).map(q => q.stem))
  await tab('SINGLE').trigger('click')
  await page.findAll('.question-list .el-pager li')[1].trigger('click')
  expect(rows()).toHaveLength(2)
  expect(page.get('.bank-table .ordinal').text()).toBe('11.')
  await page.get('.select-page input').setValue(true)
  await vi.waitFor(()=>expect(page.get('.selection-tools button').text()).toContain('（2）'))
  await page.get('.select-page input').setValue(false)
  await vi.waitFor(()=>expect(page.find('.selection-tools').exists()).toBe(false))
  await pick()
  await tab('SHORT').trigger('click')
  expect(rows().map(row => row.text())).toEqual(['循环练习'])
  await pick()
  await page.get('.selection-tools button').trigger('click')
  expect(rows().map(row => row.text())).toEqual(['选择 10', '循环练习'])
  await page.get('.filters input').setValue('#30')
  expect(page.find('.selection-tools').exists()).toBe(false)
  expect(tab('all').text()).toContain('1')
  await tab('JUDGE').trigger('click')
  expect(rows().map(row => row.text())).toEqual(['判断练习'])
})

it('restores all existing IDs and omits unchanged associations on a score-only edit', async () => {
  const page = mount(TeacherExamsView, { global })
  await flushPromises()
  await page.findAllComponents(ElButton).find(button => button.text() === '编辑')!.trigger('click')
  await flushPromises()
  const editor = page.getComponent(QuestionEditorFields)
  expect(editor.getComponent(KnowledgeTagInput).props('modelValue')).toEqual([14, 28, 31])
  editor.vm.$emit('update:score', 18)
  await page.findAllComponents(ElButton).find(button => button.text() === '保存')!.trigger('click')
  await flushPromises()
  expect(request.put).toHaveBeenCalledWith('/api/questions/1', expect.objectContaining({ score: 18, answer: '原答案' }))
  expect(JSON.parse(JSON.stringify(request.put.mock.calls[0][1]))).not.toHaveProperty('knowledgeNodeIds')
})

it('blocks saving without tags and sends exactly the new selection on an edit', async () => {
  const page = mount(TeacherExamsView, { global })
  await flushPromises()
  await page.findAllComponents(ElButton).find(button => button.text() === '编辑')!.trigger('click')
  await flushPromises()
  const picker = page.getComponent(QuestionEditorFields).getComponent(KnowledgeTagInput)
  const save = page.findAllComponents(ElButton).find(button => button.text() === '保存')!
  picker.vm.$emit('update:modelValue', [])
  await save.trigger('click')
  expect(toast).toHaveBeenCalledWith('请至少关联一个知识点。')
  expect(request.put).not.toHaveBeenCalled()
  picker.vm.$emit('update:modelValue', [28, 31])
  await save.trigger('click')
  await flushPromises()
  expect(request.put).toHaveBeenCalledWith('/api/questions/1', expect.objectContaining({ knowledgeNodeIds: [28, 31] }))
})

it('requires a real knowledge selection for a new question inside a manually composed paper', async () => {
  const page = mount(TeacherPaperComposeView, { global })
  await flushPromises()
  const button = (title: string) => page.findAllComponents(ElButton).find(item => item.text() === title)!
  await button('新增题目').trigger('click')
  await flushPromises()
  page.findAllComponents(ElDropdownItem).find(item => item.text() === '简答题')!.vm.$emit('click')
  await flushPromises()
  const editor = page.getComponent(QuestionEditorFields)
  editor.vm.$emit('update:stem', '简述循环的作用')
  editor.vm.$emit('update:shortAnswer', '重复执行')
  editor.vm.$emit('update:analysis', '指出重复执行，并说明何时终止。')
  await button('保存并加入本卷').trigger('click')
  expect(toast).toHaveBeenCalledWith('请至少关联一个知识点。')
  editor.getComponent(KnowledgeTagInput).vm.$emit('update:modelValue', [14, 28])
  request.post.mockResolvedValueOnce({ data: { ...questions[0], id: 132, status:'PUBLISHED',
    stem:'简述循环的作用', knowledgeNodeIds:[14, 28] } }).mockResolvedValueOnce({ data: { id: 552 } })
  request.get.mockResolvedValueOnce({ data: { ...questions[0], id: 132, status: 'PUBLISHED',
    updatedAt: '2026-01-01T08:00:00', stem: '简述循环的作用', knowledgeNodeIds: [14, 28] } })
  await button('保存并加入本卷').trigger('click')
  await flushPromises()
  expect(request.get).toHaveBeenCalledWith('/api/questions/132')
  expect(page.find('[data-question-id="132"].basket-row').exists()).toBe(true)
  await button('保存草稿').trigger('click')
  await flushPromises()
  expect(request.post).toHaveBeenCalledWith('/api/questions', expect.objectContaining({ knowledgeNodeIds: [14, 28] }))
  expect(request.post).toHaveBeenCalledWith('/api/papers', expect.objectContaining({
    questions: [expect.objectContaining({ id: 132, updatedAt: '2026-01-01T08:00:00' })],
  }))
})

it('keeps the answer attached to its option through deletion, full preview and editing', async () => {
  const { default: QuestionEditorDialog } = await import('../src/components/teacher/QuestionEditorDialog.vue')
  mount(QuestionEditorDialog, { global })
  await flushPromises()
  const page = new DOMWrapper(document.querySelector<HTMLElement>('.question-dialog')!)
  expect(page.find('.picker-chapter').exists()).toBe(false)
  expect(page.findAll('.edit-form .el-input-number')).toHaveLength(1)
  const values = ['A. <1>', '<2>', '3', '4']
  for (const [index, field] of page.findAll('.choice-editor-row .el-input input').entries()) await field.setValue(values[index])
  await page.get('input[type=radio][name=correct-choice][value=C]').setValue()
  await page.get('[aria-label="删除选项 B"]').trigger('click')
  expect(page.get<HTMLInputElement>('input[name=correct-choice][value=B]').element.checked).toBe(true)
  await page.get('[data-value="preview"]').trigger('click')
  expect(page.findAll('.draft-preview .option').map(row=>row.text())).toEqual(['A<1>','B3','C4'])
  expect(page.get('.draft-preview .answer').text()).toBe('B')
  await page.get('[data-value="write"]').trigger('click')
  expect(page.get<HTMLInputElement>('input[name=correct-choice][value=B]').element.checked).toBe(true)
  expect(request.post).not.toHaveBeenCalled()
})
