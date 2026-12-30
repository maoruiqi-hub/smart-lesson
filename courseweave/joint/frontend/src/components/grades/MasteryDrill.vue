<script setup lang="ts">
import EvidenceBoard from '../teaching/EvidenceBoard.vue'
import PracticeNext from '../teacher/PracticeNext.vue'
import { teaching } from '../../stores/teaching'
import InfoPanel from '../shared/InfoPanel.vue'
import MyVideos from '../video/MyVideos.vue'
import { computed, ref, shallowRef, watch } from 'vue'
import { getMasteryDetail, type MasteryDashboard, type MasteryDetail, type MasteryScope } from '../../api/mastery'
import QuestionPreview from '../shared/QuestionPreview.vue'
import { neighbors } from '../teacher/knowledge/graph'
import { examDate, levels, percentage } from './mastery'

const props = defineProps<{ data:MasteryDashboard; scope:MasteryScope; personal:boolean; nodeId:number; learner?:number }>()
const emit = defineEmits<{ close:[] }>()
const nodeId=ref(props.nodeId)
const learner=ref(props.learner)
const detail=shallowRef<MasteryDetail>()
const stats=computed(()=>detail.value?.node.stats)
const individual=computed(()=>props.data.individual || learner.value!=null)
const canPlan=computed(()=>!props.personal && !individual.value && teaching.classes.some(c=>c.id===props.scope.classId && c.status==='OPEN'))
const practice=ref(false)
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
  practice.value=false
  search.value=''
  wrong.value=false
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
    <div class="drill">
      <el-button v-if="learner && !data.individual" link type="primary" @click="learner=undefined">返回班级表现</el-button>
      <p v-if="error" role="alert">{{ error }} <el-button @click="load">重试</el-button></p>
      <el-skeleton v-else-if="loading" :rows="5" animated />
      <template v-else-if="detail && stats">
        <div class="crumb">{{ individual?detail.students[0]?.student.name:data.className }} · {{ node?.chapter }} · {{ node?.code }}</div>
        <p v-if="detail.description">{{ detail.description }}</p>
        <section class="readings">
          <div><span>{{ individual?'个人得分率':'班级平均得分率' }}</span><b>{{ percentage(stats.average) }}</b></div>
          <div><span>{{ individual?'得分 / 满分':'整体得分率' }}</span><b>{{ individual?(stats.valid?stats.score+' / '+stats.full:'—'):percentage(stats.rate) }}</b></div>
          <div><span>考题 / 考核</span><b>{{ stats.questionCount }} / {{ stats.taskCount }}</b></div>
          <div v-if="!individual"><span>有效 / 全班</span><b>{{ stats.valid }} / {{ stats.total }}</b></div>
        </section>
        <div class="advice">{{ detail.node.advice }}</div>
        <EvidenceBoard v-if="!personal&&!individual" :room="scope.classId" :node="nodeId" :exam="detail.node" :filtered="!!scope.taskId"/>
        <div v-if="canPlan" class="next-actions">
          <el-button type="primary" @click="$router.push({path:'/teacher/assistant',query:{tab:'evidence',classId:scope.classId,taskId:scope.taskId,reteach:nodeId}})">安排 10 分钟补讲</el-button>
          <el-button :aria-expanded="practice" @click="practice=!practice">{{practice?'收起补练':'课后补练'}}</el-button>
        </div>
        <PracticeNext v-if="canPlan && practice" :room="scope.classId" :ids="[nodeId]" :weak="{}" />
        <div class="distribution" v-if="!individual">
          <span v-for="(v,k) in levels" :key="k"><i :style="{background:v.color}"/>{{ v.title }}
            {{ ({ FLUENT:stats.fluent, GOOD:stats.good, BASIC:stats.basic, WEAK:stats.weakCount, NONE:stats.noData })[k] }} 人</span>
        </div>
        <el-tabs v-model="tab">
          <el-tab-pane v-if="!individual" label="学生表现" name="students">
            <el-input v-model="search" clearable placeholder="搜索姓名或学号" style="width:230px;margin-bottom:10px" />
            <el-table :data="rows" max-height="450" empty-text="暂无匹配的学生">
              <el-table-column prop="name" label="姓名" min-width="88" />
              <el-table-column prop="number" label="学号" min-width="120" show-overflow-tooltip />
              <el-table-column label="得分 / 满分" width="110" align="right">
                <template #default="{row}">{{ row.cell?row.cell.score+' / '+row.cell.full:'—' }}</template>
              </el-table-column>
              <el-table-column label="得分率" width="96" align="right">
                <template #default="{row}">{{ percentage(row.cell?.mastery) }}</template>
              </el-table-column>
              <el-table-column label="得分区间" width="110">
                <template #default="{row}">
                  <span v-if="!row.cell">暂无数据</span>
                  <span v-else :class="{weak:row.cell.level==='WEAK'}">{{ levels[row.cell.level as keyof typeof levels].title }}</span>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="88" align="right">
                <template #default="{row}"><el-button v-if="row.cell" link type="primary" @click="learner=row.id">查看答题</el-button></template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
          <el-tab-pane v-if="individual" label="答题记录" name="answers">
            <el-checkbox v-model="wrong">只看失分题</el-checkbox>
            <el-empty v-if="!records.length" :description="wrong?'没有失分题目':'暂无可分析的作答记录'" :image-size="56" />
            <article v-for="item in records" :key="item.attemptId+'-'+item.questionId">
              <header><strong>{{ item.task }} · #{{ item.questionId }}</strong>
                <b :class="{weak:item.score<item.full}">{{ item.score }} / {{ item.full }} 分</b></header>
              <small>{{ examDate(item.time) }} · 答卷 #{{ item.attemptId }}</small>
              <QuestionPreview :stem="item.stem" :options="options(item.optionsJson)"
                :response-label="personal?'我的作答':'学生作答'" :response="answer(item.answer)" :comment="item.comment || '暂无评语'" />
            </article>
          </el-tab-pane>
          <el-tab-pane v-if="!individual" :label="'实际考题（'+detail.questions.length+'）'" name="questions">
            <el-empty v-if="!detail.questions.length" description="暂无考核记录" :image-size="56" />
            <div v-else>
              <InfoPanel v-for="q in detail.questions" :key="q.taskId+'-'+q.questionId">
                <template #title><strong>{{ q.task }} · #{{ q.questionId }}</strong>
                  <span class="question-rate">得分率 {{ percentage(q.stats.rate) }}</span></template>
                <QuestionPreview :stem="q.stem"/>
                <p>有效作答 {{ q.stats.valid }} 人，其中 {{ q.stats.weakCount }} 人得分率低于 60%。合计得分 {{ q.stats.score }} / {{ q.stats.full }}。</p>
              </InfoPanel>
            </div>
          </el-tab-pane>
          <el-tab-pane label="关联知识与资源" name="links">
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
          <el-tab-pane v-if="!personal" :label="'题库关联（'+detail.relatedQuestions.length+'）'" name="bank">
            <p>当前题库关联只用于备课，历史得分按考试快照计算。</p>
            <p v-for="q in detail.relatedQuestions" :key="q.id">#{{ q.id }}　{{ q.name }}</p>
          </el-tab-pane>
        </el-tabs>
      </template>
    </div>
  </el-drawer>
</template>

<style scoped>
:global(.mastery-drill .el-drawer__header) { margin-bottom:0; color:#203c47; padding:20px 22px 4px; }
.drill { color:#294452; font-size:14px; line-height:1.6; font-variant-numeric:tabular-nums; overflow-wrap:anywhere; }
.crumb,small { color:#607581; }
.readings { display:flex; gap:22px; margin:16px 0 12px; padding:16px 0; border-block:1px solid #e2ebed; }
.readings>div { flex:1; display:grid; gap:4px; color:#5e7481; font-size:13px; }
.readings b { color:#193846; font-size:21px; }
.readings>div:first-child b,a { color:#087b6b; }
.next-actions {display:flex;flex-wrap:wrap;gap:8px;margin:12px 0}
.next-actions :deep(.el-button){margin:0}
.advice { padding:10px 14px; background:#f1f7f6; border-radius:6px; }
.distribution { display:flex; gap:14px; flex-wrap:wrap; margin:16px 0 10px; font-size:13px; }
.distribution i { display:inline-block; width:10px; height:10px; border-radius:2px; margin-right:6px; }
article { border-top:1px solid #dae6e8; padding:14px 0; }
article header { display:flex; gap:20px; justify-content:space-between; }
article small { display:block; margin:4px 0 14px; }
.weak { color:#b04725; }
.question-rate { margin-left:auto; margin-right:18px; font-size:13px; }
</style>
