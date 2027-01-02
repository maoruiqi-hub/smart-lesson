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
}
watch(()=>props.options,draw,{flush:'post'})
onMounted(()=>{
  if (typeof ResizeObserver !== 'undefined') {
    observer=new ResizeObserver(()=>{
      if (!host.value?.clientWidth || !host.value.clientHeight) return
      if (chart) chart.resize()
      else draw()
    })
    observer.observe(host.value!)
  }
  draw()
})
onBeforeUnmount(()=>{observer?.disconnect();chart?.dispose();chart=undefined})
</script>
<template><div ref="host" class="chart-frame"/></template>
<style scoped>.chart-frame{width:100%;min-width:0;height:260px}</style>
