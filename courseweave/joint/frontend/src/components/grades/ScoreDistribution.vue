<script setup lang="ts">
import { computed } from 'vue'
import type { ScoreStats } from '../../api/gradebook'
import { scoreColors } from './gradeCharts'
import { pct } from './gradeLabels'
import GradePie from './GradePie.vue'

const props=defineProps<{stats:ScoreStats;task:boolean}>()
const emit=defineEmits<{range:[number,number]}>()
const bins=computed(()=>props.stats.distribution.map((bin,i)=>({
  label:bin.label,value:bin.count,color:scoreColors[i],detail:pct(bin.rate),
})))
function pick(index:number) {
  const bin=props.stats.distribution[index]
  if(bin?.count)emit('range',bin.min,bin.max)
}
</script>
<template>
  <section>
    <h3>{{task?'任务成绩分布':'阶段成绩分布'}} <small>有效成绩 {{stats.count}} 人</small></h3>
    <GradePie v-if="stats.count" :items="bins" unit="人" title="成绩分布" legend editable @pick="pick"/>
    <el-empty v-else description="暂无有效成绩" :image-size="76"/>
  </section>
</template>
<style scoped>
h3{font-size:16px;margin:0 0 10px;font-weight:600}
small{font-weight:400;font-size:13px;color:#536c77;margin-left:6px}
</style>
