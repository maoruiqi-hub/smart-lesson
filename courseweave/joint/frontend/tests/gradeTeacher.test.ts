import { afterEach, expect, it, vi } from 'vitest'
import { mount, enableAutoUnmount, flushPromises } from '@vue/test-utils'
import ElementPlus, { ElInputNumber, ElRadioGroup } from 'element-plus'
import { computed, reactive } from 'vue'
import WeightForm from '../src/components/grades/WeightForm.vue'
import PublishGrades from '../src/components/grades/PublishGrades.vue'
import TeacherGradesView from '../src/views/teacher/TeacherGradesView.vue'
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
  expect(page.text()).toContain('0%')
  expect(page.text()).toContain('阶段成绩')
  expect(page.text()).toContain('—')
  expect(request.get.mock.calls.map(call=>call[1].params.classId)).toEqual([21,22])
})

it('retains one grade header, summary and tab bar across all five views',async()=>{
  teaching.classId=21
  request.get.mockResolvedValue({data:book(21)})
  const page=mount(TeacherGradesView,{global})
  await flushPromises()
  const anchors=['.list-overview h1','.totals .stats-grid','nav'].map(s=>page.get(s).element)
  const tabs=page.findAll('nav button')
  expect(tabs).toHaveLength(5)
  for(const tab of tabs){
    await tab.trigger('click')
    await flushPromises()
    expect(tab.attributes('aria-pressed')).toBe('true')
    expect(page.classes()).toContain('list-page')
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
