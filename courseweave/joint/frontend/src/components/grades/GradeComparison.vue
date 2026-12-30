<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { teaching } from '../../stores/teaching'
import { getBook, type Book } from '../../api/gradebook'
import { getMastery, type MasteryMetric } from '../../api/mastery'
import { errorText } from '../../api/gradeActions'
import { fmt, pct, dateTime } from './gradeLabels'

const props=defineProps<{book:Book}>()
const target=ref<number>()
const alternatives=computed(()=>teaching.classes.filter(c=>c.id!==props.book.classId))
const loading=ref(false),error=ref('')
const books=ref<Book[]>([])
const common=ref<Array<{id:number;name:string; first:MasteryMetric; second:MasteryMetric}>>([])
const node=ref<number>()
const selected=computed(()=>common.value.find(v=>v.id===node.value))
const matched=computed(()=>{
  const [a,b]=books.value
  if(!a||!b) return []
  const rows=[a,b].flatMap((book,i)=>book.tasks
    .filter(t=>t.published && t.paperId && t.average!=null && books.value[1-i]!.tasks.some(other=>
      other.paperId===t.paperId && other.average!=null && other.published))
    .map(t=>({...t,className:book.className,semester:book.semester})))
  return rows.sort((x,y)=>x.paperId!-y.paperId!)
})
let epoch=0
async function load(){
  const ticket=++epoch
  books.value=[]
  common.value=[]
  node.value=undefined
  error.value=''
  if(!target.value){loading.value=false;return}
  loading.value=true
  try{
    const ids=[props.book.classId,target.value]
    const [pair,mastery]=await Promise.all([
      Promise.all(ids.map(id=>getBook(id,{pageSize:1}))),
      Promise.all(ids.map(id=>getMastery({classId:id}))),
    ])
    if(ticket!==epoch)return
    books.value=pair
    const other=new Map(mastery[1]!.data.nodes.map(n=>[n.id,n]))
    for(const first of mastery[0]!.data.nodes) {
      const second=other.get(first.id)
      if(second && first.stats.valid && second.stats.valid) common.value.push({id:first.id,name:first.name,first,second})
    }
    node.value=common.value[0]?.id
  }catch(e){if(ticket===epoch)error.value=errorText(e)}
  finally{if(ticket===epoch)loading.value=false}
}
watch([target,()=>props.book.classId],load)
</script>
<template>
  <section v-if="alternatives.length" class="compare">
    <div class="sc-head">
      <h2>教学班对比</h2>
      <el-select v-model="target" placeholder="选择对比教学班" style="width:290px" filterable clearable>
        <el-option v-for="cls in alternatives" :key="cls.id" :value="cls.id" :label="cls.className+' · '+cls.semester"/>
      </el-select>
    </div>
    <p>各班按各自权重核算，建议比较同一试卷或知识点。</p>
    <el-skeleton v-if="loading" :rows="3" animated/>
    <el-alert v-else-if="error" type="error" :title="error" :closable="false"/>
    <template v-else-if="books.length">
      <el-select v-if="common.length" v-model="node" style="width:260px" filterable aria-label="比较相同知识点">
        <el-option v-for="n in common" :key="n.id" :label="n.name" :value="n.id" />
      </el-select>
      <p v-else>暂无两个班均已考查的知识点。</p>
      <el-table :data="books" row-key="classId">
        <el-table-column label="教学班" min-width="178"><template #default="{row}">{{row.className}} · {{row.semester}}</template></el-table-column>
        <el-table-column label="有效人数" prop="stats.count" width="95" align="right"/>
        <el-table-column label="平均分" width="95" align="right"><template #default="{row}">{{fmt(row.stats.average)}}</template></el-table-column>
        <el-table-column label="及格率" width="95" align="right"><template #default="{row}">{{pct(row.stats.passRate)}}</template></el-table-column>
        <el-table-column label="优秀率" width="95" align="right"><template #default="{row}">{{pct(row.stats.excellentRate)}}</template></el-table-column>
        <el-table-column v-if="selected" :label="selected.name+' · 平均得分率'" min-width="158" align="right">
          <template #default="{$index}">{{pct(($index ? selected.second : selected.first).stats.average)}}</template>
        </el-table-column>
      </el-table>
      <h4>同卷考试 · 仅统计已发布成绩</h4>
      <el-table :data="matched" max-height="280" empty-text="暂无两班均已发布的同卷成绩">
        <el-table-column label="试卷编号" prop="paperId" width="102"/>
        <el-table-column label="考试" prop="taskTitle" min-width="180"/>
        <el-table-column label="教学班" min-width="180"><template #default="{row}">{{row.className}} · {{row.semester}}</template></el-table-column>
        <el-table-column label="考试时间" width="162"><template #default="{row}">{{dateTime(row.startAt)}}</template></el-table-column>
        <el-table-column label="均分" width="86" align="right"><template #default="{row}">{{fmt(row.average)}}</template></el-table-column>
        <el-table-column label="及格率" width="96" align="right"><template #default="{row}">{{pct(row.passRate)}}</template></el-table-column>
      </el-table>
    </template>
  </section>
</template>
<style scoped>
.compare{border-top:1px solid #e0e9e8;padding:20px 0 4px;margin-top:20px}
.compare p{font-size:13px;color:#58717a}
.compare .el-table{margin-top:14px}
</style>
