import { afterEach, expect, it, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import type { PaperItem, PaperQuestionDto } from '../src/api/papers'
import { clearKnowledge, useCourseKnowledge } from '../src/stores/knowledgeHub'
import PaperLibrary from '../src/components/teacher/PaperLibrary.vue'
import ExamPreview from '../src/components/teacher/ExamPreview.vue'
import ExamPublishDialog from '../src/components/teacher/ExamPublishDialog.vue'
import KnowledgeTagInput from '../src/components/teacher/KnowledgeTagInput.vue'

const request = vi.hoisted(() => ({ get: vi.fn() }))
const push = vi.hoisted(() => vi.fn())
const route = vi.hoisted(() => ({ query: {} as { knowledgeNodeId?: string } }))
vi.mock('../src/api/request', () => ({ default: request }))
vi.mock('vue-router', () => ({ useRoute: () => route, useRouter: () => ({ push }) }))
enableAutoUnmount(afterEach)
afterEach(() => {
  clearKnowledge()
  route.query = {}
  vi.resetAllMocks()
})

function question(id: number, node = 14): PaperQuestionDto {
  return {
    id, questionType: 'SHORT', stem: '写出结果', difficulty: 'EASY', score: 4, questionScore: 5, sortOrder: id,
    optionsJson: '[]', answerJson: '"答案"', analysis: '', hasSnapshot: true, catalogNodeId: 101,
    knowledgeNodeIds: [node], validKnowledgeNodeIds: [node], knowledgeNodeNames: [node === 14 ? '循环条件' : '函数调用'],
  }
}

function paper(id: number, extra: Partial<PaperItem> = {}): PaperItem {
  return {
    id, revision: 7, paperTitle: '试卷' + id, generateType: 'MANUAL', status: 'READY', publicationCount: 0,
    hasSnapshot: true, hasContentSnapshot: true, knowledgeNodeIds: [14], validKnowledgeNodeIds: [14],
    durationMinutes: 30, totalScore: 10, createdBy: 1, createdAt: '2026-01-01', updatedAt: '2026-02-01',
    questions: [question(1), question(2)], ...extra,
  }
}

async function library(papers: PaperItem[]) {
  request.get.mockResolvedValue({ data: papers })
  const page = mount(PaperLibrary, {
    global: { plugins: [ElementPlus], stubs: { ExamPreview: true, ExamPublishDialog: true } },
  })
  await flushPromises()
  return page
}

it('sorts by last change then ID, uses snapshot labels once, and previews the paper scores', async () => {
  useCourseKnowledge().nodes.value = [
    { id: 14, courseId: 1, nodeName: '课程中已改名', level: 1, status: 'CONFIRMED' },
  ]
  const page = await library([paper(2), paper(1, { updatedAt: '2026-03-01' }), paper(3)])
  expect(page.findAll('.paper-row button.title').map(b => b.text())).toEqual(['试卷1', '试卷3', '试卷2'])
  const row = page.get('.paper-row')
  expect(row.get('.knowledge').text().match(/循环条件/g)).toHaveLength(1)
  expect(row.get('.knowledge').text()).not.toContain('课程中已改名')
  await row.get('button.title').trigger('click')
  const preview = page.getComponent(ExamPreview)
  expect(preview.props()).toMatchObject({
    paperId: 1, minutes: 30, publishable: true, rows: [{ id: 1, questionScore: 5 }, { id: 2, questionScore: 5 }],
  })
  preview.vm.$emit('publish')
  await flushPromises()
  expect(page.findComponent(ExamPreview).exists()).toBe(false)
  expect(page.getComponent(ExamPublishDialog).props()).toMatchObject({
    paperId: 1, revision: 7, records: false, modelValue: true,
  })
})

it('combines graph navigation with title search and resets both filters', async () => {
  route.query.knowledgeNodeId = '14'
  const page = await library([
    paper(1, { paperTitle: 'Python 练习' }), paper(2),
    paper(3, { paperTitle: 'Python 测验', knowledgeNodeIds: [28], validKnowledgeNodeIds: [28], questions: [question(1, 28)] }),
  ])
  expect(page.getComponent(KnowledgeTagInput).props('modelValue')).toEqual([14])
  expect(page.findAll('.paper-row')).toHaveLength(2)
  await page.get('.paper-filter input').setValue(' python ')
  expect(page.findAll('.paper-row')).toHaveLength(1)
  expect(page.get('.paper-row .title').text()).toBe('Python 练习')
  await page.get('.paper-filter').findAll('button').find(b => b.text() === '重置')!.trigger('click')
  expect(page.getComponent(KnowledgeTagInput).props('modelValue')).toEqual([])
  expect(page.findAll('.paper-row')).toHaveLength(3)
})

it('keeps invalid snapshots and unavailable questions out of the publishable tab', async () => {
  const page = await library([
    paper(1), paper(2, { hasContentSnapshot: false }), paper(3, { hasSnapshot: false }),
    paper(4, { questions: [{ ...question(1), validKnowledgeNodeIds: [] }] }),
    paper(5, { questions: [{ ...question(1), deleted: true }] }), paper(6, { status: 'ARCHIVED' }),
  ])
  await page.get('[data-paper-state="READY"]').trigger('click')
  expect(page.findAll('.paper-row')).toHaveLength(1)
  expect(page.get('.paper-row .title').text()).toBe('试卷1')
  await page.get('[data-paper-state="REVIEW"]').trigger('click')
  expect(page.findAll('.paper-row')).toHaveLength(4)
  for (const row of page.findAll('.paper-row')) {
    expect(row.findAll('button').find(b => b.text() === '发布考试')!.attributes('disabled')).toBeDefined()
  }
  await page.get('.paper-row .title').trigger('click')
  expect(page.getComponent(ExamPreview).props('publishable')).toBe(false)
})

it('routes automatic and manual drafts to their respective editors', async () => {
  const page = await library([paper(1, { status: 'DRAFT' }), paper(2, { status: 'DRAFT', generateType: 'AUTO' }), paper(3)])
  await page.get('[data-paper-state="DRAFT"]').trigger('click')
  const rows = page.findAll('.paper-row')
  expect(rows).toHaveLength(2)
  for (const row of rows) await row.findAll('button').find(b => b.text() === '编辑草稿')!.trigger('click')
  expect(push.mock.calls.map(([target]) => target)).toEqual([
    { path: '/teacher/exams/compose/auto', query: { paperId: 2 } },
    { path: '/teacher/exams/compose', query: { paperId: 1 } },
  ])
})

it('opens history for a used paper and prevents deleting a batch that contains it', async () => {
  const page = await library([paper(1), paper(2, { publicationCount: 3 })])
  await page.get('.select-page input').setValue(true)
  await vi.waitFor(() => expect(page.findAll('button').find(b => b.text().includes('批量删除'))?.attributes('disabled')).toBeDefined())
  await page.get('.paper-row .publication').trigger('click')
  expect(page.getComponent(ExamPublishDialog).props()).toMatchObject({
    modelValue: true, paperId: 2, revision: 7, records: true,
  })
})

it('reserves selection across pages but clears it when changing scope', async () => {
  const page = await library(Array.from({ length: 12 }, (_, i) => paper(i + 1)))
  const first = () => page.get<HTMLInputElement>('.paper-table tbody input[type=checkbox]')
  const goTo = async (index: number) => {
    await page.findAll('.el-pager li')[index]!.trigger('click')
    await flushPromises()
  }
  await first().setValue(true)
  await goTo(1)
  expect(page.get('.paper-row .ordinal').text()).toMatch(/^11/)
  expect(first().element.checked).toBe(false)
  await first().setValue(true)
  await goTo(0)
  expect(first().element.checked).toBe(true)
  await page.get('[data-paper-state="READY"]').trigger('click')
  await flushPromises()
  expect(first().element.checked).toBe(false)
  await first().setValue(true)
  await page.get('.paper-filter input').setValue('试卷12')
  await flushPromises()
  expect(first().element.checked).toBe(false)
})
