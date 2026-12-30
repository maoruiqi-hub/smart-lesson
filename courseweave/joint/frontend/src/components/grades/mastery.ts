import type { MasteryCell, MasteryLevel, MasteryMetric, MasteryRow } from '../../api/mastery'

export const levels:Record<MasteryLevel,{title:string;range:string;color:string;ink:string}> = {
  FLUENT:{title:'高分',range:'≥90%',color:'#14766c',ink:'#ffffff'},
  GOOD:{title:'良好',range:'80%–<90%',color:'#8cd3b9',ink:'#103e3c'},
  BASIC:{title:'及格',range:'60%–<80%',color:'#f4daa0',ink:'#543f16'},
  WEAK:{title:'低于及格线',range:'<60%',color:'#efac90',ink:'#6e2b1a'},
  NONE:{title:'暂无数据',range:'',color:'#e9eef1',ink:'#637581'},
}
export function percentage(v?:number|null) {
  return v == null ? '—' : v + '%'
}
export function examDate(date?:string) {
  return date ? date.slice(0,16).replace('T',' ') : '—'
}
export function masteryHelp(node:MasteryMetric,individual:boolean) {
  const s=node.stats
  return [node.name,node.chapter===node.name?'':node.chapter,levels[s.level].title+' '+percentage(s.average),
    individual ? s.questionCount+' 道题' : s.valid+'/'+s.total+' 人',
    s.small?'样本较少':s.valid?'样本充足':''].filter(Boolean).join(' · ')
}
export function matrixCells(rows:MasteryRow[],nodes:MasteryMetric[]) {
  return rows.flatMap((row,y)=>nodes.map((node,x)=>{
    const cell=row.cells[node.id]
    const style=levels[cell?.level??'NONE']
    return { value:[x,y,cell?.mastery??-1],itemStyle:{color:style.color},label:{color:style.ink} }
  }))
}
export function matrixHint(row:MasteryRow,node:MasteryMetric,cell?:MasteryCell) {
  return [row.student.name+'  '+row.student.number,node.name,
    ...(cell ? [percentage(cell.mastery)+'   '+levels[cell.level].title,
      '得分 '+cell.score+' / '+cell.full+'   共 '+cell.questionCount+' 题',
      '最近考核 '+examDate(cell.latest),cell.small?'样本较少':''] : ['暂无数据'])].filter(Boolean).join('\n')
}
