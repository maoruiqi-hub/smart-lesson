import type { KnowledgeEdgeRecord, KnowledgeNodeRecord } from '../../api/knowledge'
import type { MasteryMetric } from '../../api/mastery'
import type { Row } from '../../api/teaching'
import type { CheckSummary } from './checkEvidence'
import { attention } from '../grades/attention'

export function prerequisiteRows(target:number, start:string, nodes:KnowledgeNodeRecord[],
  edges:KnowledgeEdgeRecord[], lessons:Row[], metrics:MasteryMetric[] | undefined,
  checks:Map<number,CheckSummary>, omitKey=''){
  const ids=new Set(edges.filter(e=>e.relationType==='PREREQUISITE' && e.targetNodeId===target)
    .map(e=>e.sourceNodeId))
  return nodes.filter(n=>ids.has(n.id) && n.id!==target && n.status==='CONFIRMED').map(n=>{
    const metric=metrics?.find(m=>m.id===n.id)
    const flag=metric?attention(metric):''
    const exam=!metrics?'考试数据未就绪':!metric?.stats.valid?'暂无考试依据':
      '考试得分率 '+(metric.stats.rate==null?'—':Number(metric.stats.rate.toFixed(1))+'%')+' · '+metric.stats.valid+' 人有效'+
      (flag?' · '+flag:metric.stats.small?' · 样本较少':'')+(metric.sharedQuestions?' · 多标签题':'')
    const retest=checks.get(n.id)?.retest
    const practice=retest?.submitted?'课堂复测 '+retest.correct+' / '+retest.submitted+' 人答对':''
    const slots=lessons.filter(r=>r.key!==omitKey && r.lesson.nodeId===n.id)
    const late=!!start && !!slots.length && !slots.some(r=>r.lesson.end<=start)
    const timing=!start?'':!slots.length?'日程未单列':late?'未排在本课之前':'已有较早课次'
    const missed=!!retest?.submitted && retest.correct<retest.submitted
    const priority=flag||missed?0:late?1:!metric?.stats.valid&&!retest?.submitted?2:3
    return {id:n.id,name:n.nodeName,exam,practice,timing,priority}
  }).sort((a,b)=>a.priority-b.priority)
}

// Group by observable traces. A wrong final number alone cannot select a cause.
export function boundaryQuestions(report?:CheckSummary){
  if(report?.preview.draft.type!=='POSITIVE')return []
  const values=report.preview.draft.retest
  if(!values || !values.includes(0) || !values.some(x=>x<0))return []
  const patterns=[
    {test:(n:number)=>n>=0, ask:'单独代入 0，比较 > 0 和 >= 0。'},
    {test:(n:number)=>n!==0, ask:'单独代入负数，比较 > 0 和 != 0。'},
  ]
  return patterns.flatMap(({test,ask})=>{
    let count=0
    const expected=values.map(n=>test(n)?++count:count)
    const people=report.learners.filter(({retest:m})=>m && !m.correct && m.value===count && m.steps?.length===values.length &&
      m.steps.every((v,i)=>v===expected[i]))
    return people.length?[{ask,count:people.length}]:[]
  })
}
