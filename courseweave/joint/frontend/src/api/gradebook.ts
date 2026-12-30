import request from './request'

export interface BookFilter {
  keyword?: string
  taskType?: string
  taskId?: number
  status?: 'PUBLISHED' | 'UNPUBLISHED' | 'PENDING' | 'READY' | 'MISSING' | 'ABSENT' | 'EXEMPT' | 'CORRECTED' | ''
  minScore?: number
  maxScore?: number
  studentId?: number
  page?: number
  pageSize?: number
  sort?: 'asc' | 'desc'
}
export interface Weight { label:string; value:number; taskCount?:number }
export interface ComponentScore extends Weight {
  score:number|null; totalScore:number; percent:number|null; contribution:number|null; completed:number
}
export interface ScoreStats {
  size:number; count:number; average:number|null; highest:number|null; lowest:number|null
  passRate:number|null; excellentRate:number|null; median:number|null; deviation:number|null
  pending:number; ready:number
  distribution:{label:string;min:number;max:number;count:number;rate:number|null}[]
}
export interface BookTask {
  taskId:number; taskTitle:string; taskType:string; component:string; totalScore:number
  published:boolean; startAt?:string; deadlineAt?:string; paperId?:number
  expected:number; submitted:number; pending:number; graded:number; released:number
  average:number|null; highest:number|null; lowest:number|null; passRate:number|null; excellentRate:number|null
}
export interface QuestionMark {
  questionId:number; questionType:string; stem:string; options:string[]
  answer:string; score:number|null; maxScore:number; comment?:string; correct?:boolean
  knowledgeNodeIds:number[]; knowledgeNodeNames:string[]
}
export interface GradeRecord {
  taskId:number; taskTitle:string; taskType:string; component:string; published:boolean; counted:boolean
  status:'UPCOMING'|'ONGOING'|'NOT_SUBMITTED'|'IN_PROGRESS'|'PENDING'|'READY'|'PUBLISHED'|'CORRECTED'|'ABSENT'|'MISSING'|'EXEMPT'|'UNKNOWN'
  score:number|null; totalScore:number; percent:number|null; sourceId?:number; gradeId?:number
  submittedAt?:string; gradedAt?:string; publishedAt?:string; correctedAt?:string
  comment?:string; text?:string; knowledgeNodeNames?:string[]; questions?:QuestionMark[]
}
export interface BookStudent {
  studentId:number; studentNo:string; name:string; stageScore:number|null; finalScore:number|null
  completedWeight:number; publishedCount:number; components:ComponentScore[]
  records?:GradeRecord[]; record?:GradeRecord
}
export interface Book {
  classId:number; className:string; semester:string; version:number; weights:Weight[]; defaults:Weight[]
  students:BookStudent[]; total:number; page:number; pageSize:number; stats:ScoreStats
  tasks:BookTask[]
  trend:{taskId:number; taskTitle:string; taskType:string; date:string; average:number|null; passRate:number|null; excellentRate:number|null; score:number|null}[]
}
const path='/api/gradebook'
export async function getBook(classId:number, filters:BookFilter={}):Promise<Book> {
  return (await request.get<any,{data:Book}>(path,{params:{...filters,classId}})).data
}
export async function getRecord(classId:number,taskId:number,studentId?:number):Promise<GradeRecord> {
  return (await request.get<any,{data:GradeRecord}>(path+'/record',{params:{classId,taskId,studentId}})).data
}
export async function saveWeights(classId:number,weights:Weight[],version:number):Promise<Book> {
  return (await request.put<any,{data:Book}>(path+'/weights',{weights,version},{params:{classId}})).data
}
export async function downloadBook(classId:number, filters:BookFilter={}) {
  const {data,headers} = await request.get<Blob>(path+'/export',{params:{...filters,classId},responseType:'blob'})
  if (data.type.includes('json')) throw new Error(JSON.parse(await data.text()).message || '导出失败')
  if (!data.size) throw new Error('未获取成绩文件')
  const name = /filename\*=UTF-8''([^;]+)/i.exec(headers['content-disposition'] || '')?.[1]
  const a=document.createElement('a')
  a.href=URL.createObjectURL(data)
  a.download=name ? decodeURIComponent(name) : '成绩表-'+classId+'.xlsx'
  a.click()
  setTimeout(()=>URL.revokeObjectURL(a.href),30000)
}
