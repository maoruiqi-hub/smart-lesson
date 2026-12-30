import { expect, it } from 'vitest'
import { boundaryQuestions, prerequisiteRows } from '../src/components/teaching/lessonDecision'
import type { CheckSummary } from '../src/components/teaching/checkEvidence'

it('只核对已确认的直接先修，按本班证据和课次顺序排查，课堂与考试分列',()=>{
  const nodes=[1,2,3,4,5,6,7,8].map(id=>({id,nodeName:String(id),status:id===5?'DISABLED':'CONFIRMED'}))
  const edges=nodes.map(({id})=>({sourceNodeId:id,targetNodeId:id===3?2:1,relationType:id===4?'RELATED':id===6?'CONTAINS':'PREREQUISITE'}))
  const lessons=[{key:'past',lesson:{nodeId:2,end:'2026-10-20T08:00'}},{key:'later',lesson:{nodeId:7,end:'2026-10-20T09:00'}}]
  const metrics=[{id:8,stats:{rate:80,valid:20},sharedQuestions:1}]
  const checks=new Map([[8,{retest:{submitted:2,correct:1}} as CheckSummary]])
  const rows=prerequisiteRows(1,'2026-10-20T08:00',nodes as never,edges as never,lessons as never,metrics as never,checks)
  expect(rows.map(r=>r.id)).toEqual([8,7,2])
  expect(rows[0]).toMatchObject({exam:'考试得分率 80% · 20 人有效 · 多标签题',practice:'课堂复测 1 / 2 人答对',timing:'日程未单列'})
  expect(rows[1].timing).toBe('未排在本课之前')
  expect(rows[2].timing).toBe('已有较早课次')
})
it('同为 3 只根据完整且一致的复测轨迹追问，不从数字或残缺记录猜错因',()=>{
  const traces=[[1,1,2,3],[0,1,2,3],undefined,[1,1],[1,1,2,3],[1,2,2,3]]
  const report={preview:{draft:{type:'POSITIVE',retest:[0,-2,1,4]}},
    learners:traces.map((steps,i)=>({retest:{steps,value:i===4?2:3,correct:false}}))} as CheckSummary
  expect(boundaryQuestions(report)).toEqual([{count:1,ask:expect.stringContaining('代入 0')},{count:1,ask:expect.stringContaining('代入负数')}])
  report.preview.draft.type='SUM'
  expect(boundaryQuestions(report)).toEqual([])
})
