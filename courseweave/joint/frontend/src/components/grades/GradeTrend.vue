<script setup lang="ts">
import { ref, watch, onMounted, onBeforeUnmount, computed } from 'vue'
import * as echarts from 'echarts'
import type { Book } from '../../api/gradebook'
import { taskTitle } from '../../utils/taskTitle'

const props=defineProps<{rows:Book['trend']; individual?:boolean}>()
const chart=ref<HTMLElement>()
const hasData=computed(()=>props.rows.some(r=>r.average!=null || (props.individual&&r.score!=null)))
let instance:echarts.ECharts | undefined
let observer:ResizeObserver|undefined
function render() {
  if (!chart.value || !chart.value.clientWidth) return
  if (!hasData.value) { instance?.clear(); return }
  instance??=echarts.init(chart.value)
  const rows=props.rows.map(row=>({...row,taskTitle:taskTitle(row.taskTitle)}))
  const lines = props.individual ? [
    {name:'个人成绩',key:'score',color:'#067d70'},{name:'班级平均',key:'average',color:'#748ea7'},
  ] as const : [
    {name:'平均分（分）',key:'average',color:'#067d70'},{name:'及格率（%）',key:'passRate',color:'#4f7ea9'},
    {name:'优秀率（%）',key:'excellentRate',color:'#c6882a'},
  ] as const
  const crowded=rows.length>7
  instance.setOption({
    animation:false,
    tooltip:{trigger:'axis',renderMode:'richText',confine:true},
    legend:{right:0,top:6,textStyle:{color:'#50636d'},itemWidth:16,itemHeight:8,itemGap:16},
    grid:{top:53,left:38,right:37,bottom:crowded?78:57},
    xAxis:{type:'category',boundaryGap:true,
      data:rows.map(r=>(r.taskTitle.length>8 ? r.taskTitle.slice(0,7)+'…':r.taskTitle)+'\n'+(r.date?.slice(5,10) || '')),
      axisLabel:{hideOverlap:true,fontSize:11,color:'#58717a',lineHeight:16},axisTick:{show:false},axisLine:{lineStyle:{color:'#d5e1e1'}}},
    yAxis:{type:'value',max:100,min:0,interval:20,axisLabel:{color:'#58717a'},splitLine:{lineStyle:{color:'#e9efef'}}},
    dataZoom:crowded?[{type:'slider',height:16,bottom:4,startValue:rows.length-7,endValue:rows.length-1,showDetail:false,brushSelect:false}]:[],
    series:lines.map(line=>({
      name:line.name,type:'line',symbol:'circle',symbolSize:7,connectNulls:false,lineStyle:{width:2},itemStyle:{color:line.color},
      data:rows.map(r=>({name:r.taskTitle,value:r[line.key] ?? null})),
      tooltip:{valueFormatter:(v:unknown)=>v==null?'—':String(v)+(line.key.endsWith('Rate')?'%':' 分')},
    })),
  },true)
}
onMounted(()=>{
  if (chart.value) {
    observer=new ResizeObserver(()=>{if(instance) instance.resize();else render()})
    observer.observe(chart.value)
  }
  render()
})
onBeforeUnmount(()=>{observer?.disconnect();instance?.dispose()})
watch(()=>props.rows,render,{flush:'post'})
</script>
<template>
  <div v-show="hasData" ref="chart" class="trend"/>
  <div v-if="!hasData" class="trend"><p>暂无可比较的成绩数据</p></div>
</template>
<style scoped>
.trend{height:270px;width:100%;min-width:0}
.trend p{display:grid;place-content:center;color:#6b7b80;height:100%;margin:0;font-size:14px}
</style>
