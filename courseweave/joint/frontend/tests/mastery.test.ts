import { afterEach, it, expect, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import ElementPlus, { ElDropdown, ElSelect } from 'element-plus'
import * as masteryApi from '../src/api/mastery'
import { getMastery, getMasteryDetail, getMasteryMatrix, type MasteryMetric, type MasteryRow } from '../src/api/mastery'
import MasteryPanel from '../src/components/grades/MasteryPanel.vue'
import MasteryDrill from '../src/components/grades/MasteryDrill.vue'
import MasteryQuestions from '../src/components/grades/MasteryQuestions.vue'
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

const historic = {
  taskId:1, task:'期中考试', questionId:128, stem:'下列哪项是倒序切片？', questionType:'SINGLE',
  difficulty:'MEDIUM', questionScore:5, optionsJson:'["A. a[::-1]","B. a[:]"]', answerJson:'"A"',
  analysis:'步长为负数。', stats:node.stats,
}
async function mountDetail(personal=false) {
  api.get.mockResolvedValueOnce({data:{
    node, students:[row], answers:[], resources:[],
    questions:[historic,{...historic,taskId:2,task:'期末考试',stats:missing.stats}],
    relatedQuestions:[{id:128,name:'更新后的切片题',questionType:'JUDGE',answerJson:'true'}, {id:129,name:'旧版关联题'}],
  }})
  const page=mount(MasteryDrill,{
    props:{nodeId:93,personal,scope:{classId:10},data:{...data,individual:personal,courseId:1,className:'测试班',classId:10}},
    global:{plugins:[ElementPlus],stubs:{ElDrawer:{template:'<div><slot /></div>'},MyVideos:true}},
  })
  await flushPromises()
  return page
}

it('考试快照与题库题分开显示，同题不同考试各保留独立统计和解析开关',async()=>{
  const page=await mountDetail()
  expect(page.text()).not.toContain('测试班')
  expect(page.get('#pane-students').text()).toContain(node.advice)
  await page.get('#tab-questions').trigger('click')
  await flushPromises()
  const rows=page.findAll('#pane-questions .mastery-questions li')
  expect(rows).toHaveLength(2)
  expect(page.get('#pane-questions').find('.distribution').exists()).toBe(false)
  expect(rows[0]!.get('.paper-question .ordinal').text()).toBe('1.')
  expect(rows[0]!.get('.meta-line .score').text()).toBe('5 分')
  expect(rows[0]!.get('.meta-line .el-tag').text()).toBe('中等')
  expect(rows[0]!.text()).toContain('期中考试')
  expect(rows[0]!.get('.rate b').text()).toBe('0%')
  expect(rows[1]!.get('.rate b').text()).toBe('—')
  expect(rows[0]!.get('.options').text()).toContain('A. a[::-1]')
  expect(rows[0]!.get('.answer').text()).toContain('A')
  expect(rows[0]!.text()).not.toContain('步长为负数')
  await rows[0]!.get('.reference button').trigger('click')
  expect(rows[0]!.text()).toContain('步长为负数')
  expect(rows[0]!.get('.reference button').attributes('aria-expanded')).toBe('true')
  expect(rows[1]!.text()).not.toContain('步长为负数')
  await rows[0]!.get('.reference button').trigger('click')
  expect(rows[0]!.text()).not.toContain('步长为负数')
  await page.get('#tab-bank').trigger('click')
  await flushPromises()
  const bank=page.get('#pane-bank')
  expect(bank.text()).toContain('更新后的切片题')
  expect(bank.text()).toContain('判断题')
  expect(bank.text()).toContain('正确')
  expect(bank.text()).toContain('旧版关联题')
  expect(bank.text()).not.toContain('未提供')
  expect(bank.text()).not.toContain('得分率')
})

it('知识点题目沿用题库判断题识别、分空答案和主观题横线，旧题不补写缺失答案',async()=>{
  const page=mount(MasteryQuestions,{
    props:{items:[
      {id:1,name:'列表有序。',questionType:'SINGLE',optionsJson:'["A. 正确","B. 错误"]',answerJson:'"A"'},
      {id:2,name:'依次填写两个函数名',questionType:'FILL',answerJson:'[["min"],["max"]]'},
      {id:3,name:'旧题',questionType:'FILL'},
      {id:4,name:'解释切片',questionType:'SHORT',analysis:'答出起止位置',answerJson:'"参考作答"'},
      {id:5,name:'实现排序',questionType:'CODING',answerJson:'"return sorted(a)"'},
    ]},
    global:{plugins:[ElementPlus]},
  })
  const rows=page.findAll('.paper-question')
  expect(rows[0]!.get('.meta-line').text()).toContain('判断题')
  expect(rows[0]!.find('.options').exists()).toBe(false)
  expect(rows[0]!.get('.answer').text()).toContain('正确')
  expect(rows[1]!.get('.answer').text()).toMatch(/第 1 空\s*min\s*第 2 空\s*max/)
  expect(rows[2]!.find('.reference').exists()).toBe(false)
  expect(rows[3]!.findAll('.writing-space > span')).toHaveLength(4)
  expect(rows[4]!.findAll('.writing-space > span')).toHaveLength(7)
  expect(rows[3]!.get('button').text()).toContain('评分要点')
  await rows[3]!.get('button').trigger('click')
  expect(rows[3]!.get('.analysis').text()).toBe('答出起止位置')
})

it('个人视角不渲染题库和班级考题，响应里即使有教师数据也不显示',async()=>{
  const page=await mountDetail(true)
  expect(page.find('#tab-bank').exists()).toBe(false)
  expect(page.find('#tab-questions').exists()).toBe(false)
  expect(page.text()).not.toContain('更新后的切片题')
  expect(page.text()).not.toContain('步长为负数')
})

it('groups topics under chapter totals, opens matches and exports in chapter order',async({onTestFinished})=>{
  const download=vi.spyOn(masteryApi,'exportMastery').mockResolvedValue(undefined)
  onTestFinished(()=>{download.mockRestore()})
  const fn={...node,id:95,name:'函数调用',code:'FUNC01',chapterId:93,chapter:'函数'}
  const chapters=[
    {...node,id:5,name:'容器',stats:{...node.stats,average:72}},
    {...fn,id:93,name:'函数'},
  ]
  api.get.mockResolvedValue({data:{...data,className:'一班',individual:false,chapters,nodes:[fn,missing,node]}})
  const view=mount(MasteryPanel,{props:{classId:10},global:{plugins:[ElementPlus],stubs:{MasteryDrill:true}}})
  await flushPromises()
  expect(view.findAll('nav button').map(b=>b.text())).toEqual(['章节与知识点','热力图','知识图谱','薄弱知识点'])
  const expanded=()=>view.findAll('.chapter-name').filter(b=>b.attributes('aria-expanded')==='true').map(b=>b.text())
  expect(expanded()).toEqual(['容器'])
  expect(view.get('.chapter-row').text()).toContain('72%')
  expect(view.findAll('.topic-name').map(b=>b.text())).toEqual(['列表切片','字典遍历','函数调用'])
  expect(view.get('.teacher-table .topic-name .el-tag').text()).toBe('列表切片')
  expect(view.findAll('.el-table tbody .el-button').map(b=>b.text())).toEqual(['详情','详情','详情'])
  await view.findAll('.chapter-name')[1]!.trigger('click')
  expect(expanded()).toEqual(['容器','函数'])
  view.getComponent(ElDropdown).vm.$emit('command','nodes')
  expect(download).toHaveBeenCalledWith(expect.objectContaining({nodeIds:'93,94,95'}),'一班')
  await flushPromises()
  view.getComponent(ElDropdown).vm.$emit('command','chapters')
  expect(download).toHaveBeenCalledWith(expect.objectContaining({type:'chapters',classId:10}),'一班')
  await view.get('input[placeholder="搜索知识点或编码"]').setValue('FUNC01')
  await flushPromises()
  expect(expanded()).toEqual(['函数'])
  expect(view.findAll('.topic-name').map(b=>b.text())).toEqual(['函数调用'])
  await view.get('.topic-name').trigger('click')
  expect(view.getComponent(MasteryDrill).props('nodeId')).toBe(95)
})

it('旧章节入口回到合并表，学生端知识点表现直接展示可展开的章节汇总',async()=>{
  api.get.mockResolvedValue({data:{...data,chapters:[{...node,id:5,name:'容器'}]}})
  const view=mount(MasteryPanel,{props:{classId:10,studentId:37,initial:'chapters'},global:{plugins:[ElementPlus]}})
  await flushPromises()
  expect(view.findAll('nav button').map(b=>b.text())).toEqual(['章节与知识点','知识图谱','薄弱知识点'])
  expect(view.find('.chapter-row').exists()).toBe(true)
  expect(view.find('.chapter-list').exists()).toBe(false)
  await view.setProps({studentId:undefined,personal:true,embedded:true,initial:'overview'})
  await flushPromises()
  expect(view.find('nav[aria-label="掌握度视图"]').exists()).toBe(false)
  expect(view.find('.chapter-list').exists()).toBe(false)
  expect(view.get('.chapter-row').text()).toContain('0%')
  expect(view.get('.chapter-name').text()).toBe('容器')
  expect(view.get('.topic-name').text()).toBe('列表切片')
  await view.get('.chapter-name').trigger('click')
  expect(view.get('.chapter-name').attributes('aria-expanded')).toBe('false')
  await view.get('.chapter-name').trigger('click')
  expect(view.get('.chapter-name').attributes('aria-expanded')).toBe('true')
  await view.setProps({personal:false,embedded:false})
  expect(view.find('.chapter-list').exists()).toBe(false)
  expect(view.get('nav button').attributes('aria-pressed')).toBe('true')
})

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
it('shows class headcounts without repeating the coverage percentage',async()=>{
  const stats={...node.stats,valid:28,total:29,coverage:96.55}
  api.get.mockResolvedValue({data:{...data,individual:false,nodes:[{...node,stats}]}})
  const view=mount(MasteryPanel,{props:{classId:10},global:{plugins:[ElementPlus]}})
  await flushPromises()
  const table=view.get('.el-table')
  expect(table.get('thead').text()).toContain('人数')
  expect(table.text()).toContain('28 / 29')
  expect(table.text()).not.toMatch(/覆盖率|96\.55%/)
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
  expect(view.findAll('.mastery-rate .el-progress')).toHaveLength(1)
  expect(view.get('.mastery-rate .el-progress').attributes('aria-valuenow')).toBe('0')
  expect(view.text()).not.toContain('上一班数据')
  expect(view.text()).not.toContain('热力图')
  await view.findAll('button').find(b=>b.text()==='薄弱知识点')!.trigger('click')
  await flushPromises()
  expect(view.text()).toContain('薄弱 0 个 · 待复核 0 个')
})

it('opens a personal weak topic with the lost question filter enabled and omits repeated advice', async () => {
  const weak = {...node, advice:'重复的判断依据', stats:{...node.stats, weak:true, small:false, taskCount:2, questionCount:2}}
  api.get.mockResolvedValue({data:{...data,nodes:[weak]}})
  const page = mount(MasteryPanel,{props:{classId:10,personal:true,initial:'weak'},
    global:{plugins:[ElementPlus],stubs:{MasteryDrill:true}}})
  await flushPromises()
  expect(page.text()).not.toContain(weak.advice)
  expect(page.text()).toContain(weak.chapter)
  await page.findAll('button').find(b=>b.text()==='查看失分题')!.trigger('click')
  expect(page.getComponent(MasteryDrill).props()).toMatchObject({lostOnly:true, nodeId:weak.id})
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
