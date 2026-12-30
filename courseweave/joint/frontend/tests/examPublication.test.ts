import { afterEach, it, expect, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import ElementPlus, { ElSelect, ElCheckbox, ElDatePicker } from 'element-plus'
import ExamPublishDialog from '../src/components/teacher/ExamPublishDialog.vue'

const api = vi.hoisted(() => ({ getPapers: vi.fn(), publishExam: vi.fn(), publicationHistory: vi.fn() }))
vi.mock('../src/api/papers', () => api)
vi.mock('../src/api/examSessions', () => api)
vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }) }))
vi.mock('../src/stores/teaching', () => ({ teaching: { classes: [
  { id: 20, className: '甲班', status: 'OPEN' },
  { id: 25, className: '乙班', status: 'OPEN' },
  { id: 39, className: '已结课班', status: 'CLOSED' },
] } }))

enableAutoUnmount(afterEach)
afterEach(() => vi.resetAllMocks())

const paper = { id: 6, revision: 3, status: 'READY', hasContentSnapshot: true, durationMinutes: 45,
  paperTitle: '函数测验', totalScore: 10, questions: [{ catalogNodeId: 88, knowledgeNodeIds: [32] }] }

async function dialog(revision = 3) {
  api.getPapers.mockResolvedValue({ data: [paper] })
  const view = mount(ExamPublishDialog, {
    props: { modelValue: true, paperId: paper.id, revision },
    global: { plugins: [ElementPlus], stubs: {
      ElDialog: { template: '<section><slot/><slot name="footer"/></section>' },
    } },
  })
  await flushPromises()
  return view
}

it('rejects a stale preview before publication', async () => {
  const view = await dialog(2)
  expect(view.text()).toContain('试卷状态已变化')
  expect(view.find('.publish-fields').exists()).toBe(false)
  expect(api.publishExam).not.toHaveBeenCalled()
})

it('validates class selection and per-class dates, keeping a request id on retry', async () => {
  const view = await dialog()
  const confirm = async () => {
    const button = view.findAll('button').find(b => b.text() === '确认发布')!
    await button.trigger('click')
    await flushPromises()
  }
  await confirm()
  expect(view.text()).toContain('请选择目标教学班')
  view.getComponent(ElSelect).vm.$emit('update:modelValue', [25, 20])
  await flushPromises()
  view.getComponent(ElCheckbox).vm.$emit('update:modelValue', true)
  await flushPromises()
  const dates = view.findAllComponents(ElDatePicker)
  expect(dates).toHaveLength(4)
  for (const [i, time] of ['10:00','09:00','14:00','15:00'].entries()) {
    dates[i]!.vm.$emit('update:modelValue', '2099-01-01T' + time + ':00')
  }
  await confirm()
  expect(view.text()).toContain('请检查各班开始和截止时间')
  expect(api.publishExam).not.toHaveBeenCalled()
  dates[1]!.vm.$emit('update:modelValue', '2099-01-01T11:00:00')
  api.publishExam.mockRejectedValueOnce(new Error('请重试')).mockResolvedValueOnce({ data: [43, 45] })
  await confirm()
  expect(view.text()).toContain('请重试')
  await confirm()
  expect(api.publishExam).toHaveBeenCalledTimes(2)
  const [id, body] = api.publishExam.mock.calls[0]!
  expect(id).toBe(6)
  expect(body).toMatchObject({ revision: 3, durationMinutes: 45, taskTitle: '函数测验',
    targets: [{ classId: 25, deadlineAt: '2099-01-01T11:00:00' }, { classId: 20, startAt: '2099-01-01T14:00:00' }] })
  expect(body.requestId).toBeTruthy()
  expect(api.publishExam.mock.calls[1]![1].requestId).toBe(body.requestId)
  expect(view.emitted('published')).toEqual([[[43, 45]]])
})
