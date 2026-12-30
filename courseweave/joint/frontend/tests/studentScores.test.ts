import { afterEach, it, expect, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { reactive } from 'vue'
import ElementPlus from 'element-plus'
import { gradeText, labelFor, answerText } from '../src/utils/studentScores'
import { getBook, getRecord, type QuestionMark } from '../src/api/gradebook'
import StudentGradesView from '../src/views/student/StudentGradesView.vue'
import QuestionStem from '../src/components/shared/QuestionStem.vue'

const request=vi.hoisted(()=>({ get:vi.fn() }))
vi.mock('../src/api/request',()=>({default:request}))
vi.mock('vue-router',()=>({ useRoute:()=>({query:{}}) }))
vi.mock('../src/stores/user',()=>({useUserStore:()=>({state:{user:{id:37}}})}))
vi.mock('../src/stores/studentClass',()=>({studentScope:reactive({classId:1})}))
vi.mock('../src/components/grades/MasteryPanel.vue',()=>({default:{template:'<section/>'}}))
import { studentScope } from '../src/stores/studentClass'

afterEach(()=>vi.resetAllMocks())
it('uses the selected class and lets the server resolve the current student',async()=>{
  request.get.mockResolvedValue({data:{}})
  await getBook(92)
  await getRecord(92,14)
  expect(request.get.mock.calls[0]).toEqual(['/api/gradebook',{params:{classId:92}}])
  expect(request.get.mock.calls[1]).toEqual(['/api/gradebook/record',{params:{classId:92,taskId:14,studentId:undefined}}])
})
it('keeps earned zero, no data, missing work and pending states distinct',()=>{
  expect(gradeText(0)).toBe('0')
  expect(gradeText(null)).toBe('—')
  expect(labelFor('MISSING')).toBe('未提交')
  expect(labelFor('ABSENT')).toBe('缺考')
  expect(labelFor('PENDING')).toBe('待批改')
  expect(labelFor('READY')).toBe('成绩暂未发布')
  expect(answerText({questionType:'FILL',answer:'["0",""]'} as QuestionMark)).toBe('第 1 空　0\n第 2 空　未作答')
})
it('discards a late response for an earlier class',async()=>{
  let finish!:(v:unknown)=>void
  request.get.mockImplementation((path,{params})=>{
    if(path.endsWith('/student-recommendations'))return Promise.resolve({data:{}})
    return params.classId===1 ? new Promise(resolve=>{finish=resolve}) : Promise.resolve({data:{className:'第二班',students:[]}})
  })
  const view=mount(StudentGradesView,{global:{plugins:[ElementPlus]}})
  studentScope.classId=2
  await flushPromises()
  finish({data:{className:'第一班',students:[]}})
  await flushPromises()
  expect(view.text()).toContain('第二班')
  expect(view.text()).not.toContain('第一班')
  view.unmount()
})
it('renders formulas in normal text, preserving code and literal markup',async()=>{
  const view=mount(QuestionStem,{props:{stem:'<p>平方 $x^2$</p><pre>print("$x$")</pre>'}})
  await vi.waitFor(()=>expect(view.find('.katex').exists()).toBe(true))
  expect(view.get('code').text()).toBe('print("$x$")')
  view.unmount()
})
