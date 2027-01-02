import request from './request'
import type { KnowledgeEdgeRecord } from './knowledge'

export type MasteryLevel = 'FLUENT' | 'GOOD' | 'BASIC' | 'WEAK' | 'NONE'
export interface MasteryScope { classId:number; taskId?:number; studentId?:number }
export interface MasteryStudent { id:number; name:string; number:string }
export interface MasteryStats {
  valid:number; total:number; noData:number; questionCount:number; taskCount:number
  coverage:number|null; average:number|null; rate:number|null; score:number; full:number
  fluent:number; good:number; basic:number; weakCount:number; small:boolean; weak:boolean; level:MasteryLevel
}
export interface MasteryMetric {
  singleTaskAlert?:boolean; distinctQuestions?:number; sharedQuestions?:number; sameEvidence?:string[]
  id:number; name:string; chapterId:number; chapter:string; code?:string; linked:number; stats:MasteryStats; advice:string
}
export interface MasteryDashboard {
  classId:number; className:string; courseId:number; individual:boolean; students:MasteryStudent[]
  tasks:{id:number;title:string}[]; chapters:MasteryMetric[]; nodes:MasteryMetric[]
  edges:KnowledgeEdgeRecord[]; omitted:number; unlinked:number
}
export interface MasteryCell {
  score:number; full:number; mastery:number; level:MasteryLevel; questionCount:number; taskCount:number
  latest?:string; small:boolean
}
export interface MasteryRow { student:MasteryStudent; cells:Record<number,MasteryCell|undefined> }
export interface MasteryMatrix { page:number; pageSize:number; total:number; nodeIds:number[]; rows:MasteryRow[] }
export interface MatrixFilter extends MasteryScope { chapterId?:number; keyword?:string; page?:number; pageSize?:number }
interface Evidence {
  taskId:number; task:string; questionId:number; stem:string
}
interface QuestionFields {
  questionType?:string; difficulty?:string; optionsJson?:string; questionScore?:number
  answerJson?:string; analysis?:string
}
export interface MasteryQuestion extends Evidence, QuestionFields { stats:MasteryStats }
export interface MasteryBankQuestion extends QuestionFields { id:number; name:string }
export interface MasteryAnswer extends Evidence {
  attemptId:number; optionsJson?:string; answer?:string; comment?:string; score:number; full:number; time:string
  evidence:'GRADED_RESULT'|'PUBLICATION'
}
export interface MasteryDetail {
  node:MasteryMetric; description?:string; relatedQuestions:MasteryBankQuestion[]
  resources:{id:number;title:string;url?:string;type:string}[]
  students:MasteryRow[]; questions:MasteryQuestion[]; answers:MasteryAnswer[]
}
export const getMastery = (params:MasteryScope) =>
  request.get<unknown,{data:MasteryDashboard}>('/api/mastery',{params,skipGlobalErrorMessage:true})
export const getMasteryMatrix = (params:MatrixFilter) =>
  request.get<unknown,{data:MasteryMatrix}>('/api/mastery/heatmap',{params,skipGlobalErrorMessage:true})
export const getMasteryDetail = (nodeId:number,params:MasteryScope) =>
  request.get<unknown,{data:MasteryDetail}>(`/api/mastery/nodes/${nodeId}`,{params,skipGlobalErrorMessage:true})

export async function exportMastery(params:MatrixFilter & {type:'chapters'|'nodes';nodeIds?:string},className:string) {
  const response = await request.get<Blob>('/api/mastery/export',{params,responseType:'blob'})
  if (!response.data.type.includes('spreadsheetml')) {
    const payload = await response.data.text()
    let message = ''
    try { message = JSON.parse(payload)?.message } catch { /* The proxy can return text. */ }
    throw new Error(message || '导出未完成，请检查筛选条件后重试。')
  }
  const link = document.createElement('a')
  link.href = URL.createObjectURL(response.data)
  const task = params.taskId ? '-考试' + params.taskId : ''
  link.download = className+'-'+params.classId+task+(params.type==='chapters'?'-章节得分率':'-知识点得分率')+'.xlsx'
  link.click()
  window.setTimeout(()=>URL.revokeObjectURL(link.href),1000)
}
