import request from './request'
export const axes = {R:'内容相关性',L:'逻辑结构',K:'知识点覆盖度',I:'创新性'}
export type Axis = keyof typeof axes
export const codes = Object.keys(axes) as Axis[]
export type Scale = Record<Axis,number>
export interface Rubric {
  enabled:boolean; template:string; weights:Scale; version:number; knowledgeNodeIds:number[]
  requirements:string; reference:string; deductions:string; points:Record<number,{name:string;maxScore:number}[]>
}
export function defaults():Rubric {
  return {enabled:true,template:'普通实验报告',weights:{R:30,L:25,K:30,I:15},version:0,
    knowledgeNodeIds:[],requirements:'',reference:'',deductions:'',points:{}}
}
export interface PointResult {name:string;score:number;maxScore:number;reason:string;issue:string;evidence:string}
export interface ExamAdvice {questionId:number;score:number;comment:string;analysis:string;basis:string;gradingPoints:PointResult[];missingPoints:string[];improvements:string[];reviewFlags:string[]}
export interface Dimension {dimensionCode:Axis;dimensionName:string;score:number;weight:number;contribution:number;reason:string;issues:string;strengths:string;improvement:string;location:string;evidence:string}
export interface Advice {
  suggestionId:number;score:number;dimensions:Dimension[];knowledgePoints:{knowledgeNodeId:number;knowledgeNodeName:string;correctness:string;suggestion:string;evidence:string;location:string}[]
  overallComment:string;strengths:string[];issues:string[];improvements:string[];reviewFlags:string[];questions?:ExamAdvice[];reweighted:boolean
}
export interface Review {score?:number;comment?:string;adjustment?:string;share:boolean;dimensions?:Partial<Scale>;suggestionId?:number}
export interface ReviewRound {
  suggestionId:number; teacherNote:string; teacherReply:string; score:number; overallComment:string
}
export interface Event {id:number;time:string;teacherId:number;current:boolean;state:string}
export interface PendingReview {revision:string; form:Review; dims:Partial<Scale>}
export interface Desk {
  aiConfigured?:boolean
  revision:string;scope:string;state:string;rubric:Rubric;blocks:{text:string;location:string}[];warning:string
  suggestion:Partial<Advice>;draft?:Review;confirmed?:Review;history:Event[];rounds?:ReviewRound[]
}
export const states:Record<string,string>={PENDING:'待批改',GENERATING:'生成中',PARSING:'解析中',SUGGESTED:'待复核',CONFIRMED:'已确认',DRAFT:'已暂存',STALE:'建议已失效',REJECTED:'已拒绝',FAILED:'评估失败',PUBLISHED:'已发布',INVALID:'解析异常',REUSED:'已复用',CANCELLED:'已取消',QUEUED:'排队中',RUNNING:'处理中',DONE:'已结束',LOCAL:'空答本地评分',DISABLED:'已关闭',INTERRUPTED:'已中断'}
export const path=(tid:number,id?:number)=>'/api/grading/tasks/'+tid+(id?'/items/'+id:'')
const config={skipGlobalErrorMessage:true}
export async function read<T>(url:string){return (await request.get<unknown,{data:T}>(url,config)).data}
export async function send<T=void>(url:string,data:unknown={}){return (await request.post<unknown,{data:T}>(url,data,{...config,timeout:195000})).data}
export const saveRubric=(tid:number,r:Rubric)=>request.put<unknown,{data:Rubric}>(path(tid)+'/rubric',r,config)
export const problem=(e:unknown)=>e instanceof Error?e.message:'操作未完成，请刷新后核对'
export function weighted(d:Partial<Scale>,weights:Scale,max:number){
  if(!codes.every(k=>typeof d[k]==='number' && Number.isFinite(d[k])))return undefined
  return Math.round(codes.reduce((total,k)=>total+Math.round(d[k]!*100)*weights[k],0)*Math.round(max*100)/1000000)/100
}
