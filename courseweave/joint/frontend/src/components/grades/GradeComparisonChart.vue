<script setup lang="ts">
import { computed } from 'vue'
import type { EChartsOption } from 'echarts'
import type { ScoreStats } from '../../api/gradebook'
import ChartFrame from '../ChartFrame.vue'
import { weightColor } from './gradeCharts'
import { fmt, pct } from './gradeLabels'

const props=defineProps<{
  classes:{id:number;label:string;stats:ScoreStats;mastery?:number|null}[]
  knowledge?:string
}>()
const metrics=computed(()=>props.knowledge ? ['平均分','及格率','优秀率','平均掌握度'] : ['平均分','及格率','优秀率'])
const groups=computed(()=>props.classes.map(({id,label,stats,mastery},i)=>{
  const values=[stats.average,stats.passRate,stats.excellentRate]
  if(props.knowledge) values.push(mastery ?? null)
  return {id,label,count:stats.count,color:weightColor(i),values,
    labels:values.map((v,j)=>j===0 ? fmt(v,' 分') : pct(v))}
}))
const hasData=computed(()=>groups.value.some(group=>group.values.some(v=>v!=null)))
const description=computed(()=>groups.value.map(group=>
  [group.label,...metrics.value.map((metric,i)=>metric+' '+group.labels[i])].join('，')
).join('。'))
const options=computed<EChartsOption>(()=>({
  grid:{left:40,right:16,top:30,bottom:36},
  xAxis:{type:'category',data:metrics.value,axisTick:{show:false},axisLine:{lineStyle:{color:'#d8e5e6'}},
    axisLabel:{interval:0,color:'#435b61',margin:12,fontSize:13}},
  yAxis:{type:'value',min:0,max:100,interval:20,axisLabel:{color:'#58717a'},splitLine:{lineStyle:{color:'#e9efef'}}},
  tooltip:{
    trigger:'axis',renderMode:'richText',confine:true,axisPointer:{type:'shadow'},
    formatter:params=>{
      const index=(Array.isArray(params)?params[0]:params)?.dataIndex
      if(index==null) return ''
      const title=index===3 ? props.knowledge+'平均掌握度' : metrics.value[index]
      return [title,...groups.value.map(group=>group.label+'   '+group.labels[index])].join('\n')
    },
  },
  series:groups.value.map(group=>({
    id:String(group.id),name:group.label,type:'bar' as const,data:group.values,
    barMaxWidth:54,barGap:'25%',barCategoryGap:'32%',cursor:'default',
    itemStyle:{color:group.color,borderRadius:[4,4,0,0]},
    label:{show:true,position:'top' as const,color:'#2b4550',fontWeight:600,
      formatter:({dataIndex}:{dataIndex:number})=>group.labels[dataIndex] ?? ''},
    labelLayout:{hideOverlap:true},
  })),
}))
</script>

<template>
  <div class="class-stats">
    <div class="class-legend">
      <span v-for="group in groups" :key="group.id">
        <i :style="{backgroundColor:group.color}" aria-hidden="true"/>
        {{group.label}} <small>有效成绩 {{group.count}} 人</small>
      </span>
    </div>
    <ChartFrame v-if="hasData" class="comparison-plot" :options="options" role="img" :aria-label="description"/>
    <el-empty v-else description="暂无可对比的成绩" :image-size="76"/>
  </div>
</template>

<style scoped>
.class-legend{display:flex;justify-content:center;flex-wrap:wrap;gap:8px 28px;padding:6px 0 4px}
.class-legend span{display:flex;align-items:center;gap:8px;color:#344f58;overflow-wrap:anywhere}
.class-legend i{flex:none;width:14px;height:10px;border-radius:2px}
.class-legend small{color:#58717a;font-size:13px;white-space:nowrap}
.comparison-plot{height:clamp(238px,30vh,322px)}
</style>
