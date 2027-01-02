import {afterEach, expect, it, vi} from 'vitest'
import {enableAutoUnmount, flushPromises, mount} from '@vue/test-utils'
import ElementPlus from 'element-plus'
import TeachingAi from '../src/components/teacher/TeachingAi.vue'
import {sceneStatus} from '../src/stores/portable'

const api=vi.hoisted(()=>({get:vi.fn(),post:vi.fn(),delete:vi.fn()}))
vi.mock('../src/api/request',()=>({default:api}))
enableAutoUnmount(afterEach)
afterEach(()=>{vi.resetAllMocks()})

it('shows teaching actions without exposing even legacy provider fields or asking for a key',async()=>{
  api.get.mockResolvedValue({data:{active:true,scenes:{GRAPH:true,CHAT:true},model:'test-secret-model',host:'private.example.org'}})
  const page=mount(TeachingAi,{global:{plugins:[ElementPlus]}})
  await flushPromises()
  expect(page.text()).toContain('AI 已连接')
  await page.get('button').trigger('click')
  await flushPromises()
  const dialog=document.querySelector('.el-dialog')!
  expect(dialog.textContent).toContain('课件构图')
  expect(dialog.textContent).not.toMatch(/test-secret|private.example|密钥|API Key|Dify|个人 GPT/)
  expect(dialog.querySelector('input')).toBeNull()
  expect(api.post).not.toHaveBeenCalled()
  expect(api.delete).not.toHaveBeenCalled()
})
it('shows partial availability and preserves each workflow status',async()=>{
  const scenes={GRAPH:false,CHAT:false,CATALOG:false,HOMEWORK:true,EXAM:true,PAPER:true,RECOMMENDATION:true}
  api.get.mockResolvedValue({data:{active:true,scenes}})
  const page=mount(TeachingAi,{global:{plugins:[ElementPlus]}})
  await flushPromises()
  expect(page.text()).toContain('AI 部分可用')
  expect(sceneStatus.value).toEqual(scenes)
  await page.get('button').trigger('click')
  await flushPromises()
  const text=document.querySelector('.el-dialog')!.textContent!
  expect(text).toContain('智能组卷可用')
  expect(text).toContain('课程答疑暂不可用')
})

it('rechecks an unavailable course service and clears state on logout',async()=>{
  api.get.mockResolvedValueOnce({data:{active:false,scenes:{HOMEWORK:false}}})
    .mockResolvedValueOnce({data:{active:true,scenes:{HOMEWORK:true}}})
  const page=mount(TeachingAi,{global:{plugins:[ElementPlus]}})
  await flushPromises()
  expect(page.text()).toContain('AI 暂不可用')
  await page.get('button').trigger('click')
  await flushPromises()
  expect(sceneStatus.value?.HOMEWORK).toBe(true)
  page.unmount()
  expect(sceneStatus.value).toBeUndefined()
})
