import { expect,it,vi } from 'vitest'
import { mount,flushPromises } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import Tasks from '../src/views/student/StudentTasksView.vue'
import {studentScope} from '../src/stores/studentClass'
import {get} from '../src/api/teaching'

vi.mock('../src/stores/studentClass',async()=>({studentScope:(await import('vue')).reactive({classId:701})}))
vi.mock('../src/api/student',()=>({getStudentTasks:async()=>({data:[]})}))
vi.mock('../src/api/teaching',()=>({get:vi.fn(),post:vi.fn()}))

it('mounts practice even without formal tasks, refreshes and clears on class switch',async()=>{
  vi.mocked(get).mockResolvedValueOnce([]).mockResolvedValueOnce([{id:'a',title:'左连接练习',stage:'FIRST'}]).mockResolvedValue([])
  const view=mount(Tasks,{global:{plugins:[ElementPlus]}})
  await flushPromises()
  expect(get).toHaveBeenCalledWith('/api/student/checks?classId=701')
  await view.findAll('button').find(b=>b.text()==='刷新课堂练习')!.trigger('click')
  await flushPromises()
  expect(view.text()).toContain('开始练习')
  studentScope.classId=700
  await flushPromises()
  expect(get).toHaveBeenLastCalledWith('/api/student/checks?classId=700')
  expect(view.text()).not.toContain('左连接练习')
  view.unmount()
})
