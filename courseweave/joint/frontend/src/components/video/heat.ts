import {color as chartColor} from 'echarts'
import {clock,pct,type Bucket} from '../../api/videoStudy'
export const tiles={rate:'片段覆盖率',viewers:'观看人数',repeated:'重复观看',content:'累计时长'}
export const heatPalette=['#ffffcc','#ffeda0','#fed976','#feb24c','#fd8d3c','#f03b20','#bd0026']
export const noHeatData='#d1d7de'
export function color(n:number|null,max:number){
 if(n==null)return noHeatData
 const ratio=max>0 ? Math.min(1,Math.max(0,n/max)) : 0
 return chartColor.lerp(ratio,heatPalette)
}
export function hint(title:string,b:Bucket){
 return title+'　'+clock(b.start)+'–'+clock(b.end)+'　'+b.viewers+'/'+b.expected+' 人　覆盖 '+pct(b.rate)+'　重复观看 '+b.reviewers+' 人，共 '+b.repeated+' 秒　平均覆盖 '+(b.average??'—')+' 秒　累计 '+b.content+' 秒'
}
