import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { DOMWrapper, enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import ElementPlus, { ElButton, ElDropdownItem } from 'element-plus'
import TeacherExamsView from '../src/views/teacher/TeacherExamsView.vue'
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
  await page.get('.filters button[aria-expanded]').trigger('click')
  const mode = page.get('[aria-label="知识点匹配"]')
  await mode.get('[data-value="all"]').trigger('click')
  await flushPromises()
  expect(page.text()).toContain('循环练习')
  expect(page.text()).not.toContain('条件练习')
  await mode.get('[data-value="unlinked"]').trigger('click')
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
  const tab = (type: string) => page.get('.question-groups [data-value="' + type + '"]')
  const rows = () => page.findAll('.bank-table .stem-link')
  const pick = () => page.get('.bank-table tbody input[type=checkbox]').setValue(true)
  expect(tab('all').text()).toContain('14')
  expect(tab('SINGLE').text()).toContain('12')
  expect(tab('JUDGE').text()).toContain('1')
  expect(rows().map(row => row.text())).toEqual(mixed.slice(0, 10).map(q => q.stem))
  await tab('SINGLE').trigger('click')
  await page.findAll('.question-list .el-pager li')[1].trigger('click')
  expect(rows()).toHaveLength(2)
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
  await button('保存题目').trigger('click')
  expect(toast).toHaveBeenCalledWith('请至少关联一个知识点。')
  editor.getComponent(KnowledgeTagInput).vm.$emit('update:modelValue', [14, 28])
  request.post.mockResolvedValueOnce({ data: { ...questions[0], id: 132, status:'PUBLISHED',
    stem:'简述循环的作用', knowledgeNodeIds:[14, 28] } }).mockResolvedValueOnce({ data: { id: 552 } })
  request.get.mockResolvedValueOnce({ data: { ...questions[0], id: 132, status: 'PUBLISHED',
    updatedAt: '2026-01-01T08:00:00', stem: '简述循环的作用', knowledgeNodeIds: [14, 28] } })
  await button('保存题目').trigger('click')
  await flushPromises()
  expect(request.get).toHaveBeenCalledWith('/api/questions/132')
  expect(page.find('[data-question-id="132"].basket-row').exists()).toBe(true)
  const unload = () => !window.dispatchEvent(new Event('beforeunload', { cancelable: true }))
  expect(unload()).toBe(true)
  await button('保存草稿').trigger('click')
  await flushPromises()
  expect(unload()).toBe(false)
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
  expect(page.find('.settings .el-input-number__increase').exists()).toBe(false)
  const values = ['A. <1>', '<2>', '3', '4']
  for (const [index, field] of page.findAll('.choice-editor-row input').entries()) await field.setValue(values[index])
  await page.get('[aria-label="设为正确答案 C"]').trigger('click')
  await page.get('[aria-label="删除选项 B"]').trigger('click')
  expect(page.get('[aria-label="设为正确答案 B"]').attributes('aria-pressed')).toBe('true')
  await page.get('[data-value="preview"]').trigger('click')
  expect(page.findAll('.draft-preview .option').map(row=>row.text())).toEqual(['A<1>','B3','C4'])
  expect(page.get('.draft-preview .answer').text()).toBe('B')
  await page.get('[data-value="write"]').trigger('click')
  expect(page.get('[aria-label="设为正确答案 B"]').attributes('aria-pressed')).toBe('true')
  expect(request.post).not.toHaveBeenCalled()
})
