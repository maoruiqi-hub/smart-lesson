import request from './request'
import {storedToken} from '../stores/authStorage'
export type Range={start:number,end:number}
export type Assignment={id:number,title:string,threshold:number,start:string,deadline:string,monitored:boolean,status:string}
export type Marker=Range&{id:number,nodeId:number,name:string}
export type Asset={key:string,title:string,url:string,duration:number,revision:string,chapterId:number,chapter:string,nodes:{id:number,name:string}[],markers:Marker[],tasks:Assignment[]}
export type Progress={covered:number,content:number,repeated:number,seconds:number,percent:number|null,complete:boolean,sessions:number,reviews:number,first:number,last:number,farthest:number,watched:Range[],gaps:Range[],repeatedRanges:Range[]}
export type Bucket=Range&{expected:number,viewers:number,rate:number|null,covered:number,content:number,repeated:number,reviewers:number,average:number|null}
export type Video={asset:Asset,threshold:number,stats:{expected:number,started:number,completed:number,learning:number,untouched:number,completion:number|null,average:number|null,meanSeconds:number|null},mine:Progress|null,topics:{id:number,name:string,coverage:number|null,mastery:number|null,questions:number}[],latest:number}
export type Person={id:number,number:string,name:string}
export type Overview={classId:number,className:string,videos:Video[],chapters:{id:number,title:string,videos:number,assigned:number,completion:number|null,coverage:number|null,seconds:number,mastery:number|null}[],trend:{day:string,seconds:number,students:number,sessions:number,completed:number}[],exams:{id:number,title:string,start:string}[],people:number,active:number,assigned:number,meanCompletion:number|null,meanCoverage:number|null,meanSeconds:number|null,completed:number,legacyRows:number,outstanding:{person:Person,count:number,coverage:number,remaining:number,last:number,deadline:string|null}[]}
export type Detail={video:Video,timeline:Bucket[],rows:{person:Person,progress:Progress,cells:Bucket[]}[],total:number,position:number,history:(Range&{began:number,ended:number,session:string})[],step:number}
export type Point={person:Person,x:number,score:number,coverage:number,completion:number,seconds:number,repeated:number,reviews:number,questions:number}
export type Group={label:string,count:number,mean:number|null,median:number|null,passRate:number|null,seconds:number|null}
export type Result={exam:string,examId:number,metric:string,since:number,until:number,total:number,excluded:Record<string,number>,points:Point[],stats:{pearson:number|null,spearman:number|null,slope:number|null,intercept:number|null,meanX:number|null,meanY:number|null,medianCoverage:number|null,medianScore:number|null,message:string},groups:Group[],quadrants:Group[]}
export type Params={classId:number;asset?:string;taskId?:number;studentId?:number;since?:number;until?:number;nodeId?:number;chapterId?:number;keyword?:string;status?:string;step?:number;page?:number;pageSize?:number;left?:number;right?:number;examId?:number;metric?:string}
export type Batch={session:string;eventKey:string;began:number;ended:number;fromMs:number;toMs:number;speed:number;positionMs:number;close:boolean}
const path='/api/video-study'
async function query<T>(suffix:string,params:Params){
  return (await request.get<unknown,{data:T}>(path+suffix,{params})).data
}
export const overview=(params:Params)=>query<Overview>('',params)
export const detail=(params:Params)=>query<Detail>('/detail',params)
export const analysis=(params:Params)=>query<Result>('/analysis',params)
export async function marker(classId:number,body:Partial<Marker>&{asset:string,revision:string,remove?:boolean}){
  return (await request.put<unknown,{data:Marker[]}>(path+'/markers',body,{params:{classId}})).data
}
export async function begin(classId:number,asset:Asset,taskId?:number){
  return (await request.post<unknown,{data:{serverTime:number,session:string,progress:Progress,position:number}}>(path+'/sessions',
    {asset:asset.key,revision:asset.revision,taskId},{params:{classId}})).data
}
export function reporter(classId:number){
  const token=storedToken()
  return async(body:Batch)=>{
    const res=await fetch((import.meta.env.VITE_API_BASE_URL||'').replace(/\/$/,'')+path+'/events?classId='+classId,{
      method:'POST',keepalive:true,headers:{'Content-Type':'application/json',Authorization:'Bearer '+token},body:JSON.stringify(body)})
    const data=await res.json()
    if(!res.ok||data.code!==200)throw new Error(data.message||'保存失败')
    return data.data.progress as Progress
  }
}
export async function download(type:string,params:Params){
  const res=await request.get<Blob>(path+'/export',{params:{...params,type},responseType:'blob',timeout:90000})
  if(res.data.type.includes('json'))throw Error(JSON.parse(await res.data.text()).message)
  const a=document.createElement('a')
  a.href=URL.createObjectURL(res.data)
  a.download=decodeURIComponent(res.headers['content-disposition']?.split("''")[1]||'视频学习统计.xlsx')
  a.click()
  setTimeout(()=>URL.revokeObjectURL(a.href),30000)
}
export const clock=(s:number)=>[Math.floor(s/3600)||null,Math.floor(s/60)%60,Math.floor(s)%60].filter(x=>x!=null).map(t=>String(t).padStart(2,'0')).join(':')
export const pct=(n?:number|null)=>n==null?'—':Number(n.toFixed(2))+'%'
export const stamp=(n:number)=>n?new Date(n).toLocaleString('zh-CN',{hour12:false}):'—'
export const videoURL=(url:string)=>url?.startsWith('/uploads/')?(import.meta.env.VITE_API_BASE_URL||'').replace(/\/$/,'')+url:url
