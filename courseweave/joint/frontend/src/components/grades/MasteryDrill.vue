<script setup lang="ts">
import EvidenceBoard from '../teaching/EvidenceBoard.vue'
import PracticeNext from '../teacher/PracticeNext.vue'
import { teaching } from '../../stores/teaching'

import TablePagination from '../TablePagination.vue'
import { useTablePage } from '../../composables/useTablePage'
import { taskTitle } from '../../utils/taskTitle'
import { useListTable } from '../../composables/useListTable'
import MyVideos from '../video/MyVideos.vue'
import { computed, ref, shallowRef, watch } from 'vue'
import { getMasteryDetail, type MasteryDashboard, type MasteryDetail, type MasteryScope } from '../../api/mastery'
import QuestionStem from '../shared/QuestionStem.vue'
import MasteryQuestions from './MasteryQuestions.vue'
import { neighbors } from '../teacher/knowledge/graph'
import { examDate, levels, percentage } from './mastery'

const props = defineProps<{ data:MasteryDashboard; scope:MasteryScope; personal:boolean; nodeId:number; learner?:number; lostOnly?:boolean }>()
const emit = defineEmits<{ close:[] }>()
const nodeId=ref(props.nodeId)
const learner=ref(props.learner)
const detail=shallowRef<MasteryDetail>()
const stats=computed(()=>detail.value?.node.stats)
const individual=computed(()=>props.data.individual || learner.value!=null)
const canPlan=computed(()=>!props.personal && !individual.value && teaching.classes.some(c=>c.id===props.scope.classId && c.status==='OPEN'))
const practice=ref(false)
watch([nodeId,learner],()=>{practice.value=false})
const tab=ref('')
const wrong=ref(false)
const error=ref('')
const loading=ref(false)
const search=ref('')
const node=computed(()=>props.data.nodes.find(n=>n.id===nodeId.value))
const rows=computed(()=>{
  const query=search.value.toLowerCase().trim()
  return (detail.value?.students??[]).filter(s=>(s.student.name+' '+s.student.number).toLowerCase().includes(query))
    .map(s=>({ ...s.student,cell:s.cells[nodeId.value] })).sort((a,b)=>(a.cell?.mastery??101)-(b.cell?.mastery??101))
})
const {page,pageSize,visibleRows}=useTablePage(()=>rows.value)
useListTable(page,pageSize,rows)
const records=computed(()=>detail.value?.answers.filter(q=>!wrong.value||q.score<q.full)??[])
const relations=computed(()=>{
  const {before,after,children,parent,related}=neighbors(nodeId.value,props.data.edges)
  const links=[
    {name:'前置',ids:before},{name:'相关',ids:related},{name:'后续',ids:after},
    {name:'上级',ids:parent},{name:'下级',ids:children},
  ]
  return links.filter(g=>g.ids.length).map(g=>({name:g.name,nodes:props.data.nodes.filter(n=>g.ids.includes(n.id))}))
})
let token=0
async function load() {
  const stamp=++token
  detail.value=undefined
  loading.value=true
  error.value=''
  search.value=''
  wrong.value=!!props.lostOnly
  tab.value=individual.value?'answers':'students'
  try {
    const { data }=await getMasteryDetail(nodeId.value,{...props.scope, studentId:learner.value??props.scope.studentId})
    if(stamp===token) detail.value=data
  } catch(err) {
    if(stamp===token) error.value=err instanceof Error?err.message:'查询失败'
  } finally { if(stamp===token) loading.value=false }
}
watch([nodeId,learner],load,{immediate:true})
function options(raw?:string) {
  if(!raw) return []
  try {
    const value:unknown=JSON.parse(raw)
    return Array.isArray(value)?value.map((v,i)=>{
      const label=String.fromCharCode(65+i)
      return label+'. '+String(v).replace(new RegExp('^'+label+'[.、．)）]\\s*'),'')
    }):[]
  } catch { return [] }
}
function answer(text?:string) {
  if(!text) return '未作答'
  try {
    const raw:unknown=JSON.parse(text)
    if(Array.isArray(raw) && raw.every(s=>typeof s==='string')) return raw.map((v,i)=>'第 '+(i+1)+' 空　'+(v||'未填写')).join('\n')
  } catch { /* The answer is literal text. */ }
  return text
}
function url(raw?:string) {
  if(!raw || !/^\/uploads\/|^https?:\/\//i.test(raw)) return undefined
  if(raw.startsWith('/uploads/')) return (import.meta.env.VITE_API_BASE_URL||'').replace(/\/$/,'')+raw
  return raw
}
</script>

<template>
  <el-drawer :model-value="true" :title="node?.name" size="min(800px,94vw)" append-to-body class="mastery-drill"
    @update:model-value="!$event && emit('close')">
    <div class="drill" :class="{ personal }">
      <el-button v-if="learner && !data.individual" link type="primary" @click="learner=undefined">返回班级表现</el-button>
      <p v-if="error" role="alert">{{ error }} <el-button @click="load">重试</el-button></p>
      <el-skeleton v-else-if="loading" :rows="5" animated />
      <template v-else-if="detail && stats">
        <b v-if="individual && !personal">{{ detail.students[0]?.student.name }}</b>
        <p v-if="detail.description" class="description">{{ detail.description }}</p>
        <section class="readings">
          <div><span>{{ individual?'个人掌握度':'班级平均掌握度' }}</span><b>{{ percentage(stats.average) }}</b></div>
          <div><span>{{ individual?'得分 / 满分':'整体得分率' }}</span><b>{{ individual?(stats.valid?stats.score+' / '+stats.full:'—'):percentage(stats.rate) }}</b></div>
          <div><span>考题 / 考核</span><b>{{ stats.questionCount }} / {{ stats.taskCount }}</b></div>
          <div v-if="!individual"><span>有效 / 全班</span><b>{{ stats.valid }} / {{ stats.total }}</b></div>
        </section>
        <div v-if="individual && (!personal || stats.small)" class="advice">{{ detail.node.advice }}</div>
        <EvidenceBoard v-if="!personal&&!individual" :room="scope.classId" :node="nodeId" :exam="detail.node" :filtered="!!scope.taskId"/>
        <div v-if="canPlan" class="next-actions">
          <el-button type="primary" @click="$router.push({path:'/teacher/assistant',query:{tab:'evidence',classId:scope.classId,taskId:scope.taskId,reteach:nodeId}})">安排 10 分钟补讲</el-button>
          <el-button :aria-expanded="practice" @click="practice=!practice">{{practice?'收起补练':'课后补练'}}</el-button>
        </div>
        <PracticeNext v-if="canPlan && practice" :room="scope.classId" :ids="[nodeId]" :weak="{}" />
        <el-tabs v-model="tab">
          <el-tab-pane v-if="!individual" label="学生表现" name="students">
            <div v-if="detail.node.advice" class="advice">{{ detail.node.advice }}</div>
            <div class="distribution">
              <span v-for="(v,k) in levels" :key="k"><i :style="{background:v.color}"/>{{ v.title }}
                {{ ({ FLUENT:stats.fluent, GOOD:stats.good, BASIC:stats.basic, WEAK:stats.weakCount, NONE:stats.noData })[k] }} 人</span>
            </div>
            <el-input v-model="search" clearable placeholder="搜索姓名或学号" style="width:230px;margin-bottom:10px" />
            <el-table ref="listTable" class="teacher-table" :data="visibleRows" :max-height="pageSize>10?'65vh':undefined" empty-text="暂无匹配的学生">
              <el-table-column prop="name" label="姓名" min-width="88" />
              <el-table-column prop="number" label="学号" min-width="120" show-overflow-tooltip />
              <el-table-column label="得分 / 满分" width="110" align="right">
                <template #default="{row}">{{ row.cell?row.cell.score+' / '+row.cell.full:'—' }}</template>
              </el-table-column>
              <el-table-column label="掌握度" width="96" align="right">
                <template #default="{row}">{{ percentage(row.cell?.mastery) }}</template>
              </el-table-column>
              <el-table-column label="掌握情况" width="110" align="center">
                <template #default="{row}">
                  <el-tag v-if="!row.cell || row.cell.level==='NONE'" type="info" size="small">暂无数据</el-tag>
                  <el-tag v-else size="small" :type="row.cell.level==='WEAK'?'danger':row.cell.level==='BASIC'?'warning':'success'">
                    {{ levels[row.cell.level as keyof typeof levels].title }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="108" align="center" fixed="right">
                <template #default="{row}"><el-button v-if="row.cell" plain size="small" type="primary" @click="learner=row.id">查看答题</el-button></template>
              </el-table-column>
            </el-table>
            <TablePagination v-model:current-page="page" v-model:page-size="pageSize" :total="rows.length"/>
          </el-tab-pane>
          <el-tab-pane v-if="individual" label="答题记录" name="answers">
            <el-checkbox v-model="wrong">只看失分题</el-checkbox>
            <el-empty v-if="!records.length" :description="wrong?'没有失分题目':'暂无可分析的作答记录'" :image-size="56" />
            <article v-for="item in records" :key="item.attemptId+'-'+item.questionId">
              <header><strong>{{ taskTitle(item.task) }}<template v-if="!personal">　#{{ item.questionId }}</template></strong>
                <b :class="{weak:item.score<item.full}">{{ item.score }} / {{ item.full }} 分</b></header>
              <time v-if="personal" :datetime="item.time">{{ examDate(item.time) }}</time>
              <small v-else>{{ examDate(item.time) }} · 答卷 #{{ item.attemptId }}</small>
              <QuestionStem :stem="item.stem"/>
              <div v-for="(opt,i) in options(item.optionsJson)" :key="i" class="option">{{ opt }}</div>
              <section class="response"><span>{{ personal?'我的作答':'学生作答' }}</span><pre>{{ answer(item.answer) }}</pre></section>
              <p v-if="item.comment?.trim()" class="feedback">教师评语　{{ item.comment }}</p>
            </article>
          </el-tab-pane>
          <el-tab-pane v-if="!individual && !personal" name="questions" lazy>
            <template #label>实际考题<span class="tab-extra">（{{ detail.questions.length }}）</span></template>
            <el-empty v-if="!detail.questions.length" description="暂无考核记录" :image-size="56" />
            <MasteryQuestions v-else :items="detail.questions" />
          </el-tab-pane>
          <el-tab-pane name="links">
            <template #label><span :class="{ 'tab-extra': !individual }">关联</span>知识<span :class="{ 'tab-extra': !individual }">与</span>资源</template>
            <p v-if="!relations.length">暂无相关知识点</p>
            <p v-for="group in relations" :key="group.name">{{ group.name }}　
              <el-button v-for="n in group.nodes" :key="n.id" link type="primary" @click="nodeId=n.id">{{ n.name }}</el-button>
            </p>
            <MyVideos v-if="tab==='links'" :class-id="scope.classId" :node-id="nodeId" :teacher="!data.individual" />
            <h4>学习资源</h4>
            <p v-if="!detail.resources.length">暂未关联可用资源</p>
            <p v-for="r in detail.resources" :key="r.id">
              <a v-if="url(r.url)" :href="url(r.url)" target="_blank" rel="noopener noreferrer">{{ r.title }}</a>
              <span v-else>{{ r.title }}</span>
            </p>
          </el-tab-pane>
          <el-tab-pane v-if="!individual && !personal" name="bank" lazy>
            <template #label>题库关联<span class="tab-extra">（{{ detail.relatedQuestions.length }}）</span></template>
            <el-empty v-if="!detail.relatedQuestions.length" description="暂无关联题目" :image-size="56"/>
            <MasteryQuestions v-else :items="detail.relatedQuestions" />
          </el-tab-pane>
        </el-tabs>
      </template>
    </div>
  </el-drawer>
</template>

<style scoped>
.next-actions{display:flex;gap:10px;flex-wrap:wrap;margin:12px 0}
:global(.mastery-drill .el-drawer__header) { margin-bottom:0; color:#203c47; padding:20px 20px 0; }
:global(.mastery-drill .el-drawer__title) { font-size:19px; font-weight:600; }
:global(.mastery-drill .el-drawer__body) { padding-top:12px; }
.drill { color:#294452; font-size:14px; line-height:1.6; font-variant-numeric:tabular-nums; overflow-wrap:anywhere; }
.description { margin:0; }
small { color:#607581; }
.readings { display:flex; gap:22px; margin:16px 0 12px; padding:16px 0; border-block:1px solid #e2ebed; }
.readings>div { flex:1; display:grid; gap:4px; color:#5e7481; font-size:13px; }
.readings b { color:#193846; font-size:21px; }
.readings>div:first-child b,a { color:#087b6b; }
.advice { margin-top:14px; padding:10px 14px; background:#f1f7f6; border-radius:6px; }
.distribution { display:flex; gap:14px; flex-wrap:wrap; margin:16px 0 10px; font-size:13px; }
.distribution i { display:inline-block; width:10px; height:10px; border-radius:2px; margin-right:6px; }
article { border-top:1px solid #dae6e8; padding:14px 0; }
article header { display:flex; gap:20px; justify-content:space-between; }
article small { display:block; margin:4px 0 14px; }
.response { background:#f4f7f8; border-radius:6px; padding:12px; margin-top:14px; }
.response pre,.option { font:14px/1.6 Consolas,monospace; white-space:pre-wrap; margin:4px 0; }
.feedback { color:#536f7a; }
.weak { color:#b04725; }
.drill :deep(.el-tabs__header) { margin-bottom:0; }
@media(max-width:600px) {
  .readings { display:grid; grid-template-columns:1fr 1fr; gap:10px 16px; }
  .distribution { gap:6px 12px; }
}
@media(max-width:540px) {
  .tab-extra { display:none; }
  .drill :deep(.el-tabs__item) { padding-inline:clamp(5px, calc(10vw - 27px), 18px); }
}
.personal time { display:block; color:#52617a; margin:4px 0 12px }
.personal .readings { gap:12px; flex-wrap:wrap }
.personal .readings > div { min-width:100px; font-size:14px }
.personal .readings > div:first-child b { color:#315fda }
.personal .advice { background:#f2f6ff }
.personal article header b { white-space:nowrap }
</style>
