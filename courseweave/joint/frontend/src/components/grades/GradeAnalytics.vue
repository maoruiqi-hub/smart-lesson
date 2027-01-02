<script setup lang="ts">
import TablePagination from '../TablePagination.vue'
import { useTablePage } from '../../composables/useTablePage'
import { taskTitle } from '../../utils/taskTitle'
import { computed } from 'vue'
import { type Book, type BookFilter, type BookTask } from '../../api/gradebook'
import ScoreDistribution from './ScoreDistribution.vue'
import GradeTrend from './GradeTrend.vue'
import GradeComparison from './GradeComparison.vue'
import { submissionRate } from './gradeCharts'
import { fmt, pct, dateTime, taskTypes } from './gradeLabels'
const props=defineProps<{book:Book;filters:BookFilter; tasks:BookTask[]}>()
const emit=defineEmits<{range:[number,number]; task:[number]}>()
const series=computed(()=>{
  const tasks=new Map(props.tasks.map(t=>[t.taskId,t]))
  return props.book.trend.filter(r=>tasks.has(r.taskId)).map(r=>({...r,taskTitle:taskTitle(r.taskTitle)+(tasks.get(r.taskId)?.published?'':'（未发布）')}))
})
const dates=computed(()=>new Map(props.book.trend.map(r=>[r.taskId,r.date])))
const {page:taskPage,pageSize:tasksPerPage,visibleRows:visibleTasks}=useTablePage(()=>props.tasks)
</script>
<template>
  <div class="insights">
    <div class="charts">
      <ScoreDistribution class="analysis-block" :stats="book.stats" :task="!!filters.taskId" @range="(min,max)=>emit('range',min,max)"/>
      <section class="analysis-block">
        <h3>{{taskTypes[filters.taskType || ''] || '全班'}}成绩趋势</h3>
        <GradeTrend :rows="series"/>
      </section>
    </div>
    <dl class="analysis-metrics class-stats">
      <div><dt>平均分</dt><dd>{{fmt(book.stats.average)}}</dd></div>
      <div><dt>最高分</dt><dd>{{fmt(book.stats.highest)}}</dd></div>
      <div><dt>最低分</dt><dd>{{fmt(book.stats.lowest)}}</dd></div>
      <div><dt>中位数</dt><dd>{{fmt(book.stats.median)}}</dd></div>
      <div><dt>及格率</dt><dd>{{pct(book.stats.passRate)}}</dd></div>
      <div><dt>优秀率</dt><dd>{{pct(book.stats.excellentRate)}}</dd></div>
      <div><dt>标准差</dt><dd>{{fmt(book.stats.deviation)}}</dd></div>
      <div><dt>班级人数</dt><dd>{{book.stats.size}}</dd></div>
    </dl>
    <section class="analysis-records">
      <div class="sc-head tasks">
        <h3>任务表现</h3>
      </div>
      <el-table class="teacher-table task-performance" :data="visibleTasks" row-key="taskId" empty-text="暂无符合条件的教学任务">
        <el-table-column label="考核时间" min-width="146"><template #default="{row}">{{dateTime(dates.get(row.taskId) ?? row.startAt)}}</template></el-table-column>
        <el-table-column label="任务名称" min-width="182"><template #default="{row}">
          <el-button link type="primary" class="task-name" @click="emit('task',row.taskId)">{{taskTitle(row.taskTitle)}}</el-button>
        </template></el-table-column>
        <el-table-column label="发布状态" min-width="86" align="center"><template #default="{row}"><el-tag size="small" :type="row.published?'success':'info'">{{row.published?'已发布':'未发布'}}</el-tag></template></el-table-column>
        <el-table-column label="提交率" min-width="78" align="right"><template #default="{row}">{{pct(submissionRate(row))}}</template></el-table-column>
        <el-table-column label="平均分" min-width="78" align="right"><template #default="{row}">{{fmt(row.average)}}</template></el-table-column>
        <el-table-column label="及格率" min-width="78" align="right"><template #default="{row}">{{pct(row.passRate)}}</template></el-table-column>
        <el-table-column label="优秀率" min-width="78" align="right"><template #default="{row}">{{pct(row.excellentRate)}}</template></el-table-column>
      </el-table>
      <TablePagination v-model:current-page="taskPage" v-model:page-size="tasksPerPage" :total="tasks.length" aria-label="任务表现分页"/>
    </section>
    <GradeComparison :book="book"/>
  </div>
</template>
<style scoped>
.insights{container-type:inline-size;display:grid;grid-template-columns:minmax(0,1fr);gap:16px}
.charts{display:grid;grid-template-columns:minmax(0,4fr) minmax(0,5fr);gap:16px;--compact-pie-height:260px}
.class-stats{--metric-columns:8;margin:0;gap:12px}
.class-stats>div{padding:12px 14px}
.class-stats dt{font-size:14px;color:#496165}
.class-stats dd{margin:5px 0 0;font-size:20px;font-weight:600;color:#193e4a}
@container(max-width:1010px){.class-stats{--metric-columns:4}}
@container(max-width:500px){.class-stats{--metric-columns:2}}
.insights .tasks{margin:0;padding:12px 16px}
.insights .task-name{max-width:100%;height:auto;text-align:left;white-space:normal;overflow-wrap:anywhere;line-height:1.55}
.insights h3{font-weight:600;font-size:16px;margin:0}
@container(max-width:860px){
  .insights :deep(.el-table .cell){padding-inline:6px}
}
@container(max-width:920px){
  .charts{grid-template-columns:1fr}
}
</style>
