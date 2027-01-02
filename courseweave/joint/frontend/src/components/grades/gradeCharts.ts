import type { BookTask, Weight } from '../../api/gradebook'

const colors = ['#198578', '#4979b8', '#b46a20', '#8466a7', '#bb5461', '#397f97', '#75833e', '#866059']
export const weightColor = (i:number) => colors[i % colors.length]!
export const scoreColors = ['#c15a3c', '#b57924', '#6978a6', '#407ab4', '#168271']

export function allocation(rows:Weight[]) {
  const parts = rows.map((row,i)=>({
    label:row.label.trim() || '新组成 '+(i+1), value:row.value ?? 0, color:weightColor(i),
  }))
  // A partially allocated budget should not render as a fully assigned pie.
  const remaining = 10000 - parts.reduce((sum,p)=>sum+Math.round(p.value*100),0)
  if (remaining>0) parts.push({label:'未分配',value:remaining/100,color:'#e0e9eb'})
  return parts
}

export function submissionRate(task: Pick<BookTask,'expected'|'submitted'>) {
  return task.expected>0 ? Math.round(task.submitted*10000/task.expected)/100 : null
}

// Tasks often share a course prefix. Keep the distinguishing suffix visible.
export function axisTitle(title:string, compact=false) {
  const chars=Array.from(title.trim().replace(/（([^（）]+)）$/, ' $1'))
  if(compact && chars.length>3) {
    const limit=/^[a-z0-9]{5,6}/i.test(title)?6:chars.length===4?2:3
    const head=chars.slice(0,limit).join('')
    const tail=chars.slice(limit).join('').trim()
    if(!tail)return head
    const end=tail.match(/[a-z0-9]{3,4}$/i)?.[0].length ?? 2
    return head+'\n'+(Array.from(tail).length>end+1?'…'+chars.slice(-end).join(''):tail)
  }
  if(chars.length<=6) return title
  const suffix=chars.length>12 ? '…'+chars.slice(-5).join('') : chars.slice(6).join('')
  return chars.slice(0,6).join('')+'\n'+suffix
}
