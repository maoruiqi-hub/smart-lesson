<script setup lang="ts">
import {computed,ref,watch} from 'vue'
import type {MasteryMetric} from '../../api/mastery'
import {classChecks,classEvidence,classMasteryNodes,coverage,invalidateClassEvidence,targetFor,type ClassEvidence} from './classEvidence'
import {timing,confidenceGroups,followUp,recentEvidence,type CheckSummary} from './checkEvidence'
import InfoPanel from '../shared/InfoPanel.vue'
const props=defineProps<{room:number;node:number;exam?:MasteryMetric;filtered?:boolean;history?:ClassEvidence;checks?:CheckSummary[]}>()
const data=ref<ClassEvidence>(),rows=ref<CheckSummary[]>([]),exam=ref<MasteryMetric>()
const loading=ref(false),failed=ref(false)
let revision=0
async function load(fresh=false){
  const ticket=++revision
  if(fresh)invalidateClassEvidence(props.room)
  failed.value=false;loading.value=true;data.value=undefined;rows.value=[];exam.value=undefined
  try{
    const [history,checks,metric]=await Promise.all([
      props.history??classEvidence(props.room,fresh),props.checks??classChecks(props.room,fresh),
      props.exam??classMasteryNodes(props.room,fresh).then(nodes=>nodes.find(n=>n.id===props.node))
    ])
    if(ticket===revision){data.value=history;rows.value=checks;exam.value=metric}
  }catch{if(ticket===revision)failed.value=true}finally{if(ticket===revision)loading.value=false}
}
watch(()=>[props.room,props.node,props.exam,props.checks,props.history],()=>void load(false),{immediate:true})
const hw=computed(()=>coverage(data.value,props.node))
const check=computed(()=>recentEvidence(rows.value).get(props.node))
const latest=computed(()=>rows.value.filter(r=>r.preview.nodeId===props.node).sort((a,b)=>b.opened.localeCompare(a.opened))[0])
const comparison=computed(()=>latest.value&&followUp(latest.value,rows.value))
const advice=computed(()=>targetFor(props.node,data.value,rows.value))
</script>
<template>
  <section class="sources" aria-label="教学证据">
    <h3>教学证据</h3>
    <el-skeleton v-if="loading" :rows="2" animated/>
    <p v-else-if="failed" role="alert">证据读取失败 <el-button link type="primary" @click="load(true)">重试</el-button></p>
    <template v-else>
      <div class="signals">
        <div><b>{{filtered?'所选考试':'计分考试'}}</b>
          <p v-if="exam?.stats.valid">{{exam.stats.rate}}% 得分率 · {{exam.stats.valid}} / {{exam.stats.total}} 人有效</p>
          <p v-else>无有效成绩</p>
        </div>
        <div><b>作业覆盖</b>
          <p v-if="hw.total">{{hw.correct}} / {{hw.total}} 份正确 · {{hw.weak}} 份需复习 · {{hw.unknown}} 份待核实</p>
          <p v-else>暂无已确认的覆盖记录</p>
          <p v-if="hw.manual" class="gap-note">另有 {{hw.manual}} 份人工已确认作业未关联知识点覆盖</p>
          <p v-else-if="hw.classManual" class="gap-note">本班另有 {{hw.classManual}} 份人工已确认作业未关联知识点覆盖</p>
        </div>
        <div><b>最近有效复测</b>
          <p v-if="check?.retest.submitted">{{check.retest.correct}} / {{check.retest.submitted}} 人答对 · {{check.enrolled-check.retest.submitted}} 人未复测</p>
          <p v-else>尚无复测提交</p>
        </div>
        <div><b>上次复测 → 最新首答</b>
          <p v-if="comparison?.count">可比 {{comparison.count}} 人 · 上次错 {{comparison.missed}} 人，本次转对 {{comparison.improved}} 人</p>
          <p v-else>暂无同人换题对照</p>
        </div>
      </div>
      <p v-if="latest&&timing(latest)">{{timing(latest)}}</p>
      <p class="note">以当前班级名单为准，转班会改变历史人数。考试筛选只作用于考试。跨轮变化不能证明已实施补讲或产生教学效果。</p>
      <InfoPanel v-if="hw.total"><template #title>作业明细与整份报告四维均分</template>
        <p>理解错误 {{hw.error}} · 部分覆盖 {{hw.partial}} · 未覆盖 {{hw.missing}}</p>
        <p>{{hw.dimensions.join(' · ')}}</p>
        <p v-for="item in data?.homework.filter(t=>t.nodes[node])" :key="item.taskId">{{item.title}} · {{coverage({...data!,homework:[item]},node).total}} 份</p>
      </InfoPanel>
      <InfoPanel v-if="latest"><template #title>最新练习 · {{latest.preview.title}}</template>
        <p>未首答 {{latest.enrolled-latest.first.submitted}} 人 · 迟交旧复测未纳入 {{comparison?.late??0}} 人</p>
        <p v-for="g in confidenceGroups(latest.learners)" :key="g.label">{{g.label}} · {{g.people.map(l=>l.name+' #'+l.studentId).join('、')}}</p>
        <p v-if="comparison?.still">两次均错 · {{comparison.still}}</p>
        <p v-if="comparison?.improvedNames">由错转对 · {{comparison.improvedNames}}</p>
        <p v-if="comparison?.slipped">由对转错 · {{comparison.slipped}}</p>
      </InfoPanel>
      <p v-if="advice">补练建议 · {{advice}}</p>
    </template>
  </section>
</template>
<style scoped>
.sources{container-type:inline-size;font-size:13px;line-height:1.6;margin:14px 0;color:#25464a;overflow-wrap:anywhere}
.sources h3{font-size:15px;margin:0 0 8px}
.sources p{margin:3px 0}
.signals{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:1px;border:1px solid #dce9e6;background:#dce9e6;border-radius:10px;overflow:hidden}
.signals>div{background:#f6fbfa;padding:9px 12px}
.signals b{color:#096d62}
.sources .note{margin-top:8px;color:#52676c}
.gap-note{color:#7c5821;font-size:12px}
@container(max-width:380px){.signals{grid-template-columns:1fr}}
</style>
