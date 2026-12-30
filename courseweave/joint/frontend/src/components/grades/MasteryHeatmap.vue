<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import type { MasteryMatrix, MasteryMetric } from '../../api/mastery'
import { matrixCells, matrixHint } from './mastery'

const props = defineProps<{ matrix: MasteryMatrix; nodes: MasteryMetric[] }>()
const emit = defineEmits<{ open:[node:number, student:number]; page:[page:number] }>()
const chart = ref<HTMLElement>()
// Keep the visible knowledge columns when paging through the rest of the class.
const offset = defineModel<number>('offset',{default:0})
const length = ref(10)
function axisName(name:string){
  // 一个汉字约占两个拉丁字符的位置，完整保留标识符。
  const width=(s:string)=>s.replace(/[^\x00-\xff]/g,'xx').length
  const lines=['']
  for(const word of name.match(/[a-zA-Z0-9_]+|./gu)??[]){
    const i=lines.length-1
    if(lines[i] && width(lines[i]+word)>12){
      if(i===1){lines[i]=lines[i]!.trimEnd()+'…';break}
      lines.push('')
    }
    lines[lines.length-1]+=word.length>12?word.slice(0,11)+'…':word
  }
  return lines.join('\n')
}
const visible = computed(()=>props.nodes.slice(offset.value,offset.value+length.value))
const names = computed(()=>props.matrix.rows.map(row=>row.student.name+'  '+row.student.number))
const height = computed(()=>Math.max(1,names.value.length)*34+74)
let instance:echarts.ECharts | undefined
let observer:ResizeObserver | undefined
function userSelect(index:number) {
  const section=visible.value.length
  const row=props.matrix.rows[Math.floor(index/section)]
  const node=visible.value[index%section]
  if(row && node) emit('open',node.id,row.student.id)
}
function redraw() {
  if(!chart.value?.clientWidth || !chart.value?.clientHeight || !props.matrix.rows.length || !visible.value.length) return
  if(!instance) {
    instance=echarts.init(chart.value)
    instance.on('click',e=>{if(e.componentType==='series')userSelect(e.dataIndex)})
  }
  instance.resize({silent:true})
  const columns=visible.value
  const rows=props.matrix.rows
  const cells=matrixCells(rows,columns)
  instance.setOption<echarts.EChartsOption>({
    animation:false,
    grid:{top:63,left:170,right:6,bottom:8,outerBoundsMode:'none'},
    tooltip:{
      renderMode:'richText',confine:true, backgroundColor:'#203c42',borderWidth:0,padding:[10,14],
      textStyle:{fontSize:13,color:'#fff',lineHeight:21},
      formatter:p=>{
        const i=(Array.isArray(p)?p[0]:p)?.dataIndex??0
        const row=rows[Math.floor(i/columns.length)]
        const node=columns[i%columns.length]
        if(!row || !node) return ''
        return matrixHint(row,node,row.cells[node.id]).replaceAll('{','｛')
      },
    },
    xAxis:{type:'category',position:'top',data:columns.map(n=>n.name),axisLine:{show:false},axisTick:{show:false},
      axisLabel:{interval:0,margin:10,fontSize:12,lineHeight:16,color:'#33535e',formatter:axisName}},
    yAxis:{type:'category',inverse:true,data:names.value,axisLine:{show:false},axisTick:{show:false},
      axisLabel:{interval:0,margin:12,fontSize:12,width:154,overflow:'truncate',color:'#33535e'}},
    visualMap:{show:false,dimension:2,min:-1,max:100,inRange:{color:['#e9eef1','#14766c']}},
    series:[{type:'heatmap',data:cells,itemStyle:{borderColor:'#fff',borderWidth:2,borderRadius:4},
      label:{show:true,fontSize:12,formatter:p=>{
        const value=cells[p.dataIndex]?.value[2]
        return value==null||value<0?'—':value+'%'
      }},
      emphasis:{itemStyle:{borderColor:'#184c50',borderWidth:2},label:{fontWeight:700}},
    }],
  },{notMerge:true})
}
onMounted(()=>{
  observer = new ResizeObserver(()=>{
    if(!chart.value?.clientWidth) return
    length.value=Math.max(1,Math.floor((chart.value.clientWidth-176)/86))
    if(offset.value>=props.nodes.length) offset.value=0
    redraw()
  })
  observer.observe(chart.value!)
})
onBeforeUnmount(()=>{ observer?.disconnect();instance?.dispose() })
watch(()=>props.nodes,()=>{offset.value=0})
watch([()=>props.matrix,visible],redraw,{flush:'post'})
</script>

<template>
  <section class="heatmap">
    <div class="step">
      <span>共 {{ matrix.total }} 人</span>
      <span>知识点 {{ offset+1 }}–{{ offset+visible.length }} / {{ nodes.length }}</span>
      <div class="sc-tools">
        <el-button size="small" :disabled="!offset" @click="offset=Math.max(0,offset-length)">上一组</el-button>
        <el-button size="small" :disabled="offset+length>=nodes.length" @click="offset+=length">下一组</el-button>
      </div>
    </div>
    <div ref="chart" class="matrix" :style="{height:height+'px'}" role="img" aria-label="学生与知识点得分率热力图" />
    <el-pagination v-if="matrix.total>matrix.pageSize" :current-page="matrix.page" :page-size="matrix.pageSize"
      layout="prev,pager,next" :total="matrix.total" @current-change="emit('page',$event)" />
  </section>
</template>

<style scoped>
.heatmap { min-width:0; width:100%; }
.step { display:flex; align-items:center; gap:14px; margin-top:10px; padding:12px 0 4px; color:#516a77; font-size:13px; }
.step span:first-child { margin-right:auto; }
.matrix { width:100%; }
.el-pagination { margin-top:12px; justify-content:flex-end; }
</style>
