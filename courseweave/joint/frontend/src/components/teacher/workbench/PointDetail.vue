<script setup lang="ts">
import { computed } from 'vue'
import { ArrowRight, Document, Files, Notebook, Tickets } from '@element-plus/icons-vue'
import type { KnowledgeAssociations } from '../../../api/knowledge'
import type { MasteryMetric } from '../../../api/mastery'
import type { RecentTask } from '../../../api/teacherDashboard'
import type { Row } from '../../../api/teaching'
import { levels, percentage } from '../../grades/mastery'
import ContextNote from '../../shared/ContextNote.vue'
import type { ModuleId } from './habits'

const props = defineProps<{
  point: MasteryMetric
  classId: number
  links?: KnowledgeAssociations
  failed: boolean
  tasks?: RecentTask[]
  lessons: Row[]
}>()
defineEmits<{ retry: []; submissions: [id: number]; visit: [id:ModuleId] }>()
const stats = computed(() => props.point.stats)
const lessonsForPoint = computed(() => props.lessons.filter(row => row.lesson.nodeId === props.point.id))
const tasksForPoint = computed(() => {
  const ids = new Set(props.links?.tasks.map(task => task.id))
  return props.tasks?.filter(task => ids.has(task.id)) ?? []
})
const destinations = computed(() => {
  const knowledgeNodeId = props.point.id
  const query = { knowledgeNodeId, classId:props.classId }
  return [
    { key:'tasks', label:'本班任务', icon:Notebook, to:{path:'/teacher/tasks',query} },
    { key:'resources', label:'教学资源', icon:Files, to:{path:'/teacher/resources',query} },
    { key:'questions', label:'关联题目', icon:Document, to:{path:'/teacher/exams',query:{knowledgeNodeId}} },
    { key:'papers', label:'关联试卷', icon:Tickets, to:{path:'/teacher/exams',query:{knowledgeNodeId,tab:'papers'}} },
  ] as const
})
</script>

<template>
  <section class="detail" aria-label="知识点详情">
    <header>
      <div aria-live="polite">
        <span class="meta">{{point.chapter}}</span>
        <h2>{{point.name}}</h2>
      </div>
      <RouterLink :to="{path:'/teacher/knowledge-graph',query:{knowledgeNodeId:point.id}}" @click="$emit('visit','graph')">
        定位图谱<el-icon><ArrowRight /></el-icon>
      </RouterLink>
    </header>
    <div class="metrics">
      <div><span>平均得分率</span><strong>{{stats.valid ? percentage(stats.average) : '—'}}</strong></div>
      <div><span>有效人数</span><strong>{{stats.valid}} / {{stats.total}}</strong></div>
      <div><span>考核次数</span><strong>{{stats.taskCount}}</strong></div>
      <RouterLink :to="{path:'/teacher/grades', query:{tab:'mastery',classId}}" @click="$emit('visit','grades')">查看学情</RouterLink>
    </div>
    <ContextNote v-if="!stats.valid">本班暂无该知识点的逐题成绩。</ContextNote>
    <ContextNote v-else><strong>{{levels[stats.level].title}}</strong>　{{point.advice}}</ContextNote>
    <nav aria-label="关联教学内容">
      <RouterLink v-for="dest in destinations" :key="dest.key" :to="dest.to"
        @click="$emit('visit',dest.key === 'questions' || dest.key === 'papers' ? 'exams' : dest.key)">
        <el-icon><component :is="dest.icon" /></el-icon>{{dest.label}}
        <b>{{links?.[dest.key].length ?? '—'}}</b>
        <el-icon><ArrowRight /></el-icon>
      </RouterLink>
    </nav>
    <div v-if="failed" class="row" role="alert">关联内容加载失败<el-button @click="$emit('retry')">重新加载</el-button></div>
    <el-skeleton v-else-if="!links" animated :rows="2" />
    <div v-if="lessonsForPoint.length || tasksForPoint.length" class="records">
      <div v-for="row in lessonsForPoint" :key="row.key" class="row">
        <span>{{row.lesson.start.slice(5,16).replace('T',' ')}} · {{row.lesson.title}}</span>
        <RouterLink :to="{path:'/teacher/assistant',query:{tab:'checks',classId,lesson:row.key}}" @click="$emit('visit','prep')">课堂反馈</RouterLink>
      </div>
      <div v-for="task in tasksForPoint" :key="task.id" class="row">
        <span>{{task.title}}<small>{{task.status}} · 已交 {{task.submitted}} / {{task.total}} 人</small></span>
        <el-button link type="primary" @click="$emit('submissions',task.id)">查看提交</el-button>
      </div>
    </div>
  </section>
</template>

<style scoped>
.detail {
  display:flex; flex-direction:column; gap:clamp(12px,1.6vh,16px); background:white; border:1px solid var(--paper-edge);
  border-radius:16px; padding:16px var(--gutter); min-width:0; font-size:14px; overflow-wrap:anywhere; container-type:inline-size;
}
header, .row, .metrics { display:flex; align-items:center; gap:12px; justify-content:space-between }
.meta, .metrics span, small { color:var(--muted); font-size:13px }
h2 { font-size:20px; margin:4px 0 0; line-height:1.45 }
a { text-decoration:none; color:var(--action); font-weight:600; display:inline-flex; align-items:center; gap:5px; white-space:nowrap }
a:hover { text-decoration:underline }
.metrics { flex-wrap:wrap; padding:14px 0; border-block:1px solid var(--rule) }
.metrics strong { display:block; font-size:19px; margin-top:4px; font-variant-numeric:tabular-nums }
nav { display:grid; grid-template-columns:1fr 1fr; gap:10px }
nav a { border:1px solid var(--paper-edge); border-radius:9px; padding:12px; color:#34474f; gap:8px }
nav a:hover { color:var(--action); background:#f3faf8; text-decoration:none }
nav .el-icon { font-size:16px; color:var(--action) }
nav b { margin-left:auto; color:var(--action); font-variant-numeric:tabular-nums }
.records { max-height:240px; overflow:auto }
@container workbench (min-width:771px) {
  .records { contain:size; flex:1 0 76px }
}
.row { padding:10px 0; line-height:1.55; border-top:1px solid var(--rule) }
.row small { display:block; margin-top:3px }
@container(max-width:400px) {
  nav { gap:6px }
  nav a { padding:10px 6px; font-size:13px; gap:4px }
  nav .el-icon:last-child { display:none }
  .metrics strong { font-size:16px }
}
</style>
