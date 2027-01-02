<script setup lang="ts">
import { attention } from './attention'
import SegmentedControl from '../shared/SegmentedControl.vue'
import TablePagination from '../TablePagination.vue'
import KnowledgeTags from '../KnowledgeTags.vue'
import { useTablePage } from '../../composables/useTablePage'
import { taskTitle } from '../../utils/taskTitle'
import { useListTable } from '../../composables/useListTable'
import { computed, ref, shallowRef, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Download, InfoFilled } from '@element-plus/icons-vue'
import { getMastery, exportMastery, getMasteryMatrix, type MasteryDashboard, type MasteryMatrix,
  type MasteryMetric, type MasteryStudent, type MasteryStats } from '../../api/mastery'
import MasteryHeatmap from './MasteryHeatmap.vue'
import MasteryGraph from './MasteryGraph.vue'
import MasteryDrill from './MasteryDrill.vue'
import { levels, percentage } from './mastery'

type Tab='overview'|'heatmap'|'graph'|'weak'
type TopicRow=MasteryMetric & {key:string; children?:TopicRow[]}
const props=withDefaults(defineProps<{
  classId:number; personal?:boolean; studentId?:number; taskId?:number; initial?:Tab|'chapters'; graphOnly?:boolean; embedded?:boolean; fitList?:boolean
}>(),{initial:'overview'})
const board=shallowRef<MasteryDashboard>()
const selected=ref<number>()
const audience=ref<'class'|'student'>('class')
const awaitingStudent=computed(()=>audience.value==='student' && !selected.value)
function showClass() {
  audience.value='class'
  selected.value=undefined
}
const roster=shallowRef<MasteryStudent[]>([])
// 旧的 chapters 入口回到章节与知识点合并表。
function availableTab(key: Tab | 'chapters'): key is Tab {
  if (key === 'chapters') return false
  return key !== 'heatmap' || (!props.personal && !props.studentId)
}
const tab=ref<Tab>(availableTab(props.initial) ? props.initial : 'overview')
const personalWeak = computed(() => props.personal && tab.value === 'weak')
const tabs:Record<Tab,string>={overview:'章节与知识点',heatmap:'热力图',graph:'知识图谱',weak:'薄弱知识点'}
const chapter=ref<number>()
const assessment=ref<number>()
const name=ref('')
const status=ref<'low'|'high'|'missing'|'small'|'all'|'below'|'measured'>('low')
const matrix=shallowRef<MasteryMatrix>()
const matrixPage=ref(1)
const matrixSize=ref(10)
const matrixOffset=ref(0)
const keyword=ref('')
const searched=ref('')
const loading=ref(false)
const loadingMatrix=ref(false)
const error=ref('')
const matrixError=ref('')
const exporting=ref(false)
const drill=ref<{id:number;learner?:number}>()
const scope=computed(()=>({classId:props.classId,taskId:props.taskId || assessment.value,
  studentId:props.personal?undefined:props.studentId || selected.value}))
const individual=computed(()=>props.personal || !!scope.value.studentId)
const metrics=computed(()=>board.value?.nodes??[])
const topics=computed(()=>metrics.value.filter(n=>!chapter.value||n.chapterId===chapter.value))
const columns=computed(()=>[...topics.value].sort((a,b)=>Number(!a.stats.valid)-Number(!b.stats.valid)))
const measured=computed(()=>topics.value.filter(n=>n.stats.valid>0))
const weak=computed(()=>measured.value.filter(n=>attention(n,individual.value)))
const limited=computed(()=>measured.value.filter(n=>n.stats.small))
const summary=computed(()=>tab.value==='weak'?weak.value:topics.value)
const sorted=computed(()=>{
  const mode=tab.value==='weak'?'low':status.value
  const query=name.value.trim().toLowerCase()
  const filtered=summary.value.filter(n=>{
    if(query && !(n.name+' '+n.code).toLowerCase().includes(query)) return false
    if(mode==='measured') return n.stats.valid>0
    if(mode==='missing') return !n.stats.valid
    if(mode==='small') return n.stats.small
    if(mode==='below') return n.stats.level==='WEAK'
    return true
  })
  if(mode==='all') return filtered
  const asc=mode!=='high'
  const value=(n:MasteryMetric)=>n.stats.average??(asc?101:-1)
  return filtered.sort((a,b)=>(value(a)-value(b))*(asc?1:-1))
})
const statusFilter=computed(()=>['below','missing','small','measured'].includes(status.value)?status.value:'')
const filtering=computed(()=>!!(name.value.trim() || statusFilter.value))
const rows=computed<TopicRow[]>(()=>{
  if(tab.value!=='weak' && tab.value!=='overview') return []
  const leaves=sorted.value.map(n=>({...n,key:'node-'+n.id}))
  if(tab.value!=='overview') return leaves
  // Chapter aggregates come from the API. Filtering only affects the displayed children.
  const groups=new Map<number,TopicRow>()
  for(const c of board.value?.chapters ?? []) {
    if(chapter.value==null || c.id===chapter.value) groups.set(c.id,{...c,key:'chapter-'+c.id,children:[]})
  }
  const ungrouped:TopicRow[]=[]
  for(const n of leaves) (groups.get(n.chapterId)?.children ?? ungrouped).push(n)
  const chapters=[...groups.values()].filter(c=>!filtering.value || c.children?.length)
  return [...chapters,...ungrouped]
})
// Slice after grouping so that each chapter stays with its knowledge points.
const {page,pageSize,visibleRows}=useTablePage(()=>rows.value)
const expandable=computed(()=>visibleRows.value.filter(r=>r.children?.length).map(r=>r.key))
const expanded=ref<string[]>([])
const tableMaxHeight = computed(() => {
  if (!props.fitList) return '58vh'
  const count = visibleRows.value.reduce((total, row) => {
    const children = expanded.value.includes(row.key) ? row.children?.length ?? 0 : 0
    return total + 1 + children
  }, 0)
  return count > 20 || pageSize.value > 10 ? '75vh' : undefined
})
const allOpen=computed(()=>expandable.value.every(key=>expanded.value.includes(key)))
function resetExpansion() {
  expanded.value=filtering.value ? [...expandable.value] : expandable.value.slice(0,1)
}
watch([board,tab,chapter,name,statusFilter,page,pageSize],resetExpansion)
function expandChapter(row:TopicRow,open:boolean) {
  if(!row.children?.length || open===expanded.value.includes(row.key)) return
  expanded.value=open ? [...expanded.value,row.key] : expanded.value.filter(key=>key!==row.key)
}
const rowClass=({row}:{row:TopicRow})=>row.children?'chapter-row':''
const bands=(s:MasteryStats)=>[
  {n:s.fluent,color:levels.FLUENT.color},{n:s.good,color:levels.GOOD.color},
  {n:s.basic,color:levels.BASIC.color},{n:s.weakCount,color:levels.WEAK.color},{n:s.noData,color:levels.NONE.color},
]
const breakdown=(s:MasteryStats)=>'熟练 '+s.fluent+' 人，良好 '+s.good+' 人，基本掌握 '+s.basic+' 人，有待加强 '+s.weakCount+' 人，暂无数据 '+s.noData+' 人'
let ticket=0
async function reload() {
  const id=++ticket
  board.value=undefined
  drill.value=undefined
  error.value=''
  loading.value=false
  if(!scope.value.classId) return
  loading.value=true
  try {
    const {data}=await getMastery(scope.value)
    if(id!==ticket) return
    if(!data.individual) roster.value=data.students
    if(!data.chapters.some(c=>c.id===chapter.value)) chapter.value=undefined
    board.value=data
  } catch(err) {
    if(id===ticket) error.value=err instanceof Error?err.message:'无法读取掌握度'
  } finally { if(id===ticket) loading.value=false }
}
defineExpose({reload})
function clear() {
  chapter.value=undefined
  showClass()
  assessment.value=undefined
  name.value=''
  status.value='low'
  searched.value=keyword.value=''
  matrixPage.value=page.value=1
  resetExpansion()
  drill.value=undefined
}
watch(()=>[props.classId,props.studentId,props.personal,props.taskId],()=>{
  roster.value=[]
  clear()
  if(!availableTab(tab.value)) tab.value='overview'
},{flush:'sync'})
watch(()=>props.initial,v=>{tab.value=availableTab(v) ? v : 'overview'})
watch(scope,reload,{immediate:true})
watch([tab,chapter,assessment,selected,name,status],()=>{page.value=1;drill.value=undefined})
watch(tab,v=>{ if(v!=='graph') showClass() })
watch([chapter,searched,board],()=>{matrixPage.value=1})
watch([chapter,board],()=>{matrixOffset.value=0})
watch(keyword,(value,_,cleanup)=>{
  const timer=window.setTimeout(()=>{searched.value=value.trim()},280)
  cleanup(()=>window.clearTimeout(timer))
})
let matrixTicket=0
async function loadCells() {
  const current=++matrixTicket
  matrixError.value=''
  loadingMatrix.value=false
  matrix.value=undefined
  if(tab.value!=='heatmap'||!board.value||individual.value) return
  loadingMatrix.value=true
  try {
    const {data}=await getMasteryMatrix({...scope.value,chapterId:chapter.value,keyword:searched.value,
      page:matrixPage.value,pageSize:matrixSize.value})
    if(current===matrixTicket) matrix.value=data
  } catch(err) {
    if(current===matrixTicket) matrixError.value=err instanceof Error?err.message:'无法读取热力图'
  } finally { if(current===matrixTicket) loadingMatrix.value=false }
}
watch([matrixPage,matrixSize,board,tab,chapter,searched],loadCells)
async function download(type:'nodes'|'chapters') {
  if(exporting.value||!board.value) return
  exporting.value=true
  try {
    const nodes=type!=='nodes' ? undefined : tab.value==='overview'
      ? rows.value.flatMap(row=>row.children ?? [row])
      : tab.value==='weak' ? sorted.value : undefined
    if(nodes && !nodes.length) { ElMessage.warning('当前筛选没有可导出的知识点');return }
    await exportMastery({...scope.value,type,chapterId:chapter.value,
      nodeIds:nodes?.map(n=>n.id).join(','),
      keyword:tab.value==='heatmap'?keyword.value.trim():undefined},board.value.className)
  } catch(err) {
    ElMessage.error(err instanceof Error?err.message:'导出失败，请重试')
  } finally { exporting.value=false }
}
function show(id:number,learner?:number) {
  drill.value={id,learner}
}
useListTable(page, pageSize, sorted)
</script>

<template>
  <section class="mastery" :class="{personal, solo:graphOnly||embedded}">
    <div v-if="!props.classId" class="note">请选择教学班。</div>
    <template v-else>
      <div class="actions" :class="{'analysis-block':fitList}">
        <nav v-if="!graphOnly && !embedded" aria-label="掌握度视图">
          <el-button-group>
            <template v-for="(label,key) in tabs" :key="key">
              <el-button v-if="availableTab(key)" :type="tab===key?'primary':'default'"
                :aria-pressed="tab===key" @click="tab=key">{{ label }}</el-button>
            </template>
          </el-button-group>
        </nav>
        <div v-if="tab==='graph'&&!personal&&!studentId" class="audience">
          <el-radio-group v-if="!graphOnly" v-model="audience" aria-label="查看范围" @change="$event === 'class' && showClass()">
            <el-radio-button value="class">全班</el-radio-button>
            <el-radio-button value="student">个人</el-radio-button>
          </el-radio-group>
        <SegmentedControl v-else v-model="audience" variant="inline" label="查看范围" @update:model-value="$event === 'class' && showClass()" :options="[{id:'class',label:'全班'},{id:'student',label:'个人'}] as const" />
          <el-select v-if="audience==='student'" v-model="selected" filterable
            class="student-choice" placeholder="搜索姓名或学号" aria-label="选择学生" no-match-text="未找到匹配的学生" no-data-text="班内暂无学生">
            <el-option v-for="s in roster" :key="s.id" :value="s.id" :label="s.name+'　'+s.number" />
          </el-select>
        </div>
        <el-select v-if="!taskId" v-model="assessment" clearable filterable aria-label="考核范围" placeholder="全部已发布考试" class="task-choice">
          <el-option v-for="t in board?.tasks" :key="t.id" :label="taskTitle(t.title)" :value="t.id" />
        </el-select>
        <el-select v-model="chapter" clearable filterable aria-label="章节范围" placeholder="全部章节" class="chapter-choice">
          <el-option v-for="c in board?.chapters" :key="c.id" :label="c.name" :value="c.id" />
        </el-select>
        <el-button v-if="!graphOnly" link @click="clear">重置</el-button>
        <el-dropdown v-if="!personal" :disabled="exporting||!board||awaitingStudent" @command="download">
          <el-button :icon="Download" :disabled="!board||awaitingStudent" :loading="exporting">导出</el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="nodes">知识点掌握度</el-dropdown-item>
              <el-dropdown-item command="chapters">章节掌握度</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
      <el-skeleton v-if="loading" :rows="5" animated />
      <div v-else-if="error" class="note" role="alert">{{ error }} <el-button @click="reload">重试</el-button></div>
      <el-empty v-else-if="awaitingStudent" :description="roster.length ? '请选择学生' : '班内暂无学生'" />
      <template v-else-if="board">
        <div v-if="tab==='graph'||tab==='heatmap'" class="legend">
          <span v-for="l in levels" :key="l.title"><i :style="{background:l.color}"/>{{ l.title }} {{ l.range }}</span>
        </div>
        <div v-if="!board.nodes.length" class="note">暂无已确认知识点。</div>
        <template v-else-if="tab==='graph'">
          <MasteryGraph :data="board" :chapter-id="chapter" @chapter="chapter=$event" @open="show" />
        </template>
        <template v-else-if="tab==='heatmap'">
          <div class="filter">
            <el-input v-model="keyword" clearable placeholder="姓名或学号" />
          </div>
          <div v-if="matrixError" class="note" role="alert">{{ matrixError }} <el-button @click="loadCells">重试</el-button></div>
          <el-skeleton v-else-if="loadingMatrix" animated :rows="4" />
          <MasteryHeatmap v-else-if="matrix?.rows.length&&columns.length" class="analysis-block" :matrix="matrix" :nodes="columns"
            v-model:offset="matrixOffset" v-model:current-page="matrixPage" v-model:page-size="matrixSize" @open="show"/>
          <div v-else class="note">{{ !columns.length?'该章节暂无知识点':'暂无匹配的学生' }}</div>
        </template>
        <template v-else>
          <div class="filter">
            <strong v-if="tab==='weak'">薄弱 {{ weak.filter(n=>n.stats.weak).length }} 个 · 待复核 {{ weak.filter(n=>!n.stats.weak).length }} 个</strong>
            <strong v-else>已考查 {{ measured.length }} / {{ topics.length }} 个知识点</strong>
            <span v-if="limited.length && !personal">样本较少 {{ limited.length }} 个</span>
            <el-popover placement="bottom-start" :width="300" trigger="click" title="掌握度计算">
              <template #reference><el-button link>统计说明</el-button></template>
              <div>{{ individual?'个人掌握度为实际得分占满分的百分比。':'平均掌握度取有效学生的个人掌握度均值。整体得分率为合计得分占总满分的百分比。' }}</div>
              <p v-if="personal && limited.length">{{ limited.length }} 个知识点样本较少。</p>
              <p v-if="!personal">历史得分按考试时的题目计算，不受当前题库关联影响。</p>
              <p v-if="tab==='weak'">
                {{ individual?'至少两次考核、两道题，且个人掌握度低于 60%。':'至少两次考核、两道题，有效人数至少 3 人且覆盖半数学生。班级平均低于 60% 或半数以上有效学生未达 60%。' }}
              </p>
            </el-popover>
            <el-button v-if="expandable.length>1" link type="primary" @click="expanded=allOpen?[]:[...expandable]">
              {{ allOpen?'全部收起':'展开全部' }}
            </el-button>
            <el-input v-model="name" clearable placeholder="搜索知识点或编码" />
            <el-select v-if="tab!=='weak'" v-model="status" aria-label="知识点排序" style="width:164px">
              <el-option label="仅看已考查" value="measured" />
                <el-option label="掌握度从低到高" value="low" /><el-option label="掌握度从高到低" value="high" />
              <el-option label="按课程顺序" value="all" /><el-option label="有待加强" value="below" />
              <el-option label="样本较少" value="small" /><el-option label="尚未考查" value="missing" />
            </el-select>
          </div>

          <div :class="{ 'analysis-records': fitList }">
            <el-table ref="listTable" class="teacher-table" :class="{ 'analysis-records': !fitList }" scrollbar-always-on
              :max-height="tableMaxHeight"
              :data="visibleRows" row-key="key" :row-class-name="rowClass" :indent="20"
              :expand-row-keys="expanded" @expand-change="expandChapter"
              :empty-text="tab==='weak'?'暂无满足样本要求的薄弱知识点':'暂无符合条件的知识点'">
              <el-table-column :label="personalWeak?'知识点':tab==='weak'?'知识点 / 章节':'章节 / 知识点'" :min-width="personalWeak ? 160 : 260">
                <template #default="{row}">
                  <template v-if="row.children">
                    <el-link v-if="row.children.length" class="chapter-name" href="#" role="button"
                      :aria-expanded="expanded.includes(row.key)" @click.prevent="expandChapter(row,!expanded.includes(row.key))"
                      @keydown.space.prevent="expandChapter(row,!expanded.includes(row.key))">{{ row.name }}</el-link>
                    <strong v-else>{{ row.name }}</strong>
                    <el-tag v-if="chapter==null || filtering" class="node-count" type="info" size="small" effect="plain">
                      {{ filtering?'匹配 ':'' }}{{ row.children.length }} 个知识点
                    </el-tag>
                  </template>
                  <template v-else-if="row.id != null">
                    <el-link class="topic-name" href="#" role="button" type="primary" underline="never"
                      @click.prevent="show(row.id)" @keydown.space.prevent="show(row.id)">
                      <KnowledgeTags :items="[row.name]"/>
                    </el-link>
                    <span v-if="tab==='weak' && !personal" class="sub">{{ row.chapter }}</span>
                  </template>
                </template>
              </el-table-column>
              <el-table-column v-if="personalWeak" label="所属章节" prop="chapter" min-width="175" />
              <el-table-column label="题数 / 考核" width="105" align="right">
                <template #default="{row}">{{ row.stats.questionCount }} / {{ row.stats.taskCount }} 次</template>
              </el-table-column>
              <el-table-column v-if="!individual" label="人数" width="100" align="right">
                <template #default="{row}">{{ row.stats.valid }} / {{ row.stats.total }}</template>
              </el-table-column>
              <el-table-column :label="individual?'个人掌握度':'平均掌握度'" :width="personal ? 235 : 119" align="right">
                <template #default="{row}">
                  <div v-if="personal" class="mastery-rate">
                    <el-tooltip v-if="row.stats.small" content="样本较少" placement="top">
                      <el-icon tabindex="0" aria-label="样本较少"><InfoFilled /></el-icon>
                    </el-tooltip>
                    <el-progress v-if="row.stats.average != null" :percentage="row.stats.average" :show-text="false"
                      :stroke-width="8" :color="row.stats.level === 'WEAK' ? '#d98439' : '#436ff2'" />
                    <b>{{ percentage(row.stats.average) }}</b>
                  </div>
                  <template v-else>
                    <b>{{ percentage(row.stats.average) }}</b>
                    <div v-if="row.stats.small"><el-tag size="small" type="warning">样本较少</el-tag></div>
                  </template>
                </template>
              </el-table-column>
              <el-table-column :label="individual?'得分 / 满分':'整体得分率'" width="118" align="right">
                <template #default="{row}">{{ individual?(row.stats.valid?row.stats.score+' / '+row.stats.full:'—'):percentage(row.stats.rate) }}</template>
              </el-table-column>
              <el-table-column v-if="tab==='weak' && !personal" label="判断依据" min-width="210">
                <template #default="{row}">{{ row.advice }}</template>
              </el-table-column>
              <el-table-column v-else-if="individual && tab!=='weak'" label="掌握情况" width="130" align="center">
                <template #default="{row}">
                  <el-tag size="small" :type="row.stats.level==='NONE'?'info':row.stats.level==='WEAK'?'danger':row.stats.level==='BASIC'?'warning':'success'">
                    {{ levels[row.stats.level as keyof typeof levels].title }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column v-else-if="!individual" label="掌握等级分布" min-width="180">
                <template #default="{row}">
                  <el-tooltip :content="breakdown(row.stats)" placement="top">
                    <div class="bands" role="img" tabindex="0" :aria-label="breakdown(row.stats)">
                      <span v-for="(part,i) in bands(row.stats)" :key="i" :style="{background:part.color,flexGrow:part.n}" />
                    </div>
                  </el-tooltip>
                  <span v-if="row.stats.weakCount || row.stats.noData" class="sub">
                    <template v-if="row.stats.weakCount">{{ row.stats.weakCount }} 人有待加强</template>
                    <template v-if="row.stats.weakCount && row.stats.noData">，</template>
                    <template v-if="row.stats.noData">{{ row.stats.noData }} 人暂无数据</template>
                  </span>
                </template>
              </el-table-column>
              <el-table-column :width="personalWeak ? 116 : 88" fixed="right" align="center" label="操作">
                <template #default="{row}"><el-button v-if="!row.children" type="primary" size="small" plain @click="show(row.id)">{{ personalWeak ? '查看失分题' : '详情' }}</el-button></template>
              </el-table-column>
            </el-table>
            <TablePagination v-model:current-page="page" v-model:page-size="pageSize" :total="rows.length"
              :unit="tab==='overview' && rows.length && rows.every(row=>row.children) ? '章' : '条'"/>
          </div>
        </template>
        <p v-if="board.omitted || board.unlinked" class="rule">
          有 {{ board.omitted }} 份答卷缺少可核实的逐题成绩，{{ board.unlinked }} 条作答缺少有效知识点，未纳入分析。
        </p>
        <MasteryDrill v-if="drill" :data="board" :scope="scope" :personal="personal" :lost-only="personalWeak"
          :node-id="drill.id" :learner="drill.learner" @close="drill=undefined" />
      </template>
    </template>
  </section>
</template>

<style scoped>
.mastery { color:#304c57; line-height:1.5; font-size:14px; min-width:0;
  font-variant-numeric:tabular-nums; container-type:inline-size; }
.actions,.filter,.legend,nav { display:flex; align-items:center; gap:10px; flex-wrap:wrap; }
.actions:not(.analysis-block) { padding-bottom:12px; border-bottom:1px solid #dce8e8; }
.actions.analysis-block { padding-block:12px; }
nav { margin-right:auto; gap:4px; }
nav .el-button { padding-inline:12px; }
.actions .el-select { width:176px; }
@container (min-width:930px) {
  .actions .chapter-choice { width:240px; }
}
.audience { display:flex; align-items:center; gap:10px; flex-wrap:wrap; }
.solo .audience { margin-right:auto; }
.actions .student-choice { width:222px; }
.filter { margin:16px 0 12px; }
.filter strong { font-size:15px; }
.filter>span,.legend,.rule,.sub { font-size:13px; color:#607681; font-weight:400; }
.filter .el-input { margin-left:auto; width:210px; }
.sub { display:block; margin-top:2px; font-size:12px; }
.chapter-name,.topic-name { max-width:calc(100% - 44px); text-align:left; line-height:1.5; }
.chapter-name { --el-link-text-color:#263e49; font-weight:600; }
.topic-name :deep(.el-link__inner) { min-width:0; max-width:100%; }
.topic-name:hover :deep(.el-tag) { border-color:var(--el-color-primary); }
.node-count { margin-left:8px; }
.mastery :deep(.chapter-row) { --el-table-tr-bg-color:#f5f8f9; }
.mastery :deep(.chapter-row .el-table__expand-icon) { color:var(--el-text-color-regular); }
.legend { gap:18px; margin:12px 0; }
.legend i { display:inline-block; border-radius:2px; width:11px; height:11px; margin-right:6px; }
.rule { background:#f4f8f8; padding:10px 14px; border-radius:6px; margin:12px 0; }
.note { text-align:center; padding:48px; color:#627780; }
.bands { background:#e9eef1; overflow:hidden; height:9px; border-radius:3px; display:flex; }
.bands span { flex-basis:0; }
.solo { background:white; padding:16px 20px; border:1px solid #dce8e8; border-radius:10px; }
.solo .actions { justify-content:flex-end; }
.personal .actions { justify-content:flex-start }
.personal :is(.sub,.legend,.rule) { font-size:14px; color:#52617a }
.personal .chapter-name { color:#25344b }
.personal :deep(.chapter-row) { --el-table-tr-bg-color:#f5f8fe }
.mastery-rate { display:flex; align-items:center; justify-content:flex-end; gap:10px }
.mastery-rate .el-progress { width:114px }
.mastery-rate b { min-width:58px }
.mastery-rate .el-icon { color:#62728a; cursor:help; font-size:16px }
@container (max-width:540px) {
  nav .el-button { padding-inline:7px; font-size:13px }
  .personal .filter .el-input { width:100%; margin-left:0 }
  .personal .actions .el-select { width:100% }
}
</style>
