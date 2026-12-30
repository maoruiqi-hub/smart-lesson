import request from './request'
export const assistant='/api/knowledge/v1/assistant'
export const studio='/api/teacher/teaching'
export interface Evidence {location:string;text:string}
export interface Match {id:number;name:string;evidence:Evidence;alternatives?:Evidence[]}
export interface Inspection {courseConfigured?:boolean;difyConfigured?:boolean;version:number;localModel:boolean;batches:{first:string;last:string;excerpt:string}[];matches:Match[]}
export interface Candidate {code:string;name:string;description:string;reuse?:number;evidence:Evidence;warning?:string}
export interface Link {from:string;to:string;type:string}
export interface Preview {ticket:string;preview:{method:string;nodes:Candidate[];edges:Link[];omitted:number}}
export interface Import {ticket?:string;mine?:boolean;shared?:boolean;filename:string;method:string;sources:{nodeId:number;name:string;source:Evidence}[]}
export async function get<T>(path:string){
  return (await request.get<unknown,{data:T}>(path)).data
}
export async function post<T>(path:string,body:unknown){
  return (await request.post<unknown,{data:T}>(path,body,{timeout:190000})).data
}
export function inspect(file:File){
  const data=new FormData()
  data.append('file',file)
  return post<Inspection>(studio+'/inspect',data)
}
export interface Lesson{sourceCheck?:string;title:string;classId:number;start:string;end:string;nodeId?:number;resourceId?:number;note:string;revision?:number}
export interface Row{key:string;lesson:Lesson}
