import {it,expect} from 'vitest'
import {paths,type Mark} from '../src/components/teaching/checkEvidence'

it('separates equal marginal totals, pending work and skipped support',()=>{
  const mark=(correct:boolean):Mark=>({correct,value:1,confidence:'SURE',example:false})
  const yes=mark(true),no=mark(false)
  const groups=paths([[no,yes,yes],[no,no,yes],[yes,undefined,no],[no,yes,no],[yes,undefined,no],[],[no]]
    .map(([first,support,retest],studentId)=>({first,support,retest,studentId,name:''})))
  expect(Object.fromEntries(groups.map(([k,v])=>[k,v.map(l=>l.studentId)]))).toEqual({
    '错 → 对 → 对':[0],'错 → 错 → 对':[1],'对 → 跳过 → 错':[2,4],'错 → 对 → 错':[3],
    '未首答':[5],'错 → 待提示后作答 → 未复测':[6]
  })
})

import {contrast,focus} from '../src/components/teaching/checkEvidence'
it('distinguishes the same count and keeps unobserved steps unknown',()=>{
  const learners=['第 2 步起不符，零也计为正数','第 3 步起不符，非零都计数',undefined].map((evidence,studentId)=>{
    const attempt={value:3,correct:false,confidence:'SURE',example:false,evidence}
    return {name:'',studentId,first:attempt,retest:attempt}
  })
  expect(contrast(learners,'POSITIVE')[0]).toContain('非零都计数 1 人')
  const summary=focus({learners,enrolled:32,opened:'',first:{submitted:3,correct:0},retest:{submitted:3,correct:0},
    preview:{nodeId:1,node:'条件',title:'练习',stamp:'a',draft:{type:'POSITIVE'}}})
  expect(summary).toContain('第 2 步 1 人')
  expect(summary).toContain('1 人缺少过程记录')
})

import {followUp,recentEvidence,seenInputs,type CheckSummary} from '../src/components/teaching/checkEvidence'
it('keeps prior evidence and pairs only earlier retests with fresh independent first answers',()=>{
  const mark=(time:string,correct:boolean):Mark=>({time,correct,value:1,confidence:'SURE',example:false})
  const old:CheckSummary={opened:'01',enrolled:5,first:{submitted:4,correct:0},retest:{submitted:4,correct:1},
    preview:{nodeId:1,title:'A',node:'点',stamp:'old',draft:{type:'SUM',first:[1,2],retest:[3,4]}},
    learners:[1,2,3,4].map(studentId=>({studentId,name:'S',retest:mark(studentId===4?'05':'02',studentId===3)}))}
  const next={...old,opened:'03',retest:{submitted:0,correct:0},
    preview:{...old.preview,stamp:'next',draft:{type:'SUM',first:[4,7],retest:[5,6]}},
    learners:[5,4,3,2,1].map(studentId=>({studentId,name:'S',first:mark('06',studentId===1)}))}
  const rows=[next,old]
  expect(recentEvidence(rows).get(1)).toBe(old)
  expect(seenInputs(rows,'JOIN').size).toBe(0)
  expect(followUp(next,rows)).toMatchObject({count:3,missed:2,improved:1,still:'S #2',slipped:'S #3'})
  next.preview.nodeId=2
  expect(followUp(next,rows)).toBeUndefined()
  next.preview.nodeId=1
  next.preview.draft.first=[4,3]
  expect(followUp(next,rows)).toBeUndefined()
})

import {reviewChecks,confidenceGroups} from '../src/components/teaching/checkEvidence'
it('ranks by observed errors only and does not revive an older failure after a perfect retest',()=>{
  const report=(id:number,opened:string,submitted:number,correct:number)=>({
    preview:{nodeId:id},opened,retest:{submitted,correct}
  } as CheckSummary)
  const rows=[report(1,'1',4,0),report(1,'2',4,4),report(2,'3',0,0),report(3,'4',3,2),report(4,'2',5,2)]
  expect(reviewChecks(recentEvidence(rows)).map(r=>r.preview.nodeId)).toEqual([4,3])
})
it('uses the latest eligible round per learner, skipping absence and late answers',()=>{
  const mark=(time:string,correct:boolean)=>({time,correct,value:1,confidence:correct?'UNSURE':'SURE',example:false})
  const make=(opened:string,ids:number[]):CheckSummary=>({
    opened,enrolled:3,first:{submitted:ids.length,correct:0},retest:{submitted:ids.length,correct:0},
    preview:{nodeId:1,title:opened,node:'A',stamp:opened,draft:{type:'SUM',first:[+opened]}},
    learners:ids.map(studentId=>({studentId,name:'S',retest:mark(opened,false)}))
  })
  const a=make('01',[1,2,3]),b=make('02',[1,3]),c=make('03',[])
  b.learners[0]!.retest=mark('02',true)
  b.learners[1]!.retest=mark('05',true)
  c.learners=[1,2,3].map(studentId=>({studentId,name:'S',first:mark('04',studentId===2)}))
  expect(followUp(c,[a,b,c])).toMatchObject({count:3,missed:2,improved:1,late:1,still:'S #3',slipped:'S #1'})
  expect(confidenceGroups(c.learners).map(g=>g.people.length)).toEqual([2,1])
})

import {repeatedTrace,lessonChecks,stepDiagnostics} from '../src/components/teaching/checkEvidence'
it('aggregates first-divergence step diagnostics and links reteach lessons to before/after checks',()=>{
  const makeMark=(evidence:string):Mark=>({value:2,correct:false,confidence:'SURE',example:false,evidence})
  const report:CheckSummary={
    opened:'2026-12-20T10:00',enrolled:3,first:{submitted:3,correct:0},retest:{submitted:3,correct:0},
    preview:{nodeId:10,node:'复合键',title:'补讲 · 复合键',stamp:'after-1',draft:{type:'PAIR',lessonKey:'lesson-reteach'}},
    sourceCheck:'before-1',
    learners:[
      {studentId:1,name:'甲',retest:makeMark('第 2 步填了 1，预期 0，该步与「只按订单号匹配，忽略门店」一致，待追问')},
      {studentId:2,name:'乙',retest:makeMark('第 2 步填了 1，预期 0，该步与「只按订单号匹配，忽略门店」一致，待追问')},
      {studentId:3,name:'丙',retest:makeMark('第 4 步填了 5，预期 2，未命中预设误解，待追问')},
    ]
  }
  const diag=stepDiagnostics(report)
  expect(diag.stage).toBe('复测')
  expect(diag.lines).toEqual([
    '第 2 步 2 人（填了 1，预期 0 · 该步与「只按订单号匹配，忽略门店」一致）',
    '第 4 步 1 人（填了 5，预期 2 · 未命中预设误解）'
  ])
  expect(diag.lines.join('')).not.toMatch(/甲|乙|丙/)

  const before:CheckSummary={...report,opened:'2026-12-18T10:00',sourceCheck:undefined,
    preview:{...report.preview,title:'首轮 · 复合键',stamp:'before-1',draft:{type:'PAIR',lessonKey:'lesson-1'}}}
  expect(lessonChecks('lesson-reteach','before-1',[report,before])).toEqual({before,after:report})
  const other={...report,opened:'2026-12-21T10:00',preview:{...report.preview,stamp:'other',draft:{type:'PAIR',lessonKey:'lesson-B'}}}
  expect(lessonChecks('lesson-reteach','before-1',[report,before,other]).after).toBe(report)
  expect(lessonChecks('lesson-reteach','before-1',[before,other]).after).toBeUndefined()
  const mark={...makeMark('第 2 步起不符，轨迹符合「忽略门店」，请核对思路'),time:'2026-12-19T10:00'}
  before.learners=[{studentId:1,name:'甲',retest:mark}]
  report.learners[0].first={...mark,time:report.opened}
  expect(repeatedTrace(before,report)[0]).toContain('1 人')
  mark.time=report.opened
  expect(repeatedTrace(before,report)).toEqual([])
  expect(lessonChecks('lesson-upcoming','before-1',[before])).toEqual({before,after:undefined})
})
