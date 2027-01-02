import { afterEach, expect, it, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import PublishedReview from '../src/components/student/PublishedReview.vue'
import ChartFrame from '../src/components/ChartFrame.vue'
import StudyPlayer from '../src/components/video/StudyPlayer.vue'

const get = vi.hoisted(()=>vi.fn())
vi.mock('../src/api/request',()=>({default:{get}}))
enableAutoUnmount(afterEach)
afterEach(()=>vi.resetAllMocks())

const dimensions = [
  {dimensionName:'内容相关性',weight:30,score:0,reason:'内容偏题',improvement:'结合实验结果分析'},
  {dimensionName:'逻辑结构',weight:25,score:80,reason:'结构完整',improvement:'无'},
  {dimensionName:'知识点覆盖度',weight:30,score:90},
  {dimensionName:'创新性',weight:15,score:100},
]

async function review(data:unknown) {
  get.mockResolvedValueOnce({data})
  const wrapper = mount(PublishedReview,{
    props:{tid:19,cid:42},
    global:{plugins:[ElementPlus],stubs:{
      ChartFrame:true, StudyPlayer:true, RouterLink:RouterLinkStub,
      ElDialog:{template:'<section><slot /></section>'},
    }},
  })
  await flushPromises()
  return wrapper
}

it('plots the four raw dimension scores, preserving zero, and shows the adjusted official grade',async()=>{
  const page = await review({
    dimensions,weighted:62,score:65,chapter:'循环结构',
    coverage:[{name:'循环',status:'部分掌握',suggestion:'补充退出条件'}],
    strengths:['结构完整'],issues:['缺少注释'],improvements:['补齐边界测试','无'],
  })
  expect(get).toHaveBeenCalledWith('/api/grading/tasks/19/feedback',expect.anything())
  expect(page.findComponent(ChartFrame).props('options')).toMatchObject({
    radar:{indicator:dimensions.map(d=>({name:d.dimensionName,max:100}))},
    series:[{type:'radar',data:[{value:[0,80,90,100]}]}],
  })
  expect(page.get('[role=img]').attributes('aria-label')).toContain('内容相关性 0 分')
  expect(page.findAll('article')).toHaveLength(4)
  expect(page.get('article').text()).toContain('权重 30%')
  for(const text of ['加权得分 62 分','正式成绩 65 分','内容偏题','结合实验结果分析','部分掌握',
    '补充退出条件','缺少注释','补齐边界测试']) expect(page.text()).toContain(text)
  expect(page.text()).not.toContain('无')
})

it('keeps incomplete dimensions readable without inventing chart values or a score adjustment',async()=>{
  const page = await review({dimensions:[...dimensions.slice(0,3),{dimensionName:'创新性',weight:0}],score:91})
  expect(page.findComponent(ChartFrame).exists()).toBe(false)
  expect(page.get('article:last-child').text()).toContain('权重 0%')
  expect(page.get('article:last-child').text()).toContain('—')
  expect(page.text()).not.toMatch(/undefined|加权得分/)
})

it('preserves original question numbers without assigning an unrelated point to question zero or one',async()=>{
  const page = await review({
    questions:[{questionId:35},{questionId:10}],
    points:[{questionId:10,name:'得分点 1',score:0,maxScore:4},{questionId:12,name:'得分点 2',score:3,maxScore:4}],
  })
  expect(page.get('.point').text()).toContain('第 2 题')
  expect(page.get('.point').text()).toContain('0 / 4')
  expect(page.text()).toContain('得分点 2')
  expect(page.text()).not.toMatch(/第 [01] 题|四维表现/)
})

it('keeps the resource route, video marker, and selected class when opening a review clip',async()=>{
  const page = await review({resources:[
    {asset:'VIDEO:8',title:'列表详解',node:'切片',start:65,end:130},
    {asset:'VIDEO:9',title:'字典遍历',start:3648},
    {asset:'RESOURCE:5',title:'示例代码'},
  ]})
  const video = page.get('.published button')
  expect(video.text()).toContain('01:05 – 02:10')
  expect(page.findAll('.time')[1]!.text()).toBe('01:00:48')
  expect(page.findComponent(RouterLinkStub).props('to')).toEqual({name:'student-resources',query:{resourceId:'5'}})
  await video.trigger('click')
  expect(page.findComponent(StudyPlayer).props()).toMatchObject({asset:'VIDEO:8',start:65,classId:42})
})

it('retries unavailable feedback and omits empty groups',async()=>{
  get.mockRejectedValueOnce(new Error('offline'))
  const page = await review({weighted:0,score:0,strengths:['无','  '],dimensions:[],coverage:[]})
  await page.get('button').trigger('click')
  await flushPromises()
  expect(get).toHaveBeenCalledTimes(2)
  expect(page.text()).toBe('')
})
