import { afterEach, expect, it, vi } from 'vitest'
import { mount, enableAutoUnmount, flushPromises } from '@vue/test-utils'
import ElementPlus, { ElInputNumber, ElRadioGroup, ElSelect } from 'element-plus'
import { computed, reactive } from 'vue'
import WeightForm from '../src/components/grades/WeightForm.vue'
import PublishGrades from '../src/components/grades/PublishGrades.vue'
import GradeRecordDialog from '../src/components/grades/GradeRecordDialog.vue'
import GradeComparison from '../src/components/grades/GradeComparison.vue'
import ChartFrame from '../src/components/ChartFrame.vue'
import TeacherGradesView from '../src/views/teacher/TeacherGradesView.vue'
import ExistingRecommendation from '../src/components/grades/ExistingRecommendation.vue'
import GradePie from '../src/components/grades/GradePie.vue'
import GradePlot from '../src/components/grades/GradePlot.vue'
import TaskCharts from '../src/components/grades/TaskCharts.vue'
import { getBook, getRecord, type Book } from '../src/api/gradebook'
import { checkWeights, fmt, pct, validRange, states } from '../src/components/grades/gradeLabels'
import { teaching } from '../src/stores/teaching'

const request=vi.hoisted(()=>({get:vi.fn(),post:vi.fn(),put:vi.fn()}))
vi.mock('../src/api/request',()=>({default:request}))
vi.mock('vue-router',()=>({useRoute:()=>({query:{}}),useRouter:()=>({replace:vi.fn(),push:vi.fn()})}))
vi.mock('../src/stores/user',()=>({useUserStore:()=>({state:{user:{id:7}}})}))
vi.mock('../src/stores/teaching',()=>{
  const teaching=reactive({classId:21,classes:[{id:21,className:'甲班'},{id:22,className:'乙班'}]})
  return {teaching,scopedClasses:computed(()=>teaching.classes),refreshTeaching:vi.fn(),selectScope:vi.fn()}
})
vi.mock('../src/components/grades/GradeAnalytics.vue',()=>({default:{template:'<div />'}}))
vi.mock('../src/components/grades/MasteryPanel.vue',()=>({default:{template:'<div />'}}))
vi.mock('../src/components/grades/StudentGradeDrawer.vue',()=>({default:{template:'<div />'}}))
enableAutoUnmount(afterEach)
afterEach(()=>{vi.resetAllMocks()})
const global={plugins:[ElementPlus],stubs:{ElDialog:{template:'<section><slot/><slot name="footer"/></section>'}}}
const weights=[{label:'作业',value:20,taskCount:2},{label:'考试',value:80,taskCount:1}]
const book=(id:number):Book=>({
  classId:id,className:id===21?'甲班':'乙班',version:3,semester:'2026-1',weights,defaults:weights,
  page:1,pageSize:10,total:1,trend:[],tasks:[],
  stats:{size:1,count:1,average:0,highest:0,lowest:0,passRate:0,excellentRate:0,median:0,deviation:0,pending:1,ready:0,distribution:[]},
  students:[{studentId:301,studentNo:'0015',name:'学生'+id,stageScore:0,finalScore:null,completedWeight:20,publishedCount:1,components:[]}],
})

it('loads a same-semester comparison and keeps a valid manual choice when classes refresh',async({onTestFinished})=>{
  const original=teaching.classes
  onTestFinished(()=>{teaching.classes=original})
  const current={...original[0]!,semester:'2026-1'}
  const same={...original[1]!,semester:'2026-1'}
  const older={...same,id:23,className:'丙班',semester:'2025-2'}
  teaching.classes=[current]
  request.get.mockImplementation((path,{params})=>Promise.resolve({
    data:path==='/api/gradebook'?book(params.classId):{nodes:[]},
  }))
  const view=mount(GradeComparison,{global,props:{book:book(21)}})
  expect(request.get).not.toHaveBeenCalled()
  teaching.classes=[current,older,same]
  await flushPromises()
  const picker=view.getComponent(ElSelect)
  expect(picker.props('modelValue')).toBe(same.id)
  expect(view.findAll('.el-table')).toHaveLength(1)
  expect(view.get('.class-legend').text()).toMatch(/甲班.*乙班/)
  expect(view.getComponent(ChartFrame).props('options')).toMatchObject({
    xAxis:{data:['平均分','及格率','优秀率']},
    series:[{type:'bar',name:'甲班',data:[0,0,0]},{type:'bar',name:'乙班',data:[0,0,0]}],
  })
  expect(view.get('.comparison-plot').attributes('aria-label')).toContain('平均分 0 分，及格率 0%，优秀率 0%')
  picker.vm.$emit('update:modelValue',older.id)
  await flushPromises()
  teaching.classes=[same,current,older]
  await flushPromises()
  expect(picker.props('modelValue')).toBe(older.id)
  teaching.classes=[current,same]
  await flushPromises()
  expect(picker.props('modelValue')).toBe(same.id)
  expect(request.get.mock.calls.filter(([path])=>path==='/api/gradebook')
    .map(([,config])=>config.params.classId)).toEqual([21,22,21,23,21,22])
})

it('keeps all published sittings of the same paper together and shows mastery for the selected topic',async()=>{
  const exam=(paperId:number,taskId=paperId)=>({
    taskId,paperId,taskTitle:'考试 · 第'+taskId+'场',taskType:'EXAM',component:'考试',totalScore:100,
    published:true,expected:1,submitted:1,pending:0,graded:1,released:1,
    average:0,highest:0,lowest:0,passRate:0,excellentRate:0,
  })
  request.get.mockImplementation((path,{params})=>{
    const first=params.classId===21
    const tasks:Book['tasks']=[1,2,3,4,5,6].map(id=>exam(id))
    if(first) tasks.push(exam(5,50),exam(7),exam(7,70),exam(8))
    else tasks.push({...exam(7),published:false},{...exam(8),average:null})
    const nodes=[{id:1,name:'函数',stats:{valid:1,average:first?75:60}},{id:2,name:'循环',stats:{valid:1,average:first?90:80}}]
    return Promise.resolve({data:path==='/api/gradebook'?{...book(params.classId),tasks}:{nodes}})
  })
  const view=mount(GradeComparison,{global,props:{book:book(21)}})
  await flushPromises()
  const plot=view.getComponent(ChartFrame)
  expect(plot.props('options')).toMatchObject({
    xAxis:{data:['平均分','及格率','优秀率','平均掌握度']},
    series:[{data:[0,0,0,75]},{data:[0,0,0,60]}],
  })
  view.findAllComponents(ElSelect)[1]!.vm.$emit('update:modelValue',2)
  await flushPromises()
  expect(plot.props('options')).toMatchObject({series:[{data:[0,0,0,90]},{data:[0,0,0,80]}]})
  expect(view.text()).not.toContain('·')
  const exams=view.get('.same-paper')
  expect(exams.findAll('tbody tr.el-table__row')).toHaveLength(11)
  expect(exams.findAll('td[rowspan="3"]').map(td=>td.text())).toEqual(['5'])
  expect(exams.text()).toContain('第50场')
  await view.get('[aria-label="同卷考试分页"] .btn-next').trigger('click')
  await flushPromises()
  expect(exams.findAll('tbody tr.el-table__row')).toHaveLength(2)
  expect(exams.findAll('td[rowspan="2"]').map(td=>td.text())).toEqual(['6','考试（第6场）'])
  expect(exams.text()).not.toMatch(/第[78]场/)
})

it('keeps missing class scores distinct from zero in the comparison',async()=>{
  const empty=book(21)
  Object.assign(empty.stats,{count:0,average:null,passRate:null,excellentRate:null})
  const other=book(22)
  Object.assign(other.stats,{average:78.5,passRate:100,excellentRate:0})
  request.get.mockImplementation((path,{params})=>Promise.resolve({
    data:path==='/api/gradebook' ? (params.classId===21 ? empty : other) : {nodes:[]},
  }))
  const view=mount(GradeComparison,{global,props:{book:empty}})
  await flushPromises()
  expect(view.getComponent(ChartFrame).props('options')).toMatchObject({
    series:[{data:[null,null,null]},{data:[78.5,100,0]}],
  })
  expect(view.get('.comparison-plot').attributes('aria-label')).toContain('平均分 78.5 分，及格率 100%，优秀率 0%')
})

it('shows only recommendation sections and reasons supplied for the student',async()=>{
  request.get.mockResolvedValue({data:{summary:'复习列表切片',resources:[{title:'切片练习'}]}})
  const view=mount(ExistingRecommendation,{global,props:{classId:21,studentId:301}})
  await flushPromises()
  expect(view.get('.recommendation-summary').text()).toBe('复习列表切片')
  expect(view.get('.recommendation-grid').text()).toBe('推荐资源切片练习')
  expect(request.post).not.toHaveBeenCalled()
})

it('shows the grade composition and student chart with the table and opens weights in place',async()=>{
  teaching.classId=21
  request.get.mockResolvedValue({data:book(21)})
  const page=mount(TeacherGradesView,{global})
  await flushPromises()
  expect(page.find('.totals,.el-segmented').exists()).toBe(false)
  expect(page.findAll('nav [role=tab]').map(tab=>tab.text())).toEqual(['学生成绩','任务成绩','班级学情','知识点分析'])
  expect(page.getComponent(GradePie).props('items')).toEqual(weights)
  const headers=page.findAll('.list-table thead th').map(cell=>cell.text())
  expect(headers).toEqual(expect.arrayContaining(['作业','考试']))
  expect(headers.join('')).not.toContain('%')
  expect(page.getComponent(GradePlot).props('items')[0]).toMatchObject({label:'学生21',value:0})
  expect(page.get('.list-table').text()).toContain('学生21')
  expect(page.get('.teacher-table tbody .el-tag').text()).toBe('阶段成绩')
  expect(page.get('.teacher-table').element.style.height).toBe('')
  expect(page.findComponent(WeightForm).exists()).toBe(false)
  await page.findAll('button').find(b=>b.text()==='设置权重')!.trigger('click')
  expect(page.getComponent(WeightForm).props('book').classId).toBe(21)
})

it('requests one server page per change and resets to page one on size changes',async()=>{
  teaching.classId=21
  request.get.mockImplementation((_url,{params})=>{
    const data=book(21)
    const {page,pageSize}=params
    return Promise.resolve({data:{...data,total:24,page,pageSize,
      students:[{...data.students[0],name:'学生'+((page-1)*pageSize+1)}]}})
  })
  const view=mount(TeacherGradesView,{global})
  await flushPromises()
  const pager=view.get('.table-pagination')
  expect(pager.get('.total-text').text()).toBe('共 24 条')
  expect(pager.find('.el-pagination__jump input').exists()).toBe(true)
  await pager.get('.btn-next').trigger('click')
  await flushPromises()
  expect(view.get('.list-table tbody').text()).toContain('学生11')
  expect(view.getComponent(GradePlot).props('items')[0]?.label).toBe('学生11')
  pager.getComponent(ElSelect).vm.$emit('change',5)
  await flushPromises()
  expect(request.get.mock.calls.map(([,arg])=>[arg.params.page,arg.params.pageSize])).toEqual([[1,10],[2,10],[1,5]])
  expect(pager.get('.is-active').text()).toBe('1')
})

it('uses one paginator for task charts and table rows',async()=>{
  teaching.classId=21
  const data=book(21)
  data.tasks=Array.from({length:11},(_,i)=>({
    taskId:i+1,taskTitle:'作业编号'+(i+1),taskType:'HOMEWORK',component:'作业',totalScore:100,published:false,
    expected:1,submitted:1,pending:0,graded:1,released:0,average:80,highest:80,lowest:80,passRate:100,excellentRate:0,
  }))
  request.get.mockResolvedValue({data})
  const page=mount(TeacherGradesView,{global})
  await flushPromises()
  await page.get('nav #tab-tasks').trigger('click')
  await flushPromises()
  expect(page.findAll('.el-pagination')).toHaveLength(1)
  expect(page.getComponent(TaskCharts).props('tasks')[0]?.taskId).toBe(11)
  expect(page.get('.list-table tbody tr').text()).toContain('作业编号11')
  await page.get('.list-table tbody .el-checkbox input').setValue(true)
  await page.get('.el-pagination .btn-next').trigger('click')
  await flushPromises()
  expect(page.getComponent(TaskCharts).props('tasks').map(t=>t.taskId)).toEqual([1])
  expect(page.get('.list-table tbody tr').text()).toContain('作业编号1')
  await page.get('.list-table tbody .el-checkbox input').setValue(true)
  expect(page.get('.scope').text()).toContain('批量发布成绩（2）')
  await page.get('.el-pagination .btn-prev').trigger('click')
  await flushPromises()
  expect(page.get('.list-table tbody .el-checkbox').classes()).toContain('is-checked')
})

it('separates task score extremes and shows submission counts with grouped actions',async()=>{
  teaching.classId=21
  const data=book(21)
  const task={taskId:11,taskTitle:'函数与返回值',taskType:'HOMEWORK',component:'作业',totalScore:100,published:false,
    expected:29,submitted:1,pending:1,graded:0,released:0,average:null,highest:null,lowest:null,passRate:null,excellentRate:null}
  data.tasks=[{...task,taskId:10,published:true,highest:95.5,lowest:0},task]
  request.get.mockResolvedValue({data})
  const page=mount(TeacherGradesView,{global})
  await flushPromises()
  await page.get('nav #tab-tasks').trigger('click')
  await flushPromises()
  const table=page.get('.list-table')
  const headers=table.findAll('thead th').map(th=>th.text())
  expect(headers).toEqual(expect.arrayContaining(['最高分','最低分']))
  const [draft,published]=table.findAll('tbody tr')
  expect(draft!.get('.submission').text()).toBe('1 / 29')
  expect(draft!.text()).not.toContain('%')
  expect(draft!.get('.el-progress').attributes('aria-valuenow')).toBe('3.45')
  expect(draft!.findAll('td')[headers.indexOf('最高分')]!.text()).toBe('—')
  expect(published!.findAll('td')[headers.indexOf('最高分')]!.text()).toBe('95.5')
  expect(published!.findAll('td')[headers.indexOf('最低分')]!.text()).toBe('0')
  expect(draft!.findAll('.el-button-group button').map(b=>b.text())).toEqual(['详情','批改','发布成绩'])
  expect(published!.findAll('.el-button-group button').map(b=>b.text())).toEqual(['详情','查看提交'])
  await draft!.get('.el-button-group button').trigger('click')
  await flushPromises()
  expect(page.text()).toContain('返回任务列表')
  expect(page.text()).not.toContain('成绩未发布，仅教师可见')
})

it('shows only recorded timestamps and comments while keeping unanswered questions visible',async()=>{
  request.get.mockResolvedValueOnce({data:{
    taskTitle:'课程测验',status:'READY',submittedAt:'2026-08-01T08:30:00',gradedAt:'2026-08-01T09:00:00',
    score:5,totalScore:10,questions:[
      {questionId:1,stem:'第一题',answer:'',maxScore:5,score:0,comment:''},
      {questionId:2,stem:'第二题',answer:'A',maxScore:5,score:5,comment:'解答正确'},
    ],
  }})
  const page=mount(GradeRecordDialog,{global,props:{classId:21,revision:1,modelValue:{taskId:19,studentId:301,name:'学生甲'}}})
  await flushPromises()
  expect(page.get('.record-times').text()).toContain('批改于 2026-08-01 09:00')
  expect(page.text()).not.toMatch(/发布于|最近更正于|暂无评语/)
  expect(page.get('article').text()).toContain('未作答')
  expect(page.get('article').text()).not.toContain('教师评语')
  expect(page.text()).toContain('解答正确')
})

it('distinguishes actual zeroes from no grade and keeps operational states separate',()=>{
  expect(fmt(0)).toBe('0')
  expect(pct(0)).toBe('0%')
  expect(pct(null)).toBe('—')
  expect(fmt(undefined)).toBe('—')
  expect(new Set([states.ABSENT,states.MISSING,states.READY,states.PENDING,states.EXEMPT]).size).toBe(5)
  expect(validRange(60,59.99)).toBe(false)
  expect(validRange(0,0)).toBe(true)
})

it('sends real class, task and student ids and preserves an explicit zero filter',async()=>{
  request.get.mockResolvedValue({data:book(21)})
  await getBook(21,{status:'PUBLISHED',minScore:0,taskId:19})
  expect(request.get).toHaveBeenCalledWith('/api/gradebook',{params:{classId:21,status:'PUBLISHED',minScore:0,taskId:19}})
  await getRecord(21,19,301)
  expect(request.get).toHaveBeenCalledWith('/api/gradebook/record',{params:{classId:21,taskId:19,studentId:301}})
})

it('ignores stale class responses and renders a genuine zero with an incomplete final grade',async()=>{
  teaching.classId=21
  let late!:(value:{data:Book})=>void
  request.get.mockReturnValueOnce(new Promise(resolve=>{late=resolve})).mockResolvedValueOnce({data:book(22)})
  const page=mount(TeacherGradesView,{global})
  await flushPromises()
  teaching.classId=22
  await flushPromises()
  late({data:book(21)})
  await flushPromises()
  expect(page.text()).toContain('学生22')
  expect(page.text()).not.toContain('学生21')
  expect(page.get('.list-table tbody tr b').text()).toBe('0')
  expect(page.text()).toContain('阶段成绩')
  expect(page.text()).toContain('—')
  expect(request.get.mock.calls.map(call=>call[1].params.classId)).toEqual([21,22])
})

it('keeps the original grade header and four tabs without a second overview',async()=>{
  teaching.classId=21
  request.get.mockResolvedValue({data:book(21)})
  const page=mount(TeacherGradesView,{global})
  await flushPromises()
  const anchors=['header.sc-head h1','nav .el-tabs'].map(s=>page.get(s).element)
  const tabs=page.findAll('nav [role=tab]')
  expect(tabs).toHaveLength(4)
  for(const tab of tabs){
    await tab.trigger('click')
    await flushPromises()
    expect(tab.attributes('aria-selected')).toBe('true')
    expect(page.find('.list-overview,.stats-grid').exists()).toBe(false)
    anchors.forEach(el=>expect(page.element.contains(el)).toBe(true))
  }
})

it('validates decimal weights, explicit zero, duplicates and ranges',()=>{
  const check=(a:number,b:number)=>checkWeights([{label:'甲',value:a},{label:'乙',value:b}])
  expect(check(33.33,66.67)).toEqual({error:'',total:100})
  expect(check(0,100).error).toBe('')
  expect(check(33.32,66.67).error).toContain('还差 0.01%')
  expect(check(33.34,66.67).error).toContain('超出 0.01%')
  expect(check(-1,101).error).toBeTruthy()
  expect(checkWeights([{label:'甲',value:90},{label:' 甲',value:10}]).error).toBeTruthy()
})

it('preserves changes after a rejected weight save and submits the correct version',async()=>{
  const page=mount(WeightForm,{props:{book:book(21)},global})
  await flushPromises()
  const inputs=page.findAllComponents(ElInputNumber)
  inputs[0]!.vm.$emit('update:modelValue',15.5)
  inputs[1]!.vm.$emit('update:modelValue',84.5)
  await flushPromises()
  request.put.mockRejectedValueOnce(new Error('版本已更新'))
  await page.findAll('button').find(b=>b.text()==='保存配置')!.trigger('click')
  await flushPromises()
  expect(page.text()).toContain('版本已更新')
  expect(request.put).toHaveBeenCalledWith('/api/gradebook/weights',{version:3,weights:[{label:'作业',value:15.5},{label:'考试',value:84.5}]},{params:{classId:21}})
  expect(inputs[0]!.props('modelValue')).toBe(15.5)
  expect(page.emitted('saved')).toBeUndefined()
})

const check={taskId:19,taskTitle:'程序设计',classId:21,expected:2,submitted:1,graded:1,missing:1,pending:0,publishable:1,problems:[],published:false,missingStudents:[{name:'乙',studentNo:'003',studentId:33}]}
it('requires explicit missing policy, blocks repeats and sends the preflighted task ids',async()=>{
  request.get.mockResolvedValue({data:[check]})
  const page=mount(PublishGrades,{global,props:{modelValue:[19]}})
  await flushPromises()
  const confirm=page.findAll('button').find(b=>b.text()==='确认发布')!
  expect(confirm.attributes('disabled')).toBeDefined()
  expect(request.get).toHaveBeenCalledWith('/api/teacher/grades/publication',expect.objectContaining({params:{taskIds:'19'}}))
  page.getComponent(ElRadioGroup).vm.$emit('update:modelValue','EXEMPT')
  await flushPromises()
  request.post.mockResolvedValueOnce({data:[{...check,published:true}]})
  await Promise.all([confirm.trigger('click'),confirm.trigger('click')])
  await flushPromises()
  expect(request.post).toHaveBeenCalledTimes(1)
  expect(request.post).toHaveBeenCalledWith('/api/teacher/grades/publication',{taskIds:[19],missingPolicy:'EXEMPT'},expect.anything())
  expect(page.emitted('published')).toHaveLength(1)
})
it('shows pending grading problems and keeps publication disabled',async()=>{
  request.get.mockResolvedValue({data:[{...check,pending:1,problems:['仍有待批改的答卷']}]})
  const page=mount(PublishGrades,{global,props:{modelValue:[19]}})
  await flushPromises()
  expect(page.text()).toContain('仍有待批改的答卷')
  expect(page.findAll('button').find(b=>b.text()==='确认发布')!.attributes('disabled')).toBeDefined()
  expect(request.post).not.toHaveBeenCalled()
})
