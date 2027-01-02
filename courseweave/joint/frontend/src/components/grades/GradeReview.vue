<script setup lang="ts">
import { taskTitle } from '../../utils/taskTitle'
import { ref, computed, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { getReview, correctGrade, errorText, type ReviewRef, type ReviewData } from '../../api/gradeActions'
import QuestionStem from '../shared/QuestionStem.vue'
import { dateTime, fmt } from './gradeLabels'

const target = defineModel<(ReviewRef & { name:string })|null>({required:true})
const emit = defineEmits<{ saved:[] }>()
const visible=computed({get:()=>!!target.value,set:v=>{if(!v) target.value=null}})
const review=ref<ReviewData>()
const id=ref<number>()
const busy=ref(false),saving=ref(false),error=ref('')
const score=ref<number>(),reason=ref(''),comment=ref('')
const question=computed(()=>review.value?.questions?.find(q=>q.questionId===id.value))
const maximum=computed(()=>question.value?.maxScore ?? review.value?.totalScore ?? 0)
const original=computed(()=>question.value?.score ?? review.value?.score)
function reset() {
  score.value=original.value
  reason.value=''
  comment.value=(question.value ? question.value.comment : review.value?.comment) || ''
}
let epoch=0
async function load() {
  const ticket=++epoch
  review.value=undefined
  error.value=''
  if(!target.value) return
  busy.value=true
  try {
    const { studentId,taskId }=target.value
    const data = await getReview({taskId,studentId})
    if(ticket!==epoch) return
    review.value=data
    id.value=data.questions?.[0]?.questionId
    reset()
  } catch(e) { if(ticket===epoch)error.value=errorText(e) }
  finally { if(ticket===epoch)busy.value=false }
}
watch(target,load,{immediate:true})
async function save() {
  const row=review.value
  if(!row || saving.value) return
  if(!reason.value.trim()){error.value='请填写更正原因。';return}
  if(score.value==null || !Number.isFinite(score.value) || score.value<0 || score.value>maximum.value){
    error.value='请填写 0 到 '+maximum.value+' 之间的分数。'
    return
  }
  if(row.questions?.length && !question.value){error.value='请选择更正题目。';return}
  saving.value=true
  error.value=''
  try {
    const updated=await correctGrade({taskId:row.taskId,studentId:row.studentId,version:row.version,
      reason:reason.value.trim(),questionId:question.value?.questionId,score:score.value,comment:comment.value})
    review.value=updated
    reset()
    emit('saved')
    ElMessage.success('成绩已更正')
  } catch(e){error.value=errorText(e)}
  finally{saving.value=false}
}
</script>

<template>
  <el-dialog v-model="visible" title="成绩更正" width="min(720px,94vw)" append-to-body align-center
    :close-on-click-modal="false" :close-on-press-escape="!saving" :show-close="!saving">
    <div class="grade-review">
      <el-skeleton v-if="busy" :rows="5" animated />
      <template v-if="review">
        <div class="before"><strong>{{ target?.name }}　{{ taskTitle(review.taskTitle) }}</strong><span>当前总分 {{ review.score }} / {{ review.totalScore }}</span></div>
        <template v-if="review.questions?.length">
          <el-select v-model="id" aria-label="更正题目" :disabled="saving" @change="reset">
            <el-option v-for="(q,i) in review.questions" :key="q.questionId" :value="q.questionId"
              :label="'第 '+(i+1)+' 题 · '+fmt(q.score)+' / '+q.maxScore+' 分　'+q.stem.slice(0,26)" />
          </el-select>
          <section v-if="question" class="evidence">
            <QuestionStem :stem="question.stem"/>
            <p>学生作答　{{ question.answer || '未作答' }}</p>
          </section>
        </template>
        <div class="before"><label>原得分　{{ fmt(original) }} 分</label><label>更正为　
          <el-input-number aria-label="更正后得分" :controls="false" v-model="score" :precision="2" :disabled="saving"/> / {{ maximum }} 分
        </label></div>
        <el-input v-model="reason" placeholder="更正原因（必填）" maxlength="400" show-word-limit :disabled="saving"/>
        <el-input v-model="comment" type="textarea" placeholder="教师评语（随更正发布）" :rows="2" maxlength="1000" :disabled="saving"/>
        <section v-if="review.history?.length">
          <h4>更正历史</h4>
          <div v-for="(h,i) in review.history" :key="i" class="entry">
            <div class="before"><strong>{{ h.questionId ? '题号 #'+h.questionId : '任务得分' }}　{{ h.oldScore }} → {{ h.newScore }}</strong>
            <span>教师 #{{ h.teacherId }}　{{ dateTime(h.changedAt) }}</span></div>{{ h.reason }}
          </div>
        </section>
        <p>确认后将更新正式成绩与相关统计，学生可立即查看。</p>
      </template>
      <el-alert v-if="error" type="error" :title="error" :closable="false"/>
    </div>
    <template #footer>
      <el-button :disabled="saving" @click="visible=false">关闭</el-button>
      <el-button v-if="error" @click="load" :disabled="saving">重新读取</el-button>
      <el-button type="primary" :disabled="!review || busy" :loading="saving" @click="save">确认更正</el-button>
    </template>
  </el-dialog>
</template>
<style scoped>
.grade-review{display:grid;gap:14px;line-height:1.6;max-height:calc(100dvh - 180px);overflow:auto;padding-right:4px}
.grade-review>*{min-width:0}
.grade-review p,.grade-review h4{margin:0}
.before{display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap}
.entry{border-top:1px solid #e0ecea;padding-top:6px;margin-top:6px}
.evidence{background:#f5f8f8;padding:14px;max-height:205px;overflow:auto;overflow-wrap:anywhere}
.evidence p{margin-top:10px;white-space:pre-wrap}
</style>
