<script setup lang="ts">
import { computed } from 'vue'
import type { EChartsOption } from 'echarts'
import ChartFrame from '../ChartFrame.vue'
import { pct } from './gradeLabels'
import { weightColor } from './gradeCharts'

const props=defineProps<{
  items: {label:string; value:number; color?:string; detail?:string}[]
  title:string
  unit:'%'|'人'
  legend?:boolean
  compact?:boolean
  editable?:boolean
}>()
const emit=defineEmits<{pick:[index:number]}>()
const text=(n:number)=>props.unit==='%' ? pct(n) : n+' 人'
const chart=computed<EChartsOption>(()=>({
  tooltip:{trigger:'item',renderMode:'richText',confine:true,
    formatter:p=>{
      const item=Array.isArray(p)?p[0]:p
      if(!item)return ''
      const row=props.items[item.dataIndex]
      return row ? (row.label.match(/.{1,16}/gu)?.join('\n') || '')+'  '+text(row.value) : ''
    }},
  series:[{
    type:'pie', radius:props.compact?'68%':'91%', center:['50%','50%'], startAngle:90,
    cursor:props.editable?'pointer':'default',
    stillShowZeroSum:false, minShowLabelAngle:props.compact?4:32, avoidLabelOverlap:true,
    itemStyle:{borderWidth:3,borderColor:'#fff'},
    labelLine:{show:!!props.compact,length:9,length2:6},
    labelLayout:{hideOverlap:true},
    label:props.compact ? {
      show:true,position:'outside',color:'#435b61',fontSize:12,lineHeight:17,overflow:'truncate',
      formatter:({name,value})=>name+'\n'+text(Number(value)),
    } : {position:'inside',fontSize:props.legend?13:15,fontWeight:600,lineHeight:21,
      formatter:({name,value})=>(!props.legend && name.length<=5 ? name+'\n' : '')+text(Number(value))},
    emphasis:{scaleSize:4},
    data:props.items.map((part,i)=>({
      name:part.label,value:part.value,itemStyle:{color:part.color ?? weightColor(i)},
      label:props.compact?undefined:{color:part.color==='#e0e9eb'?'#455e67':'#fff'},
    })),
  }],
}))
</script>
<template>
  <div class="grade-pie" :class="{'with-legend':legend,compact}">
    <ChartFrame class="pie" :options="chart" role="img"
      :aria-label="title+'，'+items.map(p=>p.label+' '+text(p.value)).join('，')" @pick="emit('pick',$event)"/>
    <div v-if="legend" class="legend">
      <component v-for="(item,i) in items" :key="i" :is="editable?'button':'div'" class="item"
        :disabled="editable && !item.value" @click="editable && emit('pick',i)">
        <i :style="{background:item.color ?? weightColor(i)}"/>
        <span>{{item.label}}</span><small v-if="item.detail">{{item.detail}}</small><b>{{text(item.value)}}</b>
      </component>
    </div>
  </div>
</template>
<style scoped>
.grade-pie{width:100%;min-width:0}
.grade-pie .pie{height:var(--pie-height,342px)}
.compact .pie{height:var(--compact-pie-height,215px)}
.with-legend{display:grid;grid-template-columns:minmax(0,1.1fr) minmax(0,1fr);align-items:center;gap:14px;container-type:inline-size}
.with-legend .pie{height:var(--compact-pie-height,246px)}
.legend{min-width:0;max-height:var(--compact-pie-height,248px);overflow:auto;padding:3px}
.item{display:flex;align-items:center;gap:9px;background:none;border:0;width:100%;text-align:left;min-height:39px;color:#39525d;font-size:14px;padding:5px 6px;border-radius:5px;font-variant-numeric:tabular-nums}
.item i{width:10px;height:10px;border-radius:3px;flex:none}
.item span{overflow-wrap:anywhere;margin-right:auto}
.item b,.item small{white-space:nowrap}
.item small{font-size:13px;color:#536c77}
.item b{min-width:42px;text-align:right;font-weight:600;color:#193a40}
button.item:enabled:hover{background:#eff7f6}
button.item:disabled{cursor:default}
@container(min-width:350px) and (max-width:425px){
  .item{gap:5px;padding:3px;min-height:32px;font-size:13px}
  .item b{min-width:32px}
}
@container(max-width:349px){
  .with-legend .pie,.legend{grid-column:1/-1}
  .with-legend .pie{height:192px}
  .item{min-height:32px}
}
</style>
