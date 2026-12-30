import { afterEach, expect, it, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import { answered, blankValues, clockText, restoreAnswers } from '../src/utils/examSession'
import StudentQuizView from '../src/views/student/StudentQuizView.vue'

const request = vi.hoisted(() => ({ get:vi.fn(), post:vi.fn(), put:vi.fn() }))
vi.mock('../src/api/request', () => ({ default: request }))
vi.mock('vue-router', () => ({
  useRoute: () => ({ params:{ id:'3' } }), useRouter: () => ({ push:vi.fn() }),
  onBeforeRouteLeave:vi.fn(), onBeforeRouteUpdate:vi.fn(),
}))
enableAutoUnmount(afterEach)

it('accepts only current prompts and restores exact multiline source', () => {
  const source = 'if a:\n    print(a)'
  const restored = restoreAnswers([2,3],[{questionId:1,answer:'old',marked:true},{questionId:2,answer:source,marked:true}])
  expect(restored[1]).toBeUndefined()
  expect(restored[2]).toEqual({questionId:2,answer:source,marked:true})
  expect(restored[3]).toEqual({questionId:3,answer:'',marked:false})
})
it('all blanks are required for the answered badge, without trimming the actual input', () => {
  const q = {questionType:'FILL',blankCount:2}
  expect(answered(q,'["a"," "]')).toBe(false)
  expect(answered(q,'["a","b"]')).toBe(true)
  expect(blankValues('["a + b"," C "]',2)).toEqual(['a + b',' C '])
  expect(clockText(3601)).toBe('01:00:01')
  expect(clockText(-1)).toBe('00:00:00')
})
it('resumes a server draft and only writes the answer fields on navigation', async () => {
  request.get.mockResolvedValue({ data:[{id:3,taskTitle:'期末考试',taskType:'EXAM',studentStatus:'IN_PROGRESS'}] })
  const data = { taskId:3,attemptId:9,title:'期末考试',status:'IN_PROGRESS',revision:7,remainingSeconds:50,
    questions:[{id:1,questionType:'SINGLE',stem:'选择 Python 关键字',optionsJson:'["A. as","B. go"]',questionScore:4},
      {id:2,questionType:'SHORT',stem:'解释作用域',optionsJson:'[]',questionScore:6}],
    answers:[{questionId:1,answer:'A',marked:true}] }
  request.post.mockResolvedValue({data})
  request.put.mockResolvedValue({data:{...data,revision:8}})
  const wrapper = mount(StudentQuizView, {global:{ plugins:[ElementPlus], stubs:{teleport:true} }})
  await flushPromises()
  expect(wrapper.text()).toContain('取消标记')
  expect(wrapper.findAll('.options input')[0].element).toHaveProperty('checked',true)
  await wrapper.findAll('.options input')[1].setValue(true)
  await wrapper.findAll('button').find(b=>b.text().includes('下一题'))!.trigger('click')
  await flushPromises()
  expect(wrapper.text()).toContain('解释作用域')
  expect(request.put.mock.calls[0].slice(0,2)).toEqual(['/api/student/exams/3/answers',{
    attemptId:9,revision:7,answers:[{questionId:1,answer:'B',marked:true},{questionId:2,answer:'',marked:false}]
  }])
})
