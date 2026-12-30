<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { KnowledgeNodeRecord } from '../../api/knowledge'
import type { MasteryDashboard, MasteryMetric } from '../../api/mastery'
import GraphCanvas from '../teacher/knowledge/GraphCanvas.vue'
import { groupChapters, relationNames, type Relation } from '../teacher/knowledge/graph'
import { levels, masteryHelp, percentage } from './mastery'

const props = defineProps<{ data:MasteryDashboard; chapterId?:number }>()
const emit = defineEmits<{ chapter:[id?:number]; open:[id:number] }>()
const expanded = ref(false)
const focus = ref<number>()
const relations = ref<Relation[]>(Object.keys(relationNames) as Relation[])
function paint(metrics:MasteryMetric[]) {
  return Object.fromEntries(metrics.map(n=>{
    const tone=levels[n.stats.level]
    const label=n.stats.average==null?tone.title:percentage(n.stats.average)+' · '+tone.title
    return [n.id,{...tone,label,hint:masteryHelp(n,props.data.individual)}]
  }))
}
const topics=computed(()=>paint(props.data.nodes))
const chapters=computed(()=>paint(props.data.chapters))
const nodes=computed<KnowledgeNodeRecord[]>(()=>props.data.nodes.map(n=>({
  id:n.id,courseId:props.data.courseId,catalogNodeId:n.chapterId,nodeName:n.name,
  nodeCode:n.code,status:'CONFIRMED',level:1,
})))
const groups=computed(()=>groupChapters(props.data.chapters.map((c,i)=>({
  id:c.id,courseId:props.data.courseId,title:c.name,code:c.code??'',parentId:null,nodeType:'章',published:true,sortOrder:i,
})),nodes.value))
const chapter=computed(()=>props.data.chapters.find(c=>c.id===props.chapterId))
const selected=computed(()=>nodes.value.find(n=>n.id===focus.value))
const visible=computed(()=>selected.value||!chapter.value ? nodes.value : nodes.value.filter(n=>n.catalogNodeId===chapter.value!.id))
function open(id?:number) {
  focus.value=id
  if(id!=null) emit('open',id)
}
function change(id?:number) {
  focus.value=undefined
  emit('chapter',id)
}
function toggle(type:Relation) {
  relations.value=relations.value.includes(type)?relations.value.filter(r=>r!==type):[...relations.value,type]
}
function reset() {
  change()
  relations.value=Object.keys(relationNames) as Relation[]
}
function escape(e:KeyboardEvent) {
  if(e.key==='Escape') expanded.value=false
}
watch(()=>props.chapterId,()=>{ focus.value=undefined })
onMounted(()=>window.addEventListener('keydown',escape))
onBeforeUnmount(()=>window.removeEventListener('keydown',escape))
</script>

<template>
  <section class="mastery-graph" :class="{expanded}">
    <div class="locate">
      <span>{{ data.individual ? data.students[0]?.name : data.className }} · {{ data.individual?'个人得分率':'班级平均得分率' }}</span>
      <el-select :model-value="focus" filterable clearable placeholder="定位知识点" @change="open">
        <el-option v-for="n in data.nodes" :key="n.id" :label="n.name" :value="n.id">
          {{ n.name }} · {{ percentage(n.stats.average) }}
        </el-option>
      </el-select>
      <el-button v-if="selected" @click="open(selected.id)">查看表现</el-button>
    </div>
    <GraphCanvas :nodes="visible" :edges="data.edges" :groups="groups" :chapter="chapter?.name"
      :shading="topics" :chapter-shading="chapters" :selected="selected" :expanded="expanded" :relations="relations"
      course-name="Python编程与数据分析基础" @select="open($event?.id)" @chapter="change"
      @reset="reset" @toggle="toggle" @expand="expanded=!expanded" />
  </section>
</template>

<style scoped>
.mastery-graph { --kg-line:#dbe6e6; display:grid; grid-template-rows:auto minmax(0,1fr); min-width:0;
  height:clamp(485px,60vh,720px); border:1px solid var(--kg-line); border-radius:8px; overflow:hidden; margin-top:12px; background:white; }
.locate { display:flex; gap:12px; align-items:center; padding:9px 13px; border-bottom:1px solid var(--kg-line); font-size:14px; color:#344f5c; }
.locate .el-select { width:220px; }
.locate span { margin-right:auto; font-weight:600; }
.mastery-graph.expanded { position:fixed; inset:12px; height:auto; margin:0; z-index:1100; box-shadow:0 0 0 18px #edf2f3; }
</style>
