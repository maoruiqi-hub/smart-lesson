<script setup lang="ts">
import { attention } from './attention'
import SegmentedControl from '../shared/SegmentedControl.vue'
import { useListTable } from '../../composables/useListTable'
import { computed, ref, shallowRef, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Download } from '@element-plus/icons-vue'
import { getMastery, exportMastery, getMasteryMatrix, type MasteryDashboard, type MasteryMatrix,
  type MasteryMetric, type MasteryStudent, type MasteryStats } from '../../api/mastery'
import MasteryHeatmap from './MasteryHeatmap.vue'
import MasteryGraph from './MasteryGraph.vue'
import MasteryDrill from './MasteryDrill.vue'
import { levels, percentage } from './mastery'

type Tab='overview'|'heatmap'|'graph'|'weak'|'chapters'
// 成绩页负责滚动区域。true 由表体滚动，false 随父面板滚动，未传时保留独立组件的高度上限。
const props=withDefaults(defineProps<{
  classId:number; personal?:boolean; studentId?:number; taskId?:number; initial?:Tab; graphOnly?:boolean; embedded?:boolean; fitList?:boolean
}>(),{initial:'overview', fitList:undefined})
const board=shallowRef<MasteryDashboard>()
const selected=ref<number>()
const audience=ref<'class'|'student'>('class')
const awaitingStudent=computed(()=>audience.value==='student' && !selected.value)
function showClass() {
  audience.value='class'
  selected.value=undefined
}
const roster=shallowRef<MasteryStudent[]>([])
const tab=ref<Tab>(props.initial)
const tabs:Record<Tab,string>={overview:'知识点',heatmap:'热力图',chapters:'章节',graph:'知识图谱',weak:'薄弱知识点'}
const chapter=ref<number>()
const assessment=ref<number>()
const name=ref('')
const status=ref<'low'|'high'|'missing'|'small'|'all'|'below'|'measured'>(props.personal?'low':'measured')
const page=ref(1)
const matrix=shallowRef<MasteryMatrix>()
const matrixPage=ref(1)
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
const bands=(s:MasteryStats)=>[
  {n:s.fluent,color:levels.FLUENT.color},{n:s.good,color:levels.GOOD.color},
  {n:s.basic,color:levels.BASIC.color},{n:s.weakCount,color:levels.WEAK.color},{n:s.noData,color:levels.NONE.color},
]
const breakdown=(s:MasteryStats)=>'熟练 '+s.fluent+' · 良好 '+s.good+' · 60–79% '+s.basic+' · 有待加强 '+s.weakCount+' · 暂无数据 '+s.noData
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
    if(id===ticket) error.value=err instanceof Error?err.message:'无法读取得分率'
  } finally { if(id===ticket) loading.value=false }
}
defineExpose({reload})
function clear() {
  chapter.value=undefined
  showClass()
  assessment.value=undefined
  name.value=''
  status.value=props.personal?'low':'measured'
  searched.value=keyword.value=''
  matrixPage.value=page.value=1
  drill.value=undefined
}
watch(()=>[props.classId,props.studentId,props.personal,props.taskId],()=>{
  roster.value=[]
  clear()
  if((props.personal||props.studentId)&&tab.value==='heatmap') tab.value='overview'
},{flush:'sync'})
watch(()=>props.initial,v=>{tab.value=v})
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
      page:matrixPage.value,pageSize:12})
    if(current===matrixTicket) matrix.value=data
  } catch(err) {
    if(current===matrixTicket) matrixError.value=err instanceof Error?err.message:'无法读取热力图'
  } finally { if(current===matrixTicket) loadingMatrix.value=false }
}
watch([matrixPage,board,tab,chapter,searched],loadCells)
async function download(type:'nodes'|'chapters') {
  if(exporting.value||!board.value) return
  exporting.value=true
  try {
    const byNode=type==='nodes'&&(tab.value==='overview'||tab.value==='weak')
    if(byNode&&!sorted.value.length) { ElMessage.warning('当前筛选没有可导出的知识点');return }
    await exportMastery({...scope.value,type,chapterId:tab.value==='chapters'?undefined:chapter.value,
      nodeIds:byNode?sorted.value.map(n=>n.id).join(','):undefined,
      keyword:tab.value==='heatmap'?keyword.value.trim():undefined},board.value.className)
  } catch(err) {
    ElMessage.error(err instanceof Error?err.message:'导出失败，请重试')
  } finally { exporting.value=false }
}
function show(id:number,learner?:number) {
  drill.value={id,learner}
}
function inside(id:number) {
  chapter.value=id
  name.value=''
  status.value=props.personal?'low':'measured'
  tab.value='overview'
}
useListTable(page, sorted)
</script>

<template>
  <section class="mastery" :class="{solo:graphOnly||embedded, 'list-stack':fitList && (tab==='overview' || tab==='weak')}">
    <div v-if="!props.classId" class="note">请选择教学班。</div>
    <template v-else>
      <div class="actions">
        <nav v-if="!graphOnly && (!embedded||initial==='overview')" aria-label="得分率视图">
          <template v-for="(label,key) in tabs" :key="key">
            <button v-if="(!embedded||key==='overview'||key==='chapters')&&(key!=='heatmap'||!(personal||studentId))"
              :aria-pressed="tab===key" @click="tab=key">{{ label }}</button>
          </template>
        </nav>
        <div v-if="tab==='graph'&&!personal&&!studentId" class="audience">
          <SegmentedControl v-model="audience" variant="inline" label="查看范围" @update:model-value="$event === 'class' && showClass()" :options="[{id:'class',label:'全班'},{id:'student',label:'个人'}] as const" />
          <el-select v-if="audience==='student'" v-model="selected" filterable
            class="student-choice" placeholder="搜索姓名或学号" aria-label="选择学生" no-match-text="未找到匹配的学生" no-data-text="班内暂无学生">
            <el-option v-for="s in roster" :key="s.id" :value="s.id" :label="s.name+' · '+s.number" />
          </el-select>
        </div>
        <el-select v-if="!taskId" v-model="assessment" clearable filterable aria-label="考核范围" placeholder="全部已发布考试" class="task-choice">
          <el-option v-for="t in board?.tasks" :key="t.id" :label="t.title" :value="t.id" />
        </el-select>
        <el-select v-if="tab!=='chapters'" v-model="chapter" clearable filterable aria-label="章节范围" placeholder="全部章节" class="chapter-choice">
          <el-option v-for="c in board?.chapters" :key="c.id" :label="c.name" :value="c.id" />
        </el-select>
        <el-button v-if="!graphOnly" link @click="clear">重置</el-button>
        <el-dropdown v-if="!personal" :disabled="exporting||!board||awaitingStudent" @command="download">
          <el-button :icon="Download" :disabled="!board||awaitingStudent" :loading="exporting">导出</el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="nodes">知识点得分率</el-dropdown-item>
              <el-dropdown-item command="chapters">章节得分率</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
      <el-skeleton v-if="loading" :rows="5" animated />
      <div v-else-if="error" class="note" role="alert">{{ error }} <el-button @click="reload">重试</el-button></div>
      <el-empty v-else-if="awaitingStudent" :description="roster.length ? '选择学生，查看个人得分区间' : '班内暂无学生'" />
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
            <strong>学生与知识点</strong>
            <el-input v-model="keyword" clearable placeholder="搜索学生姓名或学号" />
          </div>
          <div v-if="matrixError" class="note" role="alert">{{ matrixError }} <el-button @click="loadCells">重试</el-button></div>
          <el-skeleton v-else-if="loadingMatrix" animated :rows="4" />
          <MasteryHeatmap v-else-if="matrix?.rows.length&&columns.length" :matrix="matrix" :nodes="columns"
            v-model:offset="matrixOffset" @open="show" @page="matrixPage=$event"/>
          <div v-else class="note">{{ !columns.length?'该章节暂无知识点':'暂无匹配的学生' }}</div>
        </template>
        <template v-else-if="tab==='chapters'">
          <div class="filter"><strong>章节得分区间</strong></div>
          <div class="chapter-list">
            <button v-for="c in board.chapters" :key="c.id" :title="c.name" @click="inside(c.id)">
              <span>{{ c.name }}</span>
              <span class="bar"><i :style="{width:percentage(c.stats.average??0),background:levels[c.stats.level].color}" /></span>
              <strong>{{ c.stats.valid?percentage(c.stats.average):'暂无数据' }}</strong>
              <span>{{ c.stats.questionCount }} 题 · {{ c.stats.taskCount }} 次考核</span><span>查看知识点</span>
            </button>
          </div>
        </template>
        <template v-else>
          <div class="filter">
            <strong v-if="tab==='weak'">薄弱 {{ weak.filter(n=>n.stats.weak).length }} 个 · 待复核 {{ weak.filter(n=>!n.stats.weak).length }} 个</strong>
            <strong v-else>已考查 {{ measured.length }} / {{ topics.length }} 个</strong>
            <span v-if="limited.length">样本较少 {{ limited.length }} 个</span>
            <el-popover placement="bottom-start" :width="300" trigger="click" title="得分率计算">
              <template #reference><el-button link>统计说明</el-button></template>
              <div>{{ individual?'个人得分率为实际得分占满分的百分比。':'平均得分率取有效学生的个人得分率均值。整体得分率为合计得分占总满分的百分比。' }}</div>
              <p v-if="tab==='weak'">
                {{ individual?'至少两次考核、两个不同题号，且个人得分率低于 60%。':'至少两次考核、两个不同题号，有效人数至少 3 人且覆盖半数学生。班级平均低于 60% 或半数以上有效学生未达 60%。' }}
              </p>
            </el-popover>
            <el-input v-model="name" clearable placeholder="搜索知识点或编码" />
            <el-select v-if="tab!=='weak'" v-model="status" aria-label="知识点排序" style="width:164px">
              <el-option label="仅看已考查" value="measured" />
              <el-option label="得分率从低到高" value="low" /><el-option label="得分率从高到低" value="high" />
              <el-option label="按课程顺序" value="all" /><el-option label="有待加强" value="below" />
              <el-option label="样本较少" value="small" /><el-option label="尚未考查" value="missing" />
            </el-select>
          </div>

          <el-table ref="listTable" :class="{ 'list-table':fitList }" scrollbar-always-on
            :height="fitList ? '100%' : undefined" :max-height="fitList === undefined ? '58vh' : undefined"
            :data="sorted.slice((page-1)*10,page*10)" row-key="id"
            :empty-text="tab==='weak'?'暂无薄弱或待复核知识点':status==='measured'&&!measured.length?'尚无考查数据，可切换到按课程顺序查看全部知识点':'暂无符合条件的知识点'">
            <el-table-column label="知识点 / 章节" min-width="160">
              <template #default="{row}">
                <button class="topic-name" @click="show(row.id)">{{ row.name }}</button>
                <span v-if="tab==='weak'" class="sub">{{row.stats.weak?'跨次薄弱':attention(row,individual)}}</span>
                <span class="sub">{{ row.chapter }}{{row.sharedQuestions?' · 多标签题':''}}{{row.distinctQuestions<row.stats.questionCount?' · 重复题号':''}}</span>
              </template>
            </el-table-column>
            <el-table-column label="题数 / 考核" width="94" align="right">
              <template #default="{row}">{{ row.stats.questionCount }} / {{ row.stats.taskCount }} 次</template>
            </el-table-column>
            <el-table-column v-if="!individual" label="人数 / 覆盖率" width="111" align="right">
              <template #default="{row}">{{ row.stats.valid }} / {{ row.stats.total }} <span class="sub">{{ percentage(row.stats.coverage) }}</span></template>
            </el-table-column>
            <el-table-column :label="individual?'个人得分率':'平均得分率'" width="98" align="right">
              <template #default="{row}"><b>{{ percentage(row.stats.average) }}</b><span class="sub" v-if="row.stats.small">{{row.singleTaskAlert?'单次失分':'样本较少'}}</span></template>
            </el-table-column>
            <el-table-column :label="individual?'得分 / 满分':'整体得分率'" width="98" align="right">
              <template #default="{row}">{{ individual?(row.stats.valid?row.stats.score+' / '+row.stats.full:'—'):percentage(row.stats.rate) }}</template>
            </el-table-column>
            <el-table-column v-if="tab==='weak'" label="判断依据" min-width="166">
              <template #default="{row}">{{ row.stats.weak ? row.advice : attention(row,individual) + '，建议换题核对' }}</template>
            </el-table-column>
            <el-table-column v-else-if="individual" label="得分区间" width="130" align="center">
              <template #default="{row}">
                <span class="grade"><i :style="{background:levels[row.stats.level as keyof typeof levels].color}"/>{{ levels[row.stats.level as keyof typeof levels].title }}</span>
              </template>
            </el-table-column>
            <el-table-column v-else label="得分分布" min-width="163">
              <template #default="{row}">
                <div class="bands" :title="breakdown(row.stats)">
                  <span v-for="(part,i) in bands(row.stats)" :key="i" :style="{background:part.color,flexGrow:part.n}" />
                </div>
                <span class="sub">{{ row.stats.weakCount }} 人有待加强 · {{ row.stats.noData }} 人暂无数据</span>
              </template>
            </el-table-column>
            <el-table-column width="66" fixed="right" align="right" label="操作">
              <template #default="{row}"><el-button type="primary" link @click="show(row.id)">详情</el-button></template>
            </el-table-column>
          </el-table>
          <div class="footer" style="justify-content:flex-end">

            <el-pagination size="small" layout="total, prev,pager,next" :pager-count="5" :total="sorted.length" :page-size="10" v-model:current-page="page" />
          </div>
        </template>
        <p v-if="board.omitted || board.unlinked" class="rule">
          有 {{ board.omitted }} 份答卷缺少可核实的逐题成绩，{{ board.unlinked }} 条作答缺少有效知识点，未纳入分析。
        </p>
        <MasteryDrill v-if="drill" :data="board" :scope="scope" :personal="personal"
          :node-id="drill.id" :learner="drill.learner" @close="drill=undefined" />
      </template>
    </template>
  </section>
</template>

<style scoped>
.mastery { color:#304c57; line-height:1.5; font-size:14px; min-width:0; background:white;
  font-variant-numeric:tabular-nums; container-type:inline-size; }
.actions,.filter,.legend,nav,.footer { display:flex; align-items:center; gap:10px; flex-wrap:wrap; }
.actions { padding-bottom:12px; border-bottom:1px solid #dce8e8; }
nav { margin-right:auto; gap:4px; }
nav button,.topic-name,.chapter-list button { border:0; background:none; font:inherit; line-height:1.5; color:#475f6c; cursor:pointer; }
nav button { padding:6px 10px; border-radius:5px; }
nav button[aria-pressed=true],nav button:hover { background:#e4f3ef; color:#096e62; font-weight:600; }
.actions .el-select { width:176px; }
.audience { display:flex; align-items:center; gap:10px; flex-wrap:wrap; }
.solo .audience { margin-right:auto; }
.actions .student-choice { width:222px; }
.actions :deep(.el-select__input:focus-visible) { outline:none; }
.actions :deep(.el-select__wrapper:focus-within) { box-shadow:0 0 0 2px var(--el-color-primary) inset; }
.filter { margin:16px 0 12px; }
.filter strong { font-size:15px; }
.filter>span,.legend,.footer,.rule,.sub { font-size:13px; color:#607681; font-weight:400; }
.filter .el-input { margin-left:auto; width:210px; }
.sub { display:block; margin-top:2px; font-size:12px; }
.topic-name { padding:0; color:#08776b; font-weight:600; text-align:left; }
.topic-name:hover { text-decoration:underline; }
.legend { gap:18px; margin:12px 0; }
.legend i,.grade i { display:inline-block; border-radius:2px; width:11px; height:11px; margin-right:6px; }
.grade { font-size:13px; }
.rule { background:#f4f8f8; padding:10px 14px; border-radius:6px; margin:12px 0; }
.footer { justify-content:space-between; margin-top:12px; }
.note { text-align:center; padding:48px; color:#627780; }
.bands,.bar { background:#e9eef1; overflow:hidden; height:9px; border-radius:3px; display:flex; }
.bands span { flex-basis:0; }
.chapter-list button { padding:12px 8px; width:100%; text-align:left; display:grid; grid-template-columns:minmax(160px,28%) 1fr 88px 140px 78px;
  align-items:center; border-bottom:1px solid #e5edef; gap:16px; }
.chapter-list button:hover { background:#f5fafa; }
.chapter-list span:last-child { color:#08776b; text-align:right; }
.chapter-list strong { text-align:right; }
.chapter-list span:nth-child(4) { color:#607681; font-size:13px; text-align:right; }
.solo { padding:16px 20px; border:1px solid #dce8e8; border-radius:10px; }
.solo .actions { justify-content:flex-end; }
@container (max-width:780px) {
  .chapter-list button { grid-template-columns: minmax(130px,33%) 1fr 72px 75px; gap:10px; }
  .chapter-list span:nth-child(4) { display:none; }
}
</style>
