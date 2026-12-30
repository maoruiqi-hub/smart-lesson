<script setup lang="ts">
import { computed } from 'vue'
import { type Book, type BookFilter } from '../../api/gradebook'
import GradeTrend from './GradeTrend.vue'
import GradeComparison from './GradeComparison.vue'
import { fmt, pct, dateTime, taskTypes } from './gradeLabels'
const props=defineProps<{book:Book;filters:BookFilter}>()
const emit=defineEmits<{range:[number,number]; task:[number]}>()
const series=computed(()=>{
  const tasks=new Map(props.book.tasks.map(t=>[t.taskId,t]))
  return props.book.trend.map(r=>({...r,taskTitle:r.taskTitle+(tasks.get(r.taskId)?.published?'':'（未发布）')}))
})
</script>
<template>
  <div class="insights">
    <div class="analysis-head">
      <div><span>中位数</span><b>{{fmt(book.stats.median)}}</b></div>
      <div><span>标准差</span><b>{{fmt(book.stats.deviation)}}</b></div>
      <div><span>最高分</span><b>{{fmt(book.stats.highest)}}</b></div>
      <div><span>最低分</span><b>{{fmt(book.stats.lowest)}}</b></div>
    </div>
    <div class="charts">
      <section>
        <h3>{{filters.taskId?'任务成绩分布':'阶段成绩分布'}}</h3>
        <div v-if="book.stats.count" class="bars">
          <button v-for="bin in book.stats.distribution" :key="bin.min" :title="bin.count?'查看该分段学生':undefined" :disabled="!bin.count" @click="emit('range',bin.min,bin.max)">
            <span>{{bin.label}}</span>
            <span class="track"><i :class="{low:bin.min<60}" :style="{width:(bin.rate ?? 0)+'%'}"/></span>
            <span>{{bin.count}} 人</span><span>{{pct(bin.rate)}}</span>
          </button>
        </div>
        <el-empty v-else description="暂无有效成绩" :image-size="86"/>
      </section>
      <section>
        <h3>{{taskTypes[filters.taskType || ''] || '全班'}}成绩趋势<span>已批改 · 百分制</span></h3>
        <GradeTrend :rows="series"/>
      </section>
    </div>
    <h3>任务表现</h3>
    <el-table :data="book.trend" max-height="310" empty-text="暂无可比较的任务成绩">
      <el-table-column label="考核时间" width="157"><template #default="{row}">{{dateTime(row.date)}}</template></el-table-column>
      <el-table-column label="任务名称" min-width="204"><template #default="{row}">
        <el-button link type="primary" @click="emit('task',row.taskId)">{{row.taskTitle}}</el-button>
      </template></el-table-column>
      <el-table-column label="发布状态" width="115"><template #default="{row}">{{book.tasks.find(t=>t.taskId===row.taskId)?.published?'已发布':'未发布'}}</template></el-table-column>
      <el-table-column label="平均分" width="105" align="right"><template #default="{row}">{{fmt(row.average)}}</template></el-table-column>
      <el-table-column label="及格率" width="105" align="right"><template #default="{row}">{{pct(row.passRate)}}</template></el-table-column>
      <el-table-column label="优秀率" width="105" align="right"><template #default="{row}">{{pct(row.excellentRate)}}</template></el-table-column>
    </el-table>
    <GradeComparison :book="book"/>
  </div>
</template>
<style scoped>
.analysis-head{display:flex;gap:28px;align-items:center;padding:3px 0 16px;color:#486069;font-size:14px;flex-wrap:wrap;row-gap:8px}
.analysis-head b{margin-left:12px;font-size:16px;color:#183a38}
.charts{display:grid;grid-template-columns:minmax(330px,.85fr) minmax(410px,1.25fr);gap:28px;border-block:1px solid #e1ebe9;padding:19px 0 9px;margin-bottom:19px}
.charts section{min-width:0}
.charts section+section{padding-left:28px;border-left:1px solid #e0ecea}
.insights h3{font-weight:600;font-size:16px;margin:0 0 8px}
.insights h3 span{color:#546b72;font-size:13px;font-weight:400;margin-left:12px}
.bars{display:grid;gap:10px;margin-top:28px}
.bars button{display:grid;grid-template-columns:68px 1fr 48px 64px;align-items:center;gap:8px;text-align:right;font-size:13px;background:transparent;padding:9px 6px;color:#354f59;border:0;border-radius:5px}
.bars button:not(:disabled):hover{background:#f1f8f6;color:#006354}
.bars button:disabled{cursor:default}
.bars button span:first-child{text-align:left}
.track,.track i{display:block;border-radius:2px;background:#eaf0ef;height:15px}
.track i{background:#298877}
.track i.low{background:#cb7454}
@media(max-width:1100px){.charts{grid-template-columns:1fr}.charts section+section{border-left:0;padding-left:0}}
@container (max-width:620px){
 .charts{grid-template-columns:minmax(0,1fr)}
 .charts section+section{padding-left:0;border-left:0;overflow:auto}
 .bars button{grid-template-columns:56px minmax(18px,1fr) 43px 55px;gap:4px;padding:7px 0;font-size:12px}
 .analysis-head{display:grid;grid-template-columns:1fr 1fr;gap:10px;font-size:13px}
 .analysis-head b{margin-left:4px;font-size:14px}
}
</style>
