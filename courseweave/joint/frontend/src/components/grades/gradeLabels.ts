import type { GradeRecord, BookFilter, Weight } from '../../api/gradebook'

export const taskTypes:Record<string,string> = {
  HOMEWORK:'作业',EXAM:'考试',QUIZ:'测验',VIDEO:'视频',READING:'阅读',CHECKIN:'签到',REPORT:'报告',
}
export const states:Record<GradeRecord['status'],string> = {
  UPCOMING:'尚未开始',ONGOING:'进行中',NOT_SUBMITTED:'未提交',IN_PROGRESS:'作答中',
  PENDING:'待批改',READY:'待发布',PUBLISHED:'已发布',CORRECTED:'已更正',
  ABSENT:'缺考',MISSING:'缺交',EXEMPT:'免计入',UNKNOWN:'待核实',
}
export function gradeTagType(status: GradeRecord['status']) {
  switch (status) {
    case 'PUBLISHED': case 'CORRECTED': return 'success'
    case 'ABSENT': case 'MISSING': return 'danger'
    case 'PENDING': case 'READY': return 'warning'
    case 'ONGOING': case 'IN_PROGRESS': return 'primary'
    default: return 'info'
  }
}
export const statusChoices: {value:BookFilter['status'];label:string}[]=[
  {value:'UNPUBLISHED',label:'未发布'},{value:'PUBLISHED',label:'已发布'},
  ...(['PENDING','READY','ABSENT','MISSING','EXEMPT','CORRECTED'] as const).map(value=>({value,label:states[value]})),
]
export const fmt = (value?:number|null,unit='') => value == null ? '—' : String(value)+unit
export const pct = (value?:number|null) => fmt(value,'%')
export const dateTime = (date?:string) => date?.slice(0,16).replace('T',' ') || '—'
export const validRange = (min?:number,max?:number) =>
  (min==null||min>=0&&min<=100) && (max==null||max>=0&&max<=100) && (min==null||max==null||min<=max)

export function checkWeights(weights:Weight[]) {
  const names = new Set<string>()
  let total=0
  for (const {label,value} of weights) {
    const name=label.trim()
    if (!name || names.has(name)) return {error:'组成名称不能为空或重复。',total:null}
    names.add(name)
    if (value==null || value<0 || value>100 || !/^\d+(\.\d{1,2})?$/.test(String(value)))
      return {error:'权重应在 0 到 100 之间，最多两位小数。',total:null}
    total+=Math.round(value*100)
  }
  const error=total===10000 ? '' : '权重合计'+ (total<10000?'还差 ':'超出 ')+Math.abs(10000-total)/100+'%。'
  return {error,total:total/100}
}
