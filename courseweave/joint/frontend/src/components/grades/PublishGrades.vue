<script setup lang="ts">
import { taskTitle } from '../../utils/taskTitle'
import ContextNote from '../shared/ContextNote.vue'
import InfoPanel from '../shared/InfoPanel.vue'
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { teaching } from '../../stores/teaching'
import { preflight, publish, errorText, type PublicationCheck, type MissingPolicy } from '../../api/gradeActions'

const targets = defineModel<number[]>({ required:true })
const emit = defineEmits<{ published:[] }>()
const open = computed({get:()=>targets.value.length>0,set:(value:boolean)=>{if (!value) targets.value=[]}})
const rows = ref<PublicationCheck[]>([])
const loading=ref(false),saving=ref(false),error=ref('')
const policy=ref<MissingPolicy>()
const omitted=computed(()=>rows.value.reduce((sum,r)=>sum+(r.published?0:r.missing),0))
const blocked=computed(()=>rows.value.some(row=>row.problems.length || row.pending>0))
const className=(classId:number)=>teaching.classes.find(c=>c.id===classId)?.className || '教学班 #'+classId
let epoch=0
async function load() {
  const ticket=++epoch
  rows.value=[]
  policy.value=undefined
  error.value=''
  if(!open.value) return
  loading.value=true
  try {
    const result=await preflight(targets.value)
    if (ticket!==epoch) return
    if (!targets.value.every(id=>result.some(item=>item.taskId===id))) throw new Error('任务已变更，请刷新后再试。')
    rows.value=result
  } catch(e) { if(ticket===epoch) error.value=errorText(e) }
  finally { if(ticket===epoch) loading.value=false }
}
watch(targets,load,{immediate:true})
async function submit() {
  if(saving.value || loading.value || !rows.value.length || blocked.value || (omitted.value&&!policy.value)) return
  saving.value=true
  error.value=''
  try {
    await publish([...targets.value],policy.value)
    ElMessage.success('成绩已发布，学生可查看本人成绩。')
    open.value=false
    emit('published')
  } catch(e) { error.value=errorText(e) }
  finally {saving.value=false}
}
</script>

<template>
  <el-dialog class="editor-dialog" v-model="open" title="发布成绩" width="min(900px,94vw)" align-center append-to-body
    :show-close="!saving" :close-on-click-modal="false" :close-on-press-escape="!saving">
    <div class="checks">
      <el-skeleton v-if="loading" :rows="4" animated />
      <template v-else-if="rows.length">
        <div class="check-summary">
          <article v-for="r in rows" :key="r.taskId">
            <strong>{{ taskTitle(r.taskTitle) }}</strong>
            <div>{{className(r.classId)}}</div>
            <div class="counts">
              <span>应参加 {{r.expected}}</span><span>已提交 {{r.submitted}}</span>
              <span>已批改 {{r.graded}}</span><span :class="{warn:r.pending}">待批改 {{r.pending}}</span>
              <span>缺考 / 缺交 {{r.missing}}</span><b>{{r.published?'已发布':'可发布 '+r.publishable}}</b>
            </div>
          </article>
        </div>
        <el-table :data="rows" max-height="315">
          <el-table-column label="教学班 / 任务" min-width="176">
            <template #default="{row}"><strong>{{ taskTitle(row.taskTitle) }}</strong><div>{{ className(row.classId) }}</div></template>
          </el-table-column>
          <el-table-column label="应参加" prop="expected" width="80" align="right"/>
          <el-table-column label="已提交" prop="submitted" width="80" align="right"/>
          <el-table-column label="已批改" prop="graded" width="80" align="right"/>
          <el-table-column label="待批改" width="80" align="right"><template #default="{row}"><span :class="{warn:row.pending}">{{ row.pending }}</span></template></el-table-column>
          <el-table-column label="缺考 / 缺交" prop="missing" width="104" align="right"/>
          <el-table-column label="可发布" width="85" align="right"><template #default="{row}">{{ row.published?'已发布':row.publishable }}</template></el-table-column>
        </el-table>
        <template v-for="r in rows" :key="r.taskId">
          <p v-if="r.problems.length" class="warn">{{ taskTitle(r.taskTitle) }}　{{ r.problems.join('。') }}</p>
          <InfoPanel v-if="!r.published && r.missingStudents.length">
            <template #title>{{ taskTitle(r.taskTitle) }} · {{ r.missingStudents.length }} 名未参加学生</template>
            <ul class="missing-list">
              <li v-for="student in r.missingStudents" :key="student.studentNo">{{student.name}} · {{student.studentNo}}
                <b v-if="student.assignedScore!=null">已录入 {{student.assignedScore}} 分</b>
              </li>
            </ul>
          </InfoPanel>
        </template>
        <el-alert v-if="blocked" type="warning" :closable="false" show-icon title="请先处理上述问题，再重新检查。"/>
        <div v-else-if="omitted" class="choice">
          <strong>请确认 {{ omitted }} 条缺考或缺交记录的计分方式</strong>
          <span>已有手动录入分值的记录保留原分。</span>
          <el-radio-group v-model="policy">
            <el-radio value="ZERO">记为零分，保留缺考或缺交状态</el-radio>
            <el-radio value="EXEMPT">免计入本次考核</el-radio>
          </el-radio-group>
        </div>
        <ContextNote>发布后学生可查看本人成绩与评语。更正已发布的成绩时，需在成绩分析中记录原因。</ContextNote>
      </template>
      <el-alert v-if="error" type="error" :title="error" :closable="false" />
    </div>
    <template #footer>
      <el-button :disabled="saving" @click="open=false">取消</el-button>
      <el-button v-if="error || blocked" :loading="loading" :disabled="saving" @click="load">重新检查</el-button>
      <el-button type="primary" :loading="saving" :disabled="loading || blocked || !rows.length || !!error || !!omitted && !policy || rows.every(r=>r.published)" @click="submit">确认发布</el-button>
    </template>
  </el-dialog>
</template>
<style scoped>
.checks{display:grid;grid-template-columns:minmax(0,1fr);gap:12px;line-height:1.65;color:#54676f}
.check-summary{display:none}
.missing-list{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,205px),1fr));list-style:none;gap:6px;margin:0;padding:0;overflow-wrap:anywhere}
@media(max-width:800px){
  .checks>.el-table{display:none}
  .check-summary{display:grid;gap:10px;overflow-wrap:anywhere}
  .check-summary article{border-radius:12px;background:#f5f8f9;padding:12px}
  .counts{margin-top:8px;display:grid;gap:4px;grid-template-columns:1fr 1fr;font-size:13px}
}
.checks .warn{color:#ad472e;margin:0}
.choice :deep(.el-radio__label){white-space:normal;line-height:1.5}
.choice .el-radio{height:auto;min-height:32px;margin:0 10px 0 0}

.choice{display:grid;gap:5px;background:#f4f8f8;padding:14px;border-radius:7px}
</style>
