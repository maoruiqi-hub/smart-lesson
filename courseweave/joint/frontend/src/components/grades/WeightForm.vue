<script setup lang="ts">
import { watch, computed, ref } from 'vue'
import GradePie from './GradePie.vue'
import { allocation, weightColor } from './gradeCharts'
import { ElMessage } from 'element-plus'
import { Plus, Delete } from '@element-plus/icons-vue'
import { saveWeights, type Weight, type Book } from '../../api/gradebook'
import { errorText } from '../../api/gradeActions'
import { refreshTeaching } from '../../stores/teaching'
import { pct, checkWeights } from './gradeLabels'

const props=defineProps<{book:Book}>()
const emit=defineEmits<{ saved:[book:Book] }>()
const rows=ref<Weight[]>([])
const saving=ref(false),error=ref('')
const result=computed(()=>checkWeights(rows.value))
function fill(weights:Weight[]) {
  rows.value=weights.map(w=>({...w,taskCount:props.book.weights.find(v=>v.label===w.label)?.taskCount || 0}))
  error.value=''
}
watch(()=>props.book,book=>fill(book.weights),{immediate:true})
async function save() {
  if (saving.value || result.value.error) return
  saving.value=true
  error.value=''
  try {
    const data=await saveWeights(props.book.classId,rows.value.map(r=>({label:r.label.trim(),value:r.value})),props.book.version)
    if (data.classId!==props.book.classId) return
    emit('saved',data)
    ElMessage.success('权重已保存')
    try {await refreshTeaching()} catch {ElMessage.warning('配置已保存，教学班信息刷新失败。')}
  } catch(e){error.value=errorText(e)}
  finally{saving.value=false}
}
const dirty=computed(()=>rows.value.length!==props.book.weights.length || rows.value.some((r,i)=>{
  const saved=props.book.weights[i]
  return r.label!==saved?.label || r.value!==saved?.value
}))
const preview=computed(()=>allocation(rows.value))
const assigned=computed(()=>rows.value.reduce((sum,row)=>sum+Math.round((row.value ?? 0)*100),0)/100)
function focusWeight(index:number) {
  const input=controls.value?.querySelectorAll<HTMLInputElement>('.edit-number input')[index]
  input?.select()
  input?.focus()
}
const controls=ref<HTMLElement>()
</script>
<template>
  <section class="weight-editor">
    <div class="sc-head">
      <h2>{{ book.className }}</h2>
      <el-button plain type="primary" :icon="Plus" :disabled="saving || rows.length>=80" @click="rows.push({label:'',value:0})">添加组成</el-button>
    </div>
    <div class="weight-layout">
      <div class="allocation">
        <GradePie class="weight-pie" :items="preview" title="成绩组成" unit="%" editable @pick="focusWeight"/>
        <div class="allocation-total" :class="{invalid:assigned!==100}" aria-live="polite">
          <span>权重合计</span><strong>{{pct(assigned)}}</strong>
        </div>
      </div>
      <div class="settings" ref="controls">
        <el-empty v-if="!rows.length" :image-size="76" description="请添加成绩组成"/>
        <div v-for="(row,i) in rows" :key="i" class="part">
          <div class="part-name">
            <i :style="{background:weightColor(i)}"/>
            <b v-if="row.taskCount">{{ row.label }}</b>
            <el-input v-else v-model="row.label" aria-label="组成名称" maxlength="80" placeholder="组成名称" :disabled="saving"/>
            <span>{{row.taskCount || 0}} 项任务</span>
            <el-button v-if="!row.taskCount" :disabled="saving" link type="danger" :icon="Delete" :aria-label="'删除'+(row.label||'新组成')" @click="rows.splice(i,1)"/>
          </div>
          <div class="adjust" :style="{'--part-color':weightColor(i)}">
            <el-slider :model-value="row.value ?? 0" :min="0" :max="100" :disabled="saving"
              :aria-label="(row.label||'新组成')+'权重滑块'" :format-tooltip="pct"
              @update:model-value="(value:number|number[])=>{if(typeof value==='number') row.value=value}"/>
            <div class="edit-number">
              <el-input-number v-model="row.value" :aria-label="(row.label||'新组成')+'权重'" :precision="2"
                :min="0" :max="100" :disabled="saving" :step="1" controls-position="right"/>
              <span>%</span>
            </div>
          </div>
        </div>
      </div>
    </div>
    <footer>
      <span role="alert">{{ result.error || error }}</span>
      <div class="sc-tools">
        <el-button v-if="dirty" link :disabled="saving" @click="fill(book.weights)">撤销更改</el-button>
        <el-button :disabled="saving" @click="fill(book.defaults)">恢复默认</el-button>
        <el-button type="primary" :loading="saving" :disabled="!!result.error" @click="save">保存配置</el-button>
      </div>
    </footer>
  </section>
</template>
<style scoped>
.weight-editor{min-width:0;container-type:inline-size}
.weight-layout{display:grid;grid-template-columns:minmax(300px,43fr) minmax(350px,57fr);align-items:start;max-width:1420px;margin:26px auto 30px}
.allocation{display:grid;justify-items:center;gap:12px;position:sticky;top:14px;min-width:0}
.allocation .weight-pie{max-width:420px}
.allocation-total{display:flex;align-items:baseline;gap:12px;color:#536970;font-size:14px}
.allocation-total strong{font-size:22px;font-weight:600;color:#183c39}
.settings{padding:10px 6% 6px 9%;border-left:1px solid #e2ebe9;min-width:0}
.part{padding:18px 0}
.part+.part{border-top:1px solid #edf1f2}
.part-name,.edit-number{display:flex;align-items:center;gap:10px}
.part-name i{width:11px;height:11px;border-radius:3px;flex:none}
.part-name b{font-size:15px;font-weight:600;overflow-wrap:anywhere}
.part-name span{color:#5b7178;font-size:13px;white-space:nowrap}
.part-name .el-input{max-width:240px}
.adjust{display:grid;grid-template-columns:minmax(90px,1fr) 128px;align-items:center;gap:32px;margin:12px 0 0 6px}
.adjust .el-slider{--el-slider-main-bg-color:var(--part-color);--el-slider-height:6px;--el-slider-button-size:16px;--el-slider-runway-bg-color:#e9eff0}
.edit-number{font-size:14px;color:#435d66;gap:8px}
.edit-number .el-input-number{width:105px}
footer{display:flex;align-items:center;gap:12px;flex-wrap:wrap;padding-top:18px;border-top:1px solid #e2ebe9}
footer .sc-tools{margin-left:auto}
footer span,.invalid strong{color:#ae4428;font-size:14px}
@container(max-width:900px){
  .settings{padding-inline:7% 1%}
  .allocation .weight-pie{--pie-height:282px}
}
@container(max-width:700px){
  .weight-layout{grid-template-columns:1fr;gap:20px;margin:14px 0}
  .allocation{position:static}
  .allocation .weight-pie{--pie-height:242px}
  .settings{padding:18px 0 0;border-left:none;border-top:1px solid #e2ebe9}
  .adjust{gap:16px;grid-template-columns:1fr 120px}
}
</style>
