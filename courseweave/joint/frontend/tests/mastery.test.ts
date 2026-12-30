import { afterEach, it, expect, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import ElementPlus, { ElSelect } from 'element-plus'
import { getMastery, getMasteryDetail, getMasteryMatrix, type MasteryMetric, type MasteryRow } from '../src/api/mastery'
import MasteryPanel from '../src/components/grades/MasteryPanel.vue'
import { levels, matrixCells, matrixHint, percentage } from '../src/components/grades/mastery'

const api = vi.hoisted(()=>({get:vi.fn()}))
vi.mock('../src/api/request',()=>({default:api}))
enableAutoUnmount(afterEach)
afterEach(()=>vi.resetAllMocks())
const row:MasteryRow={student:{id:36,name:'许青',number:'00031'},cells:{
  93:{score:0,full:10,mastery:0,level:'WEAK',questionCount:1,taskCount:1,small:true},
}}
const node:MasteryMetric={
  id:93,name:'列表切片',chapterId:5,chapter:'容器',linked:1,advice:'样本较少',
  stats:{average:0,rate:0,valid:1,total:1,noData:0,coverage:100,score:0,full:10,fluent:0,good:0,
    basic:0,weakCount:1,questionCount:1,taskCount:1,level:'WEAK',weak:false,small:true},
}
const missing:MasteryMetric={...node,id:94,name:'字典遍历',stats:{...node.stats,valid:0,noData:1,average:null,rate:null,
  level:'NONE',small:false,weakCount:0,questionCount:0,taskCount:0}}
const data={individual:true,students:[row.student],nodes:[node,missing],chapters:[],tasks:[],edges:[],omitted:0,unlinked:0}

it('uses separate cells, text and colors for zero points and no evidence',()=>{
  const [zero,empty]=matrixCells([row],[node,missing])
  expect(zero?.value).toEqual([0,0,0])
  expect(empty?.value).toEqual([1,0,-1])
  expect(zero?.itemStyle.color).toBe(levels.WEAK.color)
  expect(empty?.itemStyle.color).toBe(levels.NONE.color)
  expect(matrixHint(row,node,row.cells[93])).toContain('0%')
  expect(matrixHint(row,missing)).toContain('暂无数据')
  expect(percentage(null)).toBe('—')
})
it('passes exact class, task, student and matrix scopes to the mastery API',async()=>{
  api.get.mockResolvedValue({data})
  await getMastery({classId:10})
  await getMasteryDetail(93,{classId:10,studentId:36,taskId:27})
  await getMasteryMatrix({classId:10,chapterId:5,page:2,pageSize:12,keyword:'许青'})
  expect(api.get.mock.calls.map(([url,config])=>[url,config.params])).toEqual([
    ['/api/mastery',{classId:10}],
    ['/api/mastery/nodes/93',{classId:10,studentId:36,taskId:27}],
    ['/api/mastery/heatmap',{classId:10,chapterId:5,page:2,pageSize:12,keyword:'许青'}],
  ])
})
it('displays real personal mastery, ignores late class responses and excludes small samples from weak topics',async()=>{
  let late!:(v:unknown)=>void
  api.get.mockReturnValueOnce(new Promise(resolve=>{late=resolve})).mockResolvedValueOnce({data})
  const view=mount(MasteryPanel,{props:{classId:10,personal:true},global:{plugins:[ElementPlus]}})
  await view.setProps({classId:20})
  await flushPromises()
  late({data:{...data,nodes:[{...node,name:'上一班数据'}]}})
  await flushPromises()
  expect(view.text()).toContain('列表切片')
  expect(view.text()).toContain('0%')
  expect(view.text()).toContain('暂无数据')
  expect(view.text()).not.toContain('上一班数据')
  expect(view.text()).not.toContain('热力图')
  await view.findAll('button').find(b=>b.text()==='薄弱知识点')!.trigger('click')
  await flushPromises()
  expect(view.text()).toContain('薄弱 0 个 · 待复核 0 个')
})

it('separates the class graph from student search and resets student scope on class changes', async () => {
  api.get.mockImplementation(async (_url, {params}) => ({data:{...data,individual:!!params.studentId}}))
  const view = mount(MasteryPanel, {
    props:{classId:10, initial:'graph', graphOnly:true},
    global:{plugins:[ElementPlus], stubs:{MasteryGraph:true}},
  })
  await flushPromises()
  const mode = (label:string) => view.findAll('.audience button').find(input => input.attributes('data-value') === label)!
  expect(view.find('.student-choice').exists()).toBe(false)
  await mode('student').trigger('click')
  expect(view.find('mastery-graph-stub').exists()).toBe(false)
  expect(view.get('.actions .el-dropdown button').attributes('disabled')).toBeDefined()
  view.findAllComponents(ElSelect).find(select=>select.classes().includes('student-choice'))!.vm.$emit('update:modelValue',36)
  await flushPromises()
  expect(api.get.mock.lastCall?.[1].params).toMatchObject({classId:10,studentId:36})
  await view.setProps({classId:20})
  await flushPromises()
  expect(api.get.mock.lastCall?.[1].params).toMatchObject({classId:20,studentId:undefined})
  expect(view.find('.student-choice').exists()).toBe(false)
  expect(view.find('mastery-graph-stub').exists()).toBe(true)
})
