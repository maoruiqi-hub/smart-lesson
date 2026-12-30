import {it,expect,vi,afterEach} from 'vitest'
import {mount,flushPromises} from '@vue/test-utils'
import ElementPlus from 'element-plus'
import {recordVideo} from '../src/components/video/recorder'
import {color,hint} from '../src/components/video/heat'
import {clock,pct,type Batch,type Progress} from '../src/api/videoStudy'
import Player from '../src/components/video/StudyPlayer.vue'
import Correlation from '../src/components/video/CorrelationView.vue'
vi.mock('vue-router',()=>({useRoute:()=>({query:{}}),useRouter:()=>({push:vi.fn()})}))
vi.mock('../src/stores/teaching',()=>({teaching:{classId:1},scopedClasses:{value:[]}}))
const api=vi.hoisted(()=>({overview:vi.fn(),detail:vi.fn(),begin:vi.fn(),analysis:vi.fn(),reporter:vi.fn()}))
vi.mock('../src/api/videoStudy',async orig=>({...await orig<object>(),...api}))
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
it('distinguishes missing slices and uses real final slice length',()=>{
 expect(color(null,100)).not.toEqual(color(0,100))
 expect(hint('片段',{start:100,end:105,viewers:1,expected:1,rate:100,reviewers:0,content:5,covered:5,repeated:0,average:5})).toContain('01:40–01:45')
 expect(pct(null)).toBe('—');expect(pct(0)).toBe('0%');expect(clock(3600)).toBe('01:00:00')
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
 api.analysis.mockImplementation(async({examId})=>({exam:'考试'+examId,total:3,stats:{message:'样本不足'},points:[],excluded:{},groups:[],quadrants:[]}))
 const w=mount(Correlation,{props:{data:{classId:1,exams:[{id:1,title:'甲'},{id:2,title:'乙'}],videos:[],chapters:[]} as any},
   global:{plugins:[ElementPlus],stubs:{ChartFrame:true}}})
 await flushPromises()
 expect(api.analysis.mock.calls.map(a=>a[0].examId)).toEqual([1,2])
 expect(w.text()).toContain('样本不足');expect(w.text()).toContain('不可计算')
 w.unmount()
})

it('切换学习视图时保留同一组统计和导航，无样本时只列出排除原因', async () => {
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
  const anchors=['.list-overview','.stats-grid','.analysis-tools','.study-body'].map(selector=>page.get(selector).element)
  for(const id of ['chapters','analysis','videos','analysis']){
    await page.get('[data-value="'+id+'"]').trigger('click')
    await flushPromises()
    for(const el of anchors)expect(page.element.contains(el)).toBe(true)
  }
  expect(page.findAll('.stat-card')).toHaveLength(5)
  expect(page.get('.sample-summary').text()).toContain('无考前视频任务')
  expect(page.find('.vs-pair').exists()).toBe(false)
  expect(page.findAll('.table-toolbar .el-select')).toHaveLength(2)
  const toggle=page.get('.show-filters')
  expect(toggle.attributes('aria-expanded')).toBe('false')
  await toggle.trigger('click')
  expect(toggle.attributes('aria-expanded')).toBe('true')
  expect(page.get('.record-filters').attributes('id')).toBe(toggle.attributes('aria-controls'))
  page.unmount()
})
