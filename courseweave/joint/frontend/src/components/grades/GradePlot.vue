<script setup lang="ts">
import {computed} from 'vue'
import type {EChartsOption} from 'echarts'
import ChartFrame from '../ChartFrame.vue'
import {axisTitle,weightColor} from './gradeCharts'

const props=defineProps<{
  items:{label:string;value:number|null;detail:string}[]
  mode:'submitted'|'average'|'student'|'component'
  title:string
}>()
const emit=defineEmits<{pick:[index:number]}>()
const hasData=computed(()=>props.items.some(p=>p.value!=null))
const options=computed<EChartsOption>(()=>{
  const submitted=props.mode==='submitted'
  const taskAxis=submitted || props.mode==='average'
  const unit=submitted?'%':' 分'
  const zoom=props.items.length>10
  const values=props.items.map(t=>t.value)
  return {
    grid:{top:27,bottom:(taskAxis||props.items.some(item=>item.label.length>6)?54:34)+(zoom?26:0),left:42,right:18},
    tooltip:{
      trigger:'axis',renderMode:'richText',confine:true,axisPointer:{type:submitted?'line':'shadow'},
      formatter:params=>{
        const param=Array.isArray(params)?params[0]:params
        const item=param && props.items[param.dataIndex]
        if(!item)return ''
        const title=item.label.match(/.{1,18}/gu)?.join('\n') || ''
        return [title, item.detail, props.title+'  '+(item.value==null?'—':item.value+unit)].join('\n')
      },
    },
    xAxis:{type:'category', data:props.items.map(t=>t.label),
      axisLabel:{interval:0,hideOverlap:true,margin:10,lineHeight:16,color:'#48646e',formatter:name=>axisTitle(name,taskAxis && props.items.length>4)},
      axisTick:{show:false},axisLine:{lineStyle:{color:'#d8e5e6'}},
    },
    yAxis:{type:'value',min:0,max:100,interval:25,axisLabel:{formatter:submitted?'{value}%':'{value}',color:'#58717a'},
      splitLine:{lineStyle:{color:'#e9efef'}}},
    dataZoom:zoom?[{type:'slider',startValue:0,endValue:9,showDetail:false,brushSelect:false,bottom:5,height:17}]:[],
    series:submitted ? [{
      name:props.title,type:'line',data:values,symbol:'circle',symbolSize:9,smooth:0.18,
      lineStyle:{width:2.5,color:'#4979b8'},itemStyle:{color:'#4979b8',borderColor:'#fff',borderWidth:1.5},
      areaStyle:{color:'rgba(73,121,184,0.11)'},
      label:{show:true,position:'top',color:'#365d98',fontWeight:600,formatter:'{c}%'},
      labelLayout:{hideOverlap:true},
    }] : [{
      name:props.title,type:'bar',barMaxWidth:42,barWidth:'48%',cursor:props.mode==='component'?'default':'pointer',
      data:values.map((value,i)=>({value,itemStyle:{color:props.mode==='component' ? weightColor(i) :
        props.mode==='average' ? '#d99a2b' : value!=null && value<60 ? '#c15a3c' : '#198578'}})),
      itemStyle:{borderRadius:[4,4,0,0]},label:{show:true,position:'top',fontWeight:600,color:'#2b4550'},
      labelLayout:{hideOverlap:true},
    }],
  }
})
</script>
<template>
  <ChartFrame v-if="hasData" :options="options" class="plot" role="img"
    :aria-label="title+'，'+items.map(p=>p.label+' '+(p.value ?? '暂无数据')).join('，')" @pick="emit('pick',$event)"/>
  <el-empty v-else :description="mode==='submitted'?'暂无应参加人数':'暂无有效成绩'" :image-size="76"/>
</template>
<style scoped>
.plot{height:var(--plot-height,266px)}
</style>
