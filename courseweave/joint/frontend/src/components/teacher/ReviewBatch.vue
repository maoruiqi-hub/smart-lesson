<script setup lang="ts">
import ContextNote from '../shared/ContextNote.vue'
import StatsGrid from '../shared/StatsGrid.vue'
import { Document, MagicStick, Select, Clock, Download } from '@element-plus/icons-vue'
import PracticeNext from './PracticeNext.vue'
import {sceneStatus} from '../../stores/portable'
import TablePagination from '../TablePagination.vue'
import { useTablePage } from '../../composables/useTablePage'
import { useListTable } from '../../composables/useListTable'
import {computed,ref,onUnmounted} from 'vue'
import {ElMessage,type TagProps} from 'element-plus'
import {read,send,path,problem,states,axes,codes,type Scale} from '../../api/grading'
import request from '../../api/request'
interface Line{id:number;state:string}
interface Row{id:number;name:string;number:string;status:string;confirmed:boolean;score?:number}
interface Stats{submitted:number;suggested:number;confirmed:number;pending:number;items:Row[];averages:Partial<Scale>;weak:Record<string,number>}
interface Plan{calls:number;errors:number;reused:number;selected:number;token:string;items:Line[]}
const props=defineProps<{tid:number;editable:boolean;room?:number;topics?:number[]}>()
const emit=defineEmits<{pick:[id:number]}>()
const root=path(props.tid)
const open=ref(false),busy=ref(false),practice=ref(false)
const failed=ref(false)
const stats=ref<Stats>(),plan=ref<Plan>()
const batch=ref<{state?:string;items?:Line[]}>({})
const ids=ref<number[]>([])
const {page,pageSize,visibleRows}=useTablePage(()=>stats.value?.items??[])
const batchStatuses=computed(()=>new Map((plan.value?.items??batch.value.items??[]).map(line=>[
  line.id,{label:states[line.state],type:stateType(line.state)},
])))
function stateType(state:string):TagProps['type'] {
  switch(state){
    case 'CONFIRMED':case 'PUBLISHED':case 'REUSED':case 'DONE':return 'success'
    case 'FAILED':case 'INVALID':case 'REJECTED':case 'INTERRUPTED':return 'danger'
    case 'PENDING':case 'SUGGESTED':case 'STALE':return 'warning'
    case 'GENERATING':case 'PARSING':case 'RUNNING':return 'primary'
    default:return 'info'
  }
}
const listTable=useListTable(page,pageSize,stats)
function selectRows(rows:Row[]) {
  ids.value=rows.map(row=>row.id)
  plan.value=undefined
}
const count=(state:string)=>batch.value.items?.filter(item=>item.state===state).length??0
let timer:number|undefined
onUnmounted(()=>clearTimeout(timer))
async function refresh(){
  clearTimeout(timer)
  if(!open.value)return
  failed.value=false
  try{
    batch.value=await read(root+'/batch')
    if(batch.value.state==='RUNNING')timer=window.setTimeout(refresh,1600)
    if(!stats.value||batch.value.state!=='RUNNING'){
      const result=await read<Stats>(root+'/stats')
      listTable.value?.clearSelection()
      stats.value=result
    }
  }catch{failed.value=true}
}
async function action(act:string){
  if(act!=='cancel' && sceneStatus.value && !sceneStatus.value.HOMEWORK)return
  busy.value=true
  try{
    if(act==='preview')plan.value=await send(root+'/batch/preview',{ids:ids.value})
    else{
      await send(root+'/batch/'+act,{ids:ids.value,token:plan.value?.token})
      plan.value=undefined
      await refresh()
    }
  }catch(e){ElMessage.error(problem(e))}
  finally{busy.value=false}
}
async function download(){
  const response=await request.get(root+'/export',{responseType:'blob'})
  const a=document.createElement('a')
  a.href=URL.createObjectURL(response.data);a.download='已确认批改结果.xlsx';a.click()
  setTimeout(()=>URL.revokeObjectURL(a.href),2000)
}
</script>
<template>
  <el-button link type="primary" @click="open=true;page=1;stats=undefined;plan=undefined;ids=[];refresh()">批改统计</el-button>
  <el-button v-if="room && topics?.length" link type="primary" @click="practice=true">课后补练</el-button>
  <el-drawer v-model="practice" class="review-drawer" title="课后补练" size="min(520px,96vw)" append-to-body>
    <PracticeNext v-if="room && topics?.length" :room="room" :ids="topics" :weak="stats?.weak ?? {}"/>
  </el-drawer>
  <el-drawer class="review-drawer assessment-scope" v-model="open" title="批改进度与班级统计" size="min(670px,96vw)" append-to-body>
    <el-result v-if="failed" title="批改统计加载失败" icon="warning">
      <template #extra><el-button @click="refresh">重新加载</el-button></template>
    </el-result>
    <el-skeleton v-else-if="!stats" animated :rows="5" />
    <section v-else>
      <StatsGrid class="counts" :stats="[
        {label:'已提交', value:stats.submitted, icon:Document, tone:'blue'},
        {label:'已生成', value:stats.suggested, icon:MagicStick, tone:'primary'},
        {label:'已确认', value:stats.confirmed, icon:Select, tone:'success'},
        {label:'待复核', value:stats.pending, icon:Clock, tone:'warning'},
      ]" />
      <article v-if="Object.keys(stats.averages).length"><strong>已确认报告 · 维度均分</strong>
        <div v-for="k in codes" :key="k" class="avg"><span>{{axes[k]}}</span><el-progress :percentage="stats.averages[k]||0" color="#168079" :show-text="false"/>{{stats.averages[k]}}</div>
        <p v-for="(n,k) in stats.weak" :key="k">{{k}}　{{n}} 份报告覆盖不全或理解有误</p>
      </article>
      <header><h3>学生提交</h3><el-button link type="primary" :icon="Download" :disabled="!stats.confirmed" @click="download">导出已确认结果</el-button></header>
      <el-table ref="listTable" class="teacher-table analysis-records" row-key="id" :data="visibleRows" :max-height="pageSize>10?'65vh':undefined" @selection-change="selectRows">
        <el-table-column v-if="editable && (!sceneStatus || sceneStatus.HOMEWORK)" type="selection" width="40" align="center" reserve-selection :selectable="(r:Row)=>!r.confirmed&&!busy&&batch.state!=='RUNNING'"/>
        <el-table-column label="学生" min-width="122"><template #default="{row}">{{row.name}}<span class="sc-secondary">{{row.number}}</span></template></el-table-column>
        <el-table-column label="状态" min-width="96" align="center">
          <template #default="{row}"><el-tag size="small" :type="stateType(row.status)">{{states[row.status]??'—'}}</el-tag></template>
        </el-table-column>
        <el-table-column label="本批次" min-width="118" align="center">
          <template #default="{row}">
            <el-tag v-if="batchStatuses.get(row.id)?.label" size="small" :type="batchStatuses.get(row.id)?.type">{{batchStatuses.get(row.id)?.label}}</el-tag>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column label="得分" width="76" align="right"><template #default="{row}">{{row.score??'—'}}</template></el-table-column>
        <el-table-column width="82" label="操作" align="center"><template #default="{row}"><el-button plain size="small" type="primary" @click="open=false;emit('pick',row.id)">查看</el-button></template></el-table-column>
      </el-table>
      <TablePagination aria-label="批改记录分页" v-model:current-page="page" v-model:page-size="pageSize" :total="stats.items.length"/>
      <section v-if="batch.state || batch.items?.length" class="batch-progress">
        <header><h3>最近批次</h3><el-tag v-if="batch.state">{{states[batch.state]}}</el-tag>
          <strong>{{batch.items?.filter(l=>!['QUEUED','GENERATING','LOCAL'].includes(l.state)).length ?? 0}} / {{batch.items?.length ?? 0}} 份</strong>
        </header>
        <div v-if="batch.items?.length" class="batch-totals">
          <span>已生成 <b>{{count('SUGGESTED')}}</b></span><span>复用 <b>{{count('REUSED')}}</b></span>
          <span>失败 <b>{{count('FAILED')+count('STALE')}}</b></span>
          <span>解析异常 <b>{{count('INVALID')}}</b></span><span>已取消 <b>{{count('CANCELLED')}}</b></span>
        </div>
      </section>
      <el-button v-if="batch.state==='RUNNING'" :loading="busy" @click="action('cancel')">取消未开始的任务</el-button>
      <p v-else-if="editable && sceneStatus && !sceneStatus.HOMEWORK">AI 初评暂不可用，可在学生目录中逐份批改。</p>
      <template v-else-if="editable">
        <ContextNote v-if="plan">
          选中 {{plan.selected}} 份，可复用 {{plan.reused}} 份，解析异常 {{plan.errors}} 份。预计需要 AI 初评 {{plan.calls}} 次，结果需逐份确认。
          <template #action><el-button type="primary" :loading="busy" @click="action('start')">确认生成建议</el-button></template>
        </ContextNote>
        <el-button v-else type="primary" :loading="busy" :disabled="!ids.length" @click="action('preview')">预估请求次数（{{ids.length}}）</el-button>
      </template>
    </section>
  </el-drawer>
</template>
<style scoped>
.counts { display:grid; grid-template-columns:repeat(auto-fit,minmax(126px,1fr)) }
header { display:flex; align-items:center; justify-content:space-between; gap:8px; margin:20px 0 10px }
h3 { font-size:16px; margin:0 }
article { padding:18px 0 }
.avg { display:grid; grid-template-columns:112px 1fr 54px; gap:8px; margin:10px 0 }
small { font-size:12px; color:#637083 }
.el-table :deep(.cell) { padding-inline:7px }
.el-table { margin-bottom:16px; --el-table-header-bg-color:#f7f8fa }
@media(max-width:560px){.counts{grid-template-columns:repeat(2,minmax(0,1fr))}}
.batch-progress { margin-bottom:14px; padding:12px 14px; background:#f7f9fa; border-radius:9px }
.batch-progress header { justify-content:flex-start; margin:0 }
.batch-progress strong { margin-left:auto; font-size:14px }
.batch-totals { display:flex; flex-wrap:wrap; gap:6px 18px; color:#536470; font-size:13px; margin-top:10px }
.batch-totals b { color:#20363e; font-variant-numeric:tabular-nums }
</style>
