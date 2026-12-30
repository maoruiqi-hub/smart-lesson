export interface Mark {
  time?:string; value:number; correct:boolean; confidence:string; example:boolean
  steps?:number[]; outputRows?:number[]; evidence?:string
}
export interface Learner {
  studentId:number; name:string; first?:Mark; support?:Mark; retest?:Mark
}
export interface CheckSummary {
  preview:{nodeId:number;node:string;title:string;stamp:string;draft:{type:string;lessonKey?:string;first?:number[];retest?:number[]}}
  plannedStart?:string; sourceCheck?:string; opened:string; enrolled:number; first:{submitted:number;correct:number}; retest:{submitted:number;correct:number}
  learners:Learner[]
}
export function timing(r:CheckSummary){
  if(r.plannedStart && r.opened<r.plannedStart)
    return '开放时'+(r.sourceCheck?'补讲':'')+'课次尚未开始（计划 '+r.plannedStart.slice(0,16).replace('T',' ')+'），本次首答不能当作课后验证。'
  return r.sourceCheck?'关联补讲日程，是否实际授课需另行核对。':''
}
export function paths(learners:Learner[]){
  const groups=new Map<string,Learner[]>()
  const result=(m:Mark)=>m.correct?'对':'错'
  for(const l of learners){
    const key=!l.first?'未首答':[
      result(l.first),
      l.support?result(l.support):l.first.correct&&(l.retest||(!l.first.example&&l.first.confidence==='SURE'))?'跳过':'待提示后作答',
      l.retest?result(l.retest):'未复测'
    ].join(' → ')
    if(!groups.has(key))groups.set(key,[])
    groups.get(key)!.push(l)
  }
  return [...groups].sort(([a],[b])=>Number(b.endsWith('→ 错'))-Number(a.endsWith('→ 错')))
}
export function describe(m?:Mark){
  if(!m)return '—'
  return [m.correct?'对':'错',m.value,m.outputRows?'['+m.outputRows.join(', ')+'] '+m.evidence:m.steps?'['+m.steps.join(', ')+'] '+m.evidence:'仅数值',
    m.confidence==='SURE'?'有把握':'不确定',m.example?'想看例子':''].filter(v=>v!=='').join(' · ')
}
export function contrast(learners:Learner[],type:string){
  const groups=new Map<number,Map<string,number>>()
  for(const {first} of learners){
    if(!first||first.correct||!first.evidence)continue
    const counts=groups.get(first.value)??new Map<string,number>()
    counts.set(first.evidence,(counts.get(first.evidence)??0)+1)
    groups.set(first.value,counts)
  }
  return [...groups].filter(([,counts])=>counts.size>1).map(([total,counts])=>
    '首答同填 '+total+(type==='JOIN'?' 行 · ':' · ')+[...counts].map(([reason,n])=>reason+' '+n+' 人').join('，'))
}
export function focus(r:CheckSummary){
  const marks=r.learners.map(l=>l.retest).filter(m=>m&&!m.correct)
  if(!marks.length)return r.retest.submitted?'换一组数据，请学生解释判断依据。':'先收集独立复测。'
  if(r.preview.draft.type!=='JOIN'){
    const points=marks.map(m=>m?.evidence?.match(/^第 (\d+) 步/)?.[1]).filter(Boolean)
    const groups=[...new Set(points)].sort((a,b)=>Number(a)-Number(b)).map(i=>'第 '+i+' 步 '+points.filter(p=>p===i).length+' 人')
    const prompt={PAIR:'把两家店相同单号并排，再逐笔核对退款，不能按订单去重。',LIST:'对照 pop() 与 pop(0)，记录移除后新的末项。',DICT:'隔一个不同的键再访问原键，核对旧值是否保留。',SUM:'对比 s += n 和 s = n，核对上一轮结果能否保留。',UNIQUE:'在两个相同元素之间插入新值，核对集合大小。',POSITIVE:'分别代入 0 和负数，比较 > 0、>= 0 与 != 0。'}
    return (groups.length?'复测首次不符 · '+groups.join('，')+'。':'')+
      (points.length<marks.length?'另有 '+(marks.length-points.length)+' 人缺少过程记录。':'')+
      (prompt[r.preview.draft.type as keyof typeof prompt]??'请学生解释每一步。')
  }
  const missing=marks.filter(m=>m?.evidence?.includes('漏留')).length
  const repeats=marks.filter(m=>m?.evidence?.includes('漏展开')).length
  const pending=marks.filter(m=>!m?.evidence?.includes('漏')).length
  return '复测错误 '+marks.length+' 人中，漏留 '+missing+' 人，漏展开 '+repeats+' 人（可重叠），另有 '+pending+' 人待核对。'+
    (missing?'用零次匹配演示空值占位。':'')+(repeats?'用一对多逐行展开。':'')+
    '请对照逐行结果追问，单凭合计无法判断原因。'
}

// A new activity with no retests must not displace the last observed retest.
export function recentEvidence(rows:CheckSummary[]){
  const found=new Map<number,CheckSummary>()
  for(const row of [...rows].sort((a,b)=>b.opened.localeCompare(a.opened))){
    const old=found.get(row.preview.nodeId)
    if(!old || (!old.retest.submitted && row.retest.submitted))found.set(row.preview.nodeId,row)
  }
  return found
}

export function inputKey(values:number[]){return [...values].sort((a,b)=>a-b).join(',')}
export function seenInputs(rows:CheckSummary[],type:string){
  const used=new Set<string>()
  for(const row of rows){
    const d=row.preview.draft
    if(d.type!==type)continue
    for(const inputs of [d.first,d.retest])if(inputs)used.add(inputKey(inputs))
  }
  return used
}

// Compare only the same learners on fresh inputs, before any hint on the new activity.
export function followUp(row:CheckSummary,rows:CheckSummary[]){
  const {nodeId,draft}=row.preview
  if(!draft.first)return
  const earlier=rows.filter(r=>r.opened<row.opened && r.preview.draft.type===draft.type)
  if(seenInputs(earlier,draft.type).has(inputKey(draft.first)))return
  const prior=earlier.filter(r=>r.preview.nodeId===nodeId && r.retest.submitted)
    .sort((a,b)=>b.opened.localeCompare(a.opened))
  const previous=new Map<number,Mark>()
  const sources=new Set<CheckSummary>()
  const late=new Set<number>()
  const answers=new Map(row.learners.filter(l=>l.first?.time).map(l=>[l.studentId,l.first!.time!]))
  for(const report of prior){
    for(const {studentId,retest} of report.learners){
      const first=answers.get(studentId)
      if(!first||!retest?.time)continue
      if(retest.time>=row.opened){late.add(studentId);continue}
      if(retest.time>=first||previous.has(studentId))continue
      previous.set(studentId,retest)
      sources.add(report)
    }
  }
  const paired=row.learners.filter(l=>previous.has(l.studentId))
  if(!paired.length&&!late.size)return
  const missed=paired.filter(l=>!previous.get(l.studentId)?.correct)
  const improved=missed.filter(l=>l.first?.correct)
  const names=(people:Learner[])=>people.map(l=>l.name+' #'+l.studentId).join('、')
  const baseline=sources.size?'按人回溯最近有效复测 · '+[...sources].map(r=>r.preview.title+' '+r.opened.slice(0,16).replace('T',' ')).join('、'):'没有可对照的旧复测'
  return {baseline,late:late.size,count:paired.length,missed:missed.length,improved:improved.length,
    improvedNames:names(improved),
    still:names(missed.filter(l=>!l.first?.correct)),
    slipped:names(paired.filter(l=>previous.get(l.studentId)?.correct&&!l.first?.correct))}
}

export function reviewChecks(latest:Map<number,CheckSummary>){
  const errors=(r:CheckSummary)=>r.retest.submitted-r.retest.correct
  return [...latest.values()].filter(r=>errors(r)>0)
    .sort((a,b)=>errors(b)-errors(a)||b.opened.localeCompare(a.opened))
}

export function confidenceGroups(learners:Learner[]){
  return [
    {label:'首答有把握但答错',people:learners.filter(l=>l.first?.confidence==='SURE'&&!l.first.correct)},
    {label:'首答不确定但答对',people:learners.filter(l=>l.first?.confidence==='UNSURE'&&l.first.correct)},
  ].filter(g=>g.people.length)
}

// Aggregate first-divergence step diagnostics for teacher review guidance without exposing learner identities.
export function stepDiagnostics(r:CheckSummary){
  const stage=r.retest.submitted?'复测':'首答'
  if(r.preview.draft.type==='JOIN')return {stage,lines:[] as string[]}
  const marks=r.learners.map(l=>r.retest.submitted?l.retest:l.first).filter((m):m is Mark=>!!m&&!m.correct&&!!m.evidence)
  const grouped=new Map<string,{step:number;count:number;detail:string}>()
  for(const m of marks){
    const ev=m.evidence!
    const stepMatch=ev.match(/^第 (\d+) 步/)
    if(!stepMatch)continue
    const step=Number(stepMatch[1])
    const valMatch=ev.match(/填了 (-?\d+)，预期 (-?\d+)/)
    const reasons=[...ev.matchAll(/「([^」]+)」/g)].map(x=>x[1])
    const parts:string[]=[]
    if(valMatch)parts.push('填了 '+valMatch[1]+'，预期 '+valMatch[2])
    if(reasons.length)parts.push((ev.includes('全轨迹')||ev.includes('轨迹符合')?'轨迹符合「':'该步与「')+reasons.join('」或「')+(ev.includes('该步与')?'」一致':'」'))
    else if(ev.includes('未命中预设误解'))parts.push('未命中预设误解')
    else {
      const tail=ev.replace(/^第 \d+ 步起不符，?/,'').trim()
      if(tail&&!valMatch)parts.push(tail)
    }
    if(reasons.length>1)parts.push('仅凭该步无法区分错因')
    if(!parts.length)continue
    const detail=parts.join(' · ')
    const key=step+'|'+detail
    const cur=grouped.get(key)
    if(cur)cur.count++
    else grouped.set(key,{step,count:1,detail})
  }
  const lines=[...grouped.values()]
    .sort((a,b)=>a.step-b.step||b.count-a.count)
    .map(g=>'第 '+g.step+' 步 '+g.count+' 人（'+g.detail+'）')
  return {stage,lines}
}

export function lessonChecks(lessonKey:string,sourceCheck:string|undefined,rows:CheckSummary[]){
  const before=sourceCheck?rows.find(c=>c.preview.stamp===sourceCheck):undefined
  const after=rows.filter(c=>c.preview.draft.lessonKey===lessonKey && c.preview.stamp!==sourceCheck && (!sourceCheck || c.sourceCheck===sourceCheck))
    .sort((a,b)=>b.opened.localeCompare(a.opened))[0]
  return {before,after}
}

// Count repeat signatures only for matched learners and complete trajectories.
export function repeatedTrace(before:CheckSummary|undefined,after:CheckSummary){
  if(!before || before.preview.nodeId!==after.preview.nodeId || before.preview.draft.type!==after.preview.draft.type)return []
  function signature(mark?:Mark){
    if(!mark || mark.correct)return
    return mark.evidence?.match(/轨迹符合「([^」]+)」，/)?.[1]
  }
  const prior=new Map(before.learners.map(l=>[l.studentId,l.retest]))
  const counts=new Map<string,number>()
  for(const l of after.learners){
    const prev=prior.get(l.studentId)
    const reason=signature(prev)
    if(reason && prev?.time && prev.time<after.opened && reason===signature(l.first))
      counts.set(reason,(counts.get(reason)??0)+1)
  }
  return [...counts].map(([reason,count])=>count+' 人两次作答均符合「'+reason+'」的轨迹。可追问：换一组输入，哪一步会改变，为什么？')
}
