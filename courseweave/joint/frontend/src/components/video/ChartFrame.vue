<script setup lang="ts">
import * as echarts from 'echarts'
import {ref,onMounted,onBeforeUnmount,watch} from 'vue'
const props=defineProps<{options:echarts.EChartsOption}>()
const emit=defineEmits<{pick:[index:number]}>()
const host=ref<HTMLDivElement>()
let chart:echarts.ECharts|undefined,observer:ResizeObserver|undefined
function draw(){
  if(!host.value?.clientWidth||!host.value.clientHeight)return
  if(!chart){
    chart=echarts.init(host.value)
    chart.on('click',e=>{if(e.componentType==='series')emit('pick',e.dataIndex)})
  }
  chart.setOption({animation:false,color:['#07887f','#6688a7','#bf8448','#91b2af'],...props.options},true)
  chart.resize()
}
watch(()=>props.options,draw,{flush:'post'})
onMounted(()=>{observer=new ResizeObserver(draw);observer.observe(host.value!);draw()})
onBeforeUnmount(()=>{observer?.disconnect();chart?.dispose();chart=undefined})
</script>
<template><div ref="host" class="video-chart"/></template>
<style scoped>.video-chart{width:100%;min-width:0;height:260px}</style>
