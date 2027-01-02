<script setup lang="ts">
import { taskTitle } from '../../utils/taskTitle'
import { computed } from 'vue'
import type { BookTask } from '../../api/gradebook'
import GradePlot from './GradePlot.vue'
import { submissionRate } from './gradeCharts'
import { fmt } from './gradeLabels'

const props=defineProps<{tasks:BookTask[]}>()
const emit=defineEmits<{task:[number]}>()
const rates=computed(()=>props.tasks.map(t=>({
  label:taskTitle(t.taskTitle),value:submissionRate(t),detail:'已提交 '+t.submitted+' / 应参加 '+t.expected+' 人',
})))
const scores=computed(()=>props.tasks.map(t=>({
  label:taskTitle(t.taskTitle),value:t.average,detail:(t.published?'已发布':'未发布')+'　最高 '+fmt(t.highest)+' / 最低 '+fmt(t.lowest),
})))
function pick(index:number){
  const item=props.tasks[index]
  if(item)emit('task',item.taskId)
}
</script>
<template>
  <div class="task-charts">
    <div class="task-panels">
      <section class="analysis-block">
        <h3>任务提交率</h3>
        <GradePlot :items="rates" mode="submitted" title="提交率" @pick="pick"/>
      </section>
      <section class="analysis-block">
        <h3>任务平均得分</h3>
        <GradePlot :items="scores" mode="average" title="平均分" @pick="pick"/>
      </section>
    </div>
  </div>
</template>
<style scoped>
.task-charts{container-type:inline-size;margin-bottom:16px}
.task-panels{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:16px}
h3{font-size:16px;margin:0;font-weight:600}
.task-charts :deep(.el-empty){height:var(--plot-height);padding:0}
@container(max-width:660px){
  .task-panels{grid-template-columns:1fr}
}
</style>
