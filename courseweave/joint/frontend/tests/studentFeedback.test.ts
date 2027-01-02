import { afterEach, expect, it, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { reactive } from 'vue'
import ElementPlus from 'element-plus'
import type { Book, BookStudent, GradeRecord, QuestionMark } from '../src/api/gradebook'
import { scoreSeries, markedQuestions } from '../src/utils/studentScores'
import StudentGradesView from '../src/views/student/StudentGradesView.vue'
import StudentGradeFeedback from '../src/components/student/StudentGradeFeedback.vue'
import StudentScoreCharts from '../src/components/student/StudentScoreCharts.vue'
import ChartFrame from '../src/components/ChartFrame.vue'

const request = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn() }))
const route = reactive({ query: { taskId: '' } })
vi.mock('../src/api/request', () => ({ default: request }))
vi.mock('vue-router', () => ({ useRoute: () => route }))
vi.mock('../src/stores/user', () => ({ useUserStore: () => ({ state: { user: { id: 37 } } }) }))
vi.mock('../src/stores/studentClass', () => ({ studentScope: reactive({ classId: 5 }) }))
vi.mock('../src/components/grades/MasteryPanel.vue', () => ({ default: { template: '<section/>' } }))
enableAutoUnmount(afterEach)
afterEach(() => { route.query.taskId = ''; vi.resetAllMocks() })

const task = (id: number, percent: number | null, extra: Partial<GradeRecord> = {}) => ({
  taskId:id, taskTitle:'练习'+id, taskType:'QUIZ', component:'测验', status:'PUBLISHED',
  published:true, counted:true, percent, score:percent, totalScore:100, publishedAt:'2026-09-0'+id, ...extra,
} as GradeRecord)
const records = [
  task(3, 90, { counted:false, comment:'已掌握切片' }),
  task(4, 75, { published:false, status:'READY', comment:'尚未发布' }),
  task(5, null, { status:'EXEMPT' }), task(2, 0), task(1, 80, { comment:'复习' }),
]
const trend = [
  { taskId:2, average:72.5 }, { taskId:1, average:0 }, { taskId:4, average:63 },
] as Book['trend']
const student = { studentId:37, stageScore:40, finalScore:null, publishedCount:3, completedWeight:100,
  records, components:[{ label:'测验', value:100, percent:40, completed:2, taskCount:4 }] } as BookStudent
const global = { plugins:[ElementPlus], stubs:{ ChartFrame:true, PublishedReview:true } }

it('uses publication order, joins averages by task and never imputes missing or exempt results', () => {
  const rows = scoreSeries([...records, task(7, 99, { status:'EXEMPT' }), task(8, null)], trend)
  expect(rows.map(r => [r.id, r.score, r.average])).toEqual([[1,80,0],[2,0,72.5],[3,90,null]])
  expect(records[0]?.taskId).toBe(3)
})

it('keeps the hover readout above the trend without covering marks or interpreting task titles as HTML', () => {
  const testStudent = { ...student, records:[task(1,56.5,{taskTitle:'<b>练习</b>'})] }
  const page = mount(StudentScoreCharts, { props:{student:testStudent, trend}, global })
  const { tooltip } = page.getComponent(ChartFrame).props('options')
  expect(tooltip).toMatchObject({ trigger:'axis', axisPointer:{ type:'shadow', z:0 } })
  if (!tooltip || Array.isArray(tooltip) || typeof tooltip.position !== 'function'
    || typeof tooltip.formatter !== 'function') throw Error('Missing trend tooltip')
  const tip = tooltip.formatter([{ dataIndex:0 }], '', () => {}) as HTMLElement
  expect(tip.textContent).toContain('<b>练习</b>')
  expect(tip.textContent).toContain('我的成绩 56.5')
  expect(tip.textContent).toContain('班级均分 0')
  expect(tip.childElementCount).toBe(0)
  for (const width of [270, 892]) {
    const result = tooltip.position([width/2,95], [], tip, null, { viewSize:[width,226], contentSize:[215,54] })
    expect(result).toEqual([width-215,-54])
  }
})

it('switches from counted to all published scores and opens the matching record', async () => {
  const page = mount(StudentScoreCharts, { props:{student, trend}, global })
  const chart = page.findComponent(ChartFrame)
  expect(chart.props('options')).toMatchObject({ series:[{data:[80,0]}, {data:[0,72.5]}] })
  expect(page.text()).toContain('待核算')
  chart.vm.$emit('pick', 1)
  await page.findAll('.el-segmented input')[1]!.setValue(true)
  await flushPromises()
  expect(chart.props('options')).toMatchObject({ series:[{data:[80,0,90]}, {data:[0,72.5,null]}] })
  chart.vm.$emit('pick', 2)
  expect(page.emitted('open')).toEqual([[2],[3]])
})

it('shows an empty trend without a made-up zero score or class comparison', () => {
  const page = mount(StudentScoreCharts, { props:{student:{...student, stageScore:null, publishedCount:0,
    records:[task(1,null)], components:[]}, trend}, global })
  expect(page.findComponent(ChartFrame).exists()).toBe(false)
  expect(page.text()).toContain('暂无已发布的成绩')
  expect(page.text()).not.toContain('班级均分')
  expect(page.get('.summary').text()).toContain('—')
})

it('keeps original numbers for zero and partial marks when filtering', async () => {
  const questions = [4,0,null,2].map((score,i) => ({questionId:i+14,score,maxScore:4,stem:'题目',answer:'A'})) as QuestionMark[]
  expect(markedQuestions(questions,true).map(q=>q.number)).toEqual([2,4])
  const page = mount(StudentGradeFeedback, {props:{detail:task(1,60,{questions})},global})
  await page.get('input[type="checkbox"]').setValue(true)
  expect(page.findAll('.mark').map(q=>q.attributes('data-question'))).toEqual(['2','4'])
  expect(page.get('.scores button').text()).toContain('0/4')
  expect(page.text()).not.toContain('暂无评语')
})

it('rejects unpublished links, reads the latest public comment and never generates advice on page load', async () => {
  route.query.taskId = '4'
  request.get.mockImplementation(async (path, {params}) => {
    if (path.endsWith('student-recommendations')) return {data:{summary:'已保存的建议'}}
    if (path.endsWith('/record')) return {data:records.find(r=>r.taskId===params.taskId)}
    return {data:{students:[student],trend}}
  })
  const page = mount(StudentGradesView, { global })
  await flushPromises()
  expect(request.get.mock.calls.some(([path])=>path.endsWith('/record'))).toBe(false)
  expect(page.get('.recent').text()).toContain('已掌握切片')
  expect(page.text()).not.toContain('尚未发布')
  expect(page.get('.records').text()).not.toContain('75')
  await page.get('.recent button').trigger('click')
  await flushPromises()
  expect(request.get).toHaveBeenCalledWith('/api/gradebook/record',{params:{classId:5,taskId:3,studentId:undefined}})
  expect(request.post).not.toHaveBeenCalled()
})

it('keeps the integrated homework and attachment link scoped to homework', async () => {
  const push = vi.fn()
  const page = mount(StudentGradeFeedback, {
    props: { detail: task(9, 88, { taskType: 'HOMEWORK' }), classId: 5 },
    global: { ...global, mocks: { $router: { push } } },
  })
  await page.findAll('button').find(button => button.text() === '查看作业与附件')!.trigger('click')
  expect(push).toHaveBeenCalledWith('/student/tasks/9')
  await page.setProps({ detail: task(10, 90, { taskType: 'EXAM' }) })
  expect(page.text()).not.toContain('查看作业与附件')
})
