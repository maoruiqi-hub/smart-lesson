import type { MasteryMetric } from '../../api/mastery'

// 单次失分与同题复用只提示复核，不计入跨次薄弱。
export function attention(n:MasteryMetric,individual=false){
  const s=n.stats
  if(!s.valid)return ''
  if(s.weak)return '建议补讲'
  if(individual)return ''
  if(n.distinctQuestions===1 && s.taskCount>1 && s.valid>=3 && s.valid*2>=s.total && (s.rate??100)<60)
    return '同题失分待复核'
  return n.singleTaskAlert?'单次失分':''
}
