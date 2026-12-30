import request from './request'

export interface PublicationCheck {
  classId:number
  taskId:number
  taskTitle:string
  submitted:number
  expected:number
  graded:number
  pending:number
  missing:number
  publishable:number
  published:boolean
  problems:string[]
  missingStudents:Array<{ studentId:number; name:string; studentNo:string; assignedScore?:number }>
}
export interface ReviewRef {
  taskId:number
  studentId:number
}
export interface Change extends ReviewRef {
  questionId?:number
  version:number
  reason:string
  score:number
  comment?:string
}
export interface ReviewData extends ReviewRef {
  taskTitle:string
  score:number
  totalScore:number
  comment?:string
  version:number
  questions:Array<{ questionId:number; stem:string; score:number; maxScore:number; comment?:string; answer?:string }>
  history:Array<{ teacherId:number; reason:string; oldScore:number; newScore:number; changedAt:string; questionId?:number; comment?:string }>
}

export type MissingPolicy = 'ZERO'|'EXEMPT'
const publication='/api/teacher/grades/publication', review='/api/teacher/grades/review'
const config = { skipGlobalErrorMessage:true }
type Result<T> = { data:T }
export const preflight = async (taskIds:number[]) =>
  (await request.get<unknown,Result<PublicationCheck[]>>(publication,{...config,params:{taskIds:taskIds.join(',')}})).data
export const publish = async (taskIds:number[],missingPolicy?:MissingPolicy) =>
  (await request.post<unknown,Result<PublicationCheck[]>>(publication,{taskIds,missingPolicy:missingPolicy ?? null},config)).data
export const getReview = async (params:ReviewRef) =>
  (await request.get<unknown,Result<ReviewData>>(review,{...config,params})).data
export const correctGrade = async (change:Change) =>
  (await request.post<unknown,Result<ReviewData>>(review,change,config)).data
export const errorText = (error:unknown) => error instanceof Error && !/^Request failed with status code|^Network Error|^timeout of/i.test(error.message)
  ? error.message : '成绩服务暂时不可用，请稍后重试'
