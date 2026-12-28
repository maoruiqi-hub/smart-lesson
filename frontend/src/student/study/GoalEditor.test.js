import {mount,flushPromises} from '@vue/test-utils'
import {it,expect,vi} from 'vitest'
import {saveGoal} from './api'
import GoalEditor from './GoalEditor.vue'

vi.mock('./api',()=>({saveGoal:vi.fn()}))
vi.mock('../../utils/authContext',()=>({getStudentId:()=> '7701'}))

it('自定义目标校验，防连点，持久化版本与清除',async()=>{
  const w=mount(GoalEditor,{props:{course:'1'}})
  await w.get('button').trigger('click')
  await w.get('select').setValue('custom')
  expect(w.get('form button').element.disabled).toBe(true)
  await w.get('input').setValue(' 切片 ')
  let finish
  saveGoal.mockReturnValueOnce(new Promise(resolve=>{finish=resolve}))
  await w.get('form').trigger('submit')
  await w.get('form').trigger('submit')
  expect(saveGoal).toHaveBeenCalledOnce()
  expect(saveGoal).toHaveBeenCalledWith({courseCode:'1',preset:'custom',text:'切片',clear:false,version:0})
  const goal={preset:'custom',text:'切片',version:1,source:'rule',recommended:['102']}
  finish({goal,route:'已更新'})
  await flushPromises()
  expect(w.emitted('saved')[0][0].goal).toEqual(goal)
  await w.setProps({goal})
  expect(w.text()).toContain('规则推荐')
  await w.get('button').trigger('click')
  saveGoal.mockRejectedValueOnce({code:409})
  await w.get('form button[type=button]').trigger('click')
  await flushPromises()
  expect(saveGoal).toHaveBeenLastCalledWith(expect.objectContaining({clear:true,version:1}))
  expect(w.get('input').element.value).toBe('切片')
  expect(w.text()).toContain('刷新')
  w.unmount()
})
