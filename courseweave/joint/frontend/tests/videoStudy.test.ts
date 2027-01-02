import {it,expect,vi,afterEach} from 'vitest'
import {mount,flushPromises} from '@vue/test-utils'
import ElementPlus,{ElSelect} from 'element-plus'
import {recordVideo} from '../src/components/video/recorder'
import {color,heatPalette,hint,noHeatData} from '../src/components/video/heat'
import HeatLegend from '../src/components/video/HeatLegend.vue'
import {clock,pct,type Batch,type Progress} from '../src/api/videoStudy'
import Player from '../src/components/video/StudyPlayer.vue'
import Correlation from '../src/components/video/CorrelationView.vue'
import SegmentStats from '../src/components/video/SegmentStats.vue'
vi.mock('vue-router',()=>({useRoute:()=>({query:{}}),useRouter:()=>({push:vi.fn()})}))
vi.mock('../src/stores/teaching',()=>({teaching:{classId:1},scopedClasses:{value:[]}}))
const api=vi.hoisted(()=>({overview:vi.fn(),detail:vi.fn(),begin:vi.fn(),analysis:vi.fn(),reporter:vi.fn(),book:vi.fn(),download:vi.fn()}))
vi.mock('../src/api/videoStudy',async orig=>({...await orig<object>(),...api}))
vi.mock('../src/api/gradebook',()=>({getBook:api.book}))
const progress={percent:91,complete:true,seconds:60,repeated:0,watched:[],gaps:[],repeatedRanges:[]} as unknown as Progress
afterEach(()=>{vi.restoreAllMocks();vi.clearAllMocks()})
function setup(fail=false){
 let now=0
 vi.spyOn(performance,'now').mockImplementation(()=>now)
 vi.spyOn(document,'hidden','get').mockReturnValue(false)
 const el=document.createElement('video')
 Object.defineProperties(el,{paused:{value:false},readyState:{value:4}})
 const queue:Batch[]=[],state=vi.fn()
 const recorder=recordVideo(el,'id',5000,105,async b=>{
   queue.push(b)
   if(fail&&queue.length===1)throw Error()
   return progress
 },vi.fn(),state)
 const fire=(name:string,time:number,seconds:number)=>{
   now=time;el.currentTime=seconds;el.dispatchEvent(new Event(name))
 }
 return {fire,queue,state,el,...recorder}
}
it('pause and buffering stay outside the valid window',async()=>{
 const r=setup()
 r.fire('pause',1000,1);r.fire('playing',61000,1);r.fire('waiting',62000,2)
 r.fire('playing',72000,2);r.fire('pause',73000,3)
 await flushPromises()
 expect(r.queue.map(b=>b.ended-b.began)).toEqual([1000,1000,1000]);r.dispose()
})
it('seek only checkpoints, speed changes begin a separate span',async()=>{
 const r=setup()
 r.fire('timeupdate',1000,1);r.fire('seeking',1050,88);r.fire('seeked',1400,88)
 r.el.playbackRate=2;r.fire('ratechange',1400,88);r.fire('pause',2400,90)
 await flushPromises()
 expect(r.queue.map(b=>[b.fromMs,b.toMs])).toEqual([[0,1000],[88000,88000],[88000,90000]])
 expect(r.queue.at(-1)?.speed).toBe(2);r.dispose()
})
it('batches samples and sends a single close on destruction',async()=>{
 const r=setup()
 for(let i=1;i<=42;i++)r.fire('timeupdate',i*250,i/4)
 r.dispose();r.dispose();r.fire('playing',12000,14);r.fire('timeupdate',13000,15)
 await flushPromises()
 expect(r.queue.map(b=>[b.close,b.toMs])).toEqual([[false,10000],[true,10500]])
})
it('keeps the event id when retrying a failed request',async()=>{
 const r=setup(true);r.fire('pause',500,0.5);await flushPromises()
 expect(r.state).toHaveBeenCalledWith('尚未保存，点击重试')
 await r.retry();expect(r.queue[0]).toStrictEqual(r.queue[1]);r.dispose()
})
it('uses the video resource palette for the legend, timeline and student heat cells',async()=>{
 expect(heatPalette).toEqual(['#ffffcc','#ffeda0','#fed976','#feb24c','#fd8d3c','#f03b20','#bd0026'])
 expect(color(null,100)).toBe(noHeatData)
 expect(color(0,100)).toBe('rgba(255,255,204,1)')
 expect(color(50,100)).toBe('rgba(254,178,76,1)')
 expect(color(100,100)).toBe('rgba(189,0,38,1)')
 expect(color(25,100)).toBe('rgba(255,227,139,1)')
 expect(color(12,24)).toBe(color(50,100))
 expect(color(0,0)).toBe(color(0,100))
 expect(color(120,100)).toBe(color(100,100))
 const legend=mount(HeatLegend)
 expect(legend.text()).toContain('100%')
 expect(legend.text()).toContain('无数据')
 await legend.setProps({max:23,unit:' 人'})
 expect(legend.text()).toContain('23 人')
 await legend.setProps({max:0,unit:' 秒'})
 expect(legend.text()).toContain('0 秒')
 expect(legend.find('.scale').exists()).toBe(false)
 legend.unmount()
})
it('distinguishes missing slices and uses real final slice length',()=>{
 expect(color(null,100)).not.toEqual(color(0,100))
 expect(hint('片段',{start:100,end:105,viewers:1,expected:1,rate:100,reviewers:0,content:5,covered:5,repeated:0,average:5})).toContain('01:40–01:45')
 expect(pct(null)).toBe('—');expect(pct(0)).toBe('0%');expect(clock(3600)).toBe('01:00:00')
})
it('shows current segment values and precise seconds without table cells',async()=>{
 const segment={start:40,end:50,viewers:18,expected:29,rate:62.07,reviewers:10,repeated:100,content:280,covered:180,average:6.21}
 const stats=mount(SegmentStats,{props:{segment},global:{plugins:[ElementPlus]}})
 expect(stats.attributes('aria-label')).toBe('片段观看统计')
 expect(stats.find('table').exists()).toBe(false)
 const values=()=>stats.findAll('dd').map(v=>v.text().replace(/\s/g,''))
 expect(values()).toEqual(['00:40–00:50','62.07%','18/29人','10人','100秒','6.21秒','280秒'])
 expect(stats.get('[role=progressbar]').attributes('aria-valuenow')).toBe('62.07')
 const last={start:100,end:105,viewers:0,expected:29,rate:0,reviewers:0,repeated:0,content:0,covered:0,average:0}
 await stats.setProps({segment:last})
 expect(values()).toEqual(['01:40–01:45','0%','0/29人','0人','0秒','0秒','0秒'])
 await stats.setProps({segment:{...last,expected:0,average:null,rate:null}})
 expect(values()[1]).toBe('—')
 expect(values()[5]).toBe('—')
 expect(stats.find('[role=progressbar]').exists()).toBe(false)
 stats.unmount()
})
it('resumes media, shows completion and disposes when switching asset and class',async()=>{
 api.detail.mockResolvedValue({video:{asset:{url:'/example.mp4',key:'VIDEO:1',duration:100,markers:[]},topics:[],threshold:90}})
 api.begin.mockResolvedValue({progress,position:36,serverTime:200,session:'a'})
 const send=vi.fn().mockResolvedValue(progress)
 api.reporter.mockReturnValue(send)
 vi.spyOn(HTMLMediaElement.prototype,'play').mockResolvedValue()
 const w=mount(Player,{props:{classId:1,asset:'VIDEO:1'},global:{plugins:[ElementPlus]}})
 await flushPromises()
 expect(w.text()).toContain('91%');expect(w.text()).toContain('已完成')
 await w.find('.continue button').trigger('click')
 expect(w.get('video').element.currentTime).toBe(36)
 await w.setProps({asset:'RESOURCE:2',classId:2});await flushPromises()
 expect(api.detail).toHaveBeenLastCalledWith(expect.objectContaining({classId:2,asset:'RESOURCE:2'}))
 expect(send.mock.calls[0]?.[0].close).toBe(true)
 w.unmount();expect(send).toHaveBeenCalledTimes(2)
})
it('switches exams and renders insufficient sample state',async()=>{
 api.analysis.mockImplementation(async({examId})=>({examId,exam:'考试'+examId,total:3,stats:{message:'样本不足'},points:[],excluded:{},groups:[],quadrants:[]}))
 const w=mount(Correlation,{props:{data:{classId:1,exams:[{id:1,title:'甲'},{id:2,title:'乙'}],videos:[],chapters:[]} as any},
   global:{plugins:[ElementPlus],stubs:{ChartFrame:true}}})
 await flushPromises()
 expect(api.analysis.mock.calls.map(a=>a[0].examId)).toEqual([1,2])
 expect(w.text()).toContain('样本不足');expect(w.text()).toContain('不可计算')
 w.unmount()
})
function examView(ids:number[]){
 return mount(Correlation,{props:{data:{classId:700,exams:ids.map(id=>({id,title:'考试'+id})),videos:[],chapters:[]} as any},
  global:{plugins:[ElementPlus],stubs:{ChartFrame:true}}})
}
function examResult(examId:number,n:number,pearson:number|null){
 return {examId,exam:'考试'+examId,total:29,metric:'coverage',until:1234567,
  stats:{message:pearson==null?'样本不足':'相关性较弱',pearson,spearman:pearson,meanX:59.18,meanY:72.18},
  points:Array.from({length:n},(_,i)=>({x:i,seconds:60+2*i,score:45+i})),
  excluded:{缺考:29-n},groups:[],quadrants:[]}
}
it('skips sparse releases with one grade summary and preserves manual selection and export',async()=>{
 const ids=[...Array.from({length:12},(_,i)=>100-i),22,21,19]
 api.book.mockResolvedValue({tasks:ids.map(taskId=>({taskId,graded:taskId<30?28:1,lowest:taskId<30?50:80,highest:80}))})
 api.analysis.mockImplementation(async({examId})=>examId===22?examResult(22,28,0):examResult(examId,1,null))
 const w=examView(ids)
 await flushPromises()
 expect(api.book).toHaveBeenCalledExactlyOnceWith(700,{pageSize:1})
 expect(api.analysis.mock.calls.map(([q])=>q.examId)).toEqual([22])
 expect(w.get('.vs-head h2').text()).toBe('考试22')
 expect(w.get('.stat').text()).toContain('28 / 29 人')
 expect(w.get('.stat').text()).toContain('59.18%')
 expect(w.get('.stat').text()).toContain('01:27')
 expect(w.get('.stat').text()).toContain('45 – 72')
 expect(w.get('.stat strong').text()).toBe('0.0000')
 const save=()=>w.findAll('button').find(b=>b.text()==='导出分析')!.trigger('click')
 await save()
 expect(api.download).toHaveBeenLastCalledWith('analysis',expect.objectContaining({examId:22}))
 const picker=w.getComponent(ElSelect)
 picker.vm.$emit('update:modelValue',100)
 picker.vm.$emit('change',100)
 await flushPromises()
 expect(api.analysis.mock.calls.map(([q])=>q.examId)).toEqual([22,100])
 expect(w.get('.stat').text()).toContain('1 / 29 人')
 expect(w.get('.stat').text()).not.toContain('考核分数范围')
 expect(w.get('.stat').text()).toContain('样本不足')
 await save()
 expect(api.download).toHaveBeenLastCalledWith('analysis',expect.objectContaining({examId:100}))
 w.unmount()
})
it('verifies real matched samples and keeps the larger group if no correlation can be computed',async()=>{
 api.analysis.mockImplementation(async({examId})=>examResult(examId,examId===1?1:8,null))
 const w=examView([1,2])
 await flushPromises()
 expect(w.get('.vs-head h2').text()).toBe('考试2')
 expect(w.get('.stat').text()).toContain('8 / 29 人')
 expect(w.get('.stat').text()).toContain('不可计算')
 w.unmount()
})
it('does not replace a manual exam with a late automatic response',async()=>{
 let finish!:(value:ReturnType<typeof examResult>)=>void
 api.analysis.mockImplementationOnce(()=>new Promise(resolve=>{finish=resolve}))
  .mockResolvedValueOnce(examResult(2,1,null))
 const w=examView([1,2])
 await flushPromises()
 const picker=w.getComponent(ElSelect)
 picker.vm.$emit('update:modelValue',2)
 picker.vm.$emit('change',2)
 await flushPromises()
 finish(examResult(1,28,0.7))
 await flushPromises()
 expect(w.get('.vs-head h2').text()).toBe('考试2')
 expect(w.get('.stat').text()).toContain('1 / 29 人')
 w.unmount()
})
it('uses the matched samples when the summary or an alternate exam cannot load',async()=>{
 api.book.mockRejectedValueOnce(new Error('summary unavailable'))
 api.analysis.mockResolvedValueOnce(examResult(1,6,null)).mockRejectedValueOnce(new Error('alternate unavailable'))
 const w=examView([1,2,3])
 await flushPromises()
 expect(w.get('.stat').text()).toContain('6 / 29 人')
 expect(w.get('.vs-head h2').text()).toBe('考试1')
 expect(w.text()).not.toContain('无法分析')
 w.unmount()
})
it('keeps manual choices on failure and retries only the chosen exam',async()=>{
 api.analysis.mockResolvedValueOnce(examResult(1,20,0.2))
  .mockRejectedValueOnce(new Error('failed')).mockResolvedValueOnce(examResult(2,4,null))
 const w=examView([1,2])
 await flushPromises()
 const picker=w.getComponent(ElSelect)
 picker.vm.$emit('update:modelValue',2)
 picker.vm.$emit('change',2)
 await flushPromises()
 expect(w.text()).toContain('无法分析')
 await w.get('.el-empty .el-button').trigger('click')
 await flushPromises()
 expect(api.analysis.mock.calls.map(([q])=>q.examId)).toEqual([1,2,2])
 expect(w.get('.stat').text()).toContain('4 / 29 人')
 w.unmount()
})

it('概览和章节页在标签下显示五项统计，关联分析隐藏概览统计，无样本时只列出排除原因', async () => {
  const { default: Study } = await import('../src/views/teacher/VideoStudyView.vue')
  api.overview.mockResolvedValue({
    classId:1, assigned:0, active:0, people:30, videos:[], chapters:[], trend:[],
    exams:[{id:10,title:'测验'}], outstanding:[],
  })
  api.analysis.mockResolvedValue({
    exam:'测验', total:30, stats:{message:'样本不足'}, points:[], excluded:{无考前视频任务:30}, groups:[], quadrants:[],
  })
  const page=mount(Study,{global:{plugins:[ElementPlus],stubs:{ChartFrame:true}}})
  await flushPromises()
  expect(page.get('.vs-head h1').text()).toBe('视频学习分析')
  expect(page.find('.list-overview').exists()).toBe(false)
  expect(page.findAll('.el-tabs + .vs-numbers > div')).toHaveLength(5)
  for(const id of ['chapters','analysis','videos','analysis']){
    await page.get('#tab-'+id).trigger('click')
    await flushPromises()
    expect(page.findAll('.vs-numbers > div')).toHaveLength(id==='analysis'?0:5)
    expect(page.find('.vs-head .vs-tools').exists()).toBe(id!=='analysis')
  }
  expect(page.get('.sample-summary').text()).toContain('无考前视频任务')
  expect(page.find('.vs-pair').exists()).toBe(false)
  expect(page.findAll('.vs-tools .el-select')).toHaveLength(4)
  page.unmount()
})
