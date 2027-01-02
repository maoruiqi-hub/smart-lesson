<script setup lang="ts">
import InfoPanel from '../shared/InfoPanel.vue'
import { computed, onMounted, ref } from 'vue'
import { axes,codes,read,type Scale,type Rubric } from '../../api/grading'
import KnowledgeTagInput from './KnowledgeTagInput.vue'
const model=defineModel<Rubric>({required:true})
defineProps<{questions?:{id:number;stem:string;maxScore:number}[];scope?:boolean}>()
const templates=ref<Record<string,Scale>>({})
onMounted(async()=>{try{templates.value=await read('/api/grading/templates')}catch{templates.value={}}})
const total=computed(()=>codes.reduce((n,k)=>n+Number(model.value.weights[k]||0),0))
function change(template:string){
  const weights=templates.value[template]
  if(weights)model.value.weights={...weights}
}
function remove(id:number,i:number){
  const points=model.value.points[id]!
  points.splice(i,1)
  if(!points.length)delete model.value.points[id]
}
function pointTotalMismatch(id:number,maxScore:number){
  const points=model.value.points[id]
  if(!points?.length)return false
  return points.reduce((sum,pt)=>sum+Math.round((pt.maxScore||0)*100),0)!==Math.round(maxScore*100)
}
</script>
<template>
  <section class="rubric-form">
    <header><strong>{{questions?'主观题评分标准':'报告评分标准'}}</strong><el-switch v-model="model.enabled" active-text="允许辅助批改"/></header>
    <template v-if="!questions">
      <div class="preset editor-grid"><el-select v-model="model.template" aria-label="评分模板" @change="change">
        <el-option v-for="(_,name) in templates" :key="name" :value="name"/><el-option value="自定义"/>
      </el-select><b v-if="total!==100" class="warn" role="alert">权重合计 {{total}}%，应为 100%</b></div>
      <div class="weights"><label v-for="k in codes" :key="k">{{axes[k]}} %
        <el-input-number v-model="model.weights[k]" :aria-label="axes[k]+'权重'" :controls="false" :min="0" :max="100" :precision="0" @change="model.template='自定义'"/>
      </label></div>
      <template v-if="scope"><strong>考查知识点</strong>　留空沿用任务知识点
        <KnowledgeTagInput v-model="model.knowledgeNodeIds" compact active-only/>
      </template>
    </template>
    <article v-for="q in questions" :key="q.id">
      <header><strong>{{q.stem.slice(0,55)}} · {{q.maxScore}} 分</strong><el-button text type="primary" @click="(model.points[q.id]??=[]).push({name:'',maxScore:1})">添加得分点</el-button></header>
      <span v-if="pointTotalMismatch(q.id,q.maxScore)" class="warn" role="alert">得分点合计应为 {{q.maxScore}} 分</span>
      <small v-else>不设置时按题目参考答案提出建议，各点满分之和须等于本题满分。</small>
      <div v-for="(pt,i) in model.points[q.id]" :key="i" class="point"><el-input v-model="pt.name" maxlength="80" placeholder="得分点名称"/><el-input-number v-model="pt.maxScore" :controls="false" :min="0.01" :max="q.maxScore" :precision="2"/><el-button text @click="remove(q.id,i)">删除</el-button></div>
    </article>
    <InfoPanel><template #title>评分要求、参考内容与扣分说明</template>
      <label>任务批改要求<el-input type="textarea" v-model="model.requirements" maxlength="2500" placeholder="适用于本任务的所有提交"/></label>
      <label>参考内容<el-input type="textarea" v-model="model.reference" maxlength="2500" placeholder="仅供评阅时对照"/></label>
      <label>扣分说明<el-input type="textarea" v-model="model.deductions" maxlength="2500"/></label>
    </InfoPanel>
  </section>
</template>
<style scoped>
.rubric-form{color:#20363e;font-size:14px;line-height:1.6}
.preset.editor-grid{align-items:center}
.preset b{color:var(--el-color-primary);text-align:right}
.preset{margin:var(--editor-gap) 0}
.weights{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:var(--editor-gap);margin-bottom:12px}
.weights label{display:grid;align-content:space-between;gap:6px;margin:0;font-size:13px}
@container editor (max-width: 500px) {
  .weights{grid-template-columns:repeat(2,minmax(0,1fr))}
  .preset.editor-grid{grid-template-columns:minmax(0,1fr) auto}
}
header,.point{display:flex;align-items:center;justify-content:space-between;gap:10px}
header{flex-wrap:wrap}
header strong{font-size:16px}
.weights .el-input-number{width:100%}.point .el-input-number{width:85px;flex:none}.point>.el-input{min-width:0}label{display:grid;gap:6px;margin-top:12px}.point{margin-top:7px}.preset .warn{color:#a5380e}article{padding:10px 0}
@media(max-width:520px){.point{flex-wrap:wrap}}
</style>
