import { afterEach, expect, it, vi } from 'vitest'
import { aiChatStream } from '../src/api/ai'
import { savedLearningRecommendation, generateStudentLearningRecommendation } from '../src/api/grades'
import { savedAiHomeworkGradingResult, aiGradeHomeworkSubmission } from '../src/api/tasks'
const api=vi.hoisted(()=>({get:vi.fn(),post:vi.fn()}))
vi.mock('../src/api/request',()=>({default:api}))
afterEach(()=>{vi.unstubAllGlobals();vi.clearAllMocks()})

function fixture(text:string){
  const bytes=new TextEncoder().encode(text)
  const body=new ReadableStream({
    start(controller){
      for (const byte of bytes) controller.enqueue(new Uint8Array([byte]))
      controller.close()
    }
  })
  const fetcher=vi.fn().mockResolvedValue({ok:true,headers:new Headers({'content-type':'text/event-stream'}),body})
  vi.stubGlobal('fetch',fetcher)
  return fetcher
}
it('joins split UTF-8 and preserves Python indentation with named Spring events',async()=>{
  fixture('event:message\r\ndata:例子\r\n\r\nevent:message\ndata:    print(1)\n\nevent:done\ndata:[DONE]\n\n')
  const chunks:string[]=[]
  await aiChatStream('问',s=>chunks.push(s))
  expect(chunks).toEqual(['例子','    print(1)'])
})
it.each(['event:error\ndata:暂不可用\n\n','event:message\ndata:截断\n\n'])('stops without a second billable request on %s',async data=>{
  const fetcher=fixture(data)
  await expect(aiChatStream('问',vi.fn())).rejects.toThrow()
  expect(fetcher).toHaveBeenCalledTimes(1)
  expect(api.post).not.toHaveBeenCalled()
})
it('passes abort signal and never retries on stop',async()=>{
  const ctrl=new AbortController()
  const fetcher=vi.fn().mockImplementation((_url,{signal})=>new Promise((_,reject)=>{
    signal.addEventListener('abort',()=>reject(new DOMException('cancel','AbortError')))
  }))
  vi.stubGlobal('fetch',fetcher)
  const work=aiChatStream('问',vi.fn(),undefined,ctrl.signal)
  ctrl.abort()
  await expect(work).rejects.toMatchObject({name:'AbortError'})
  expect(fetcher).toHaveBeenCalledTimes(1)
})
it('uses only GET for lookup and requires explicit regeneration',()=>{
  const scope={classId:5,studentId:11}
  savedLearningRecommendation(scope)
  savedAiHomeworkGradingResult(10)
  expect(api.post).not.toHaveBeenCalled()
  expect(api.get).toHaveBeenCalledWith('/api/grades/student-recommendations',expect.objectContaining({params:scope}))
  expect(api.get).toHaveBeenCalledWith('/api/submissions/10/ai-grade',expect.anything())
  generateStudentLearningRecommendation(scope,true)
  aiGradeHomeworkSubmission(10)
  expect(api.post).toHaveBeenCalledWith('/api/grades/student-recommendations',scope,expect.objectContaining({params:{regenerate:true}}))
  expect(api.post).toHaveBeenCalledWith('/api/submissions/10/ai-grade',{},expect.objectContaining({params:{regenerate:false}}))
})
