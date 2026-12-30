import {clock,pct,type Bucket} from '../../api/videoStudy'
export const tiles={rate:'片段覆盖率',viewers:'观看人数',repeated:'重复观看',content:'累计时长'}
export function color(n:number|null,max:number,amber=false){
 if(n==null)return '#d1d7de'
 if(n<=0)return '#edf4f3'
 const ratio=Math.min(1,n/Math.max(1,max))
 return 'hsl('+(amber?30:172)+' '+(amber?52:63)+'% '+(88-62*ratio)+'%)'
}
export function hint(title:string,b:Bucket){
 return title+'　'+clock(b.start)+'–'+clock(b.end)+'　'+b.viewers+'/'+b.expected+' 人　覆盖 '+pct(b.rate)+'　重复 '+b.reviewers+' 人 · '+b.repeated+' 秒　平均覆盖 '+(b.average??'—')+' 秒　累计 '+b.content+' 秒'
}
