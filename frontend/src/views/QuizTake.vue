<template>
  <StudyShell title="正式测验" :course="task?.courseCode">
    <template #summary><router-link :to="{name:'TaskDetail',params:{taskNo},query:context(route)}">← 返回任务详情</router-link></template>
    <div class="page-form" v-loading="loading">

    <el-result v-if="pageState === 'not_found'" icon="warning" title="测验不存在" :sub-title="pageError || '请检查测验编号是否正确。'">
      <template #extra><el-button type="primary" @click="backToTasks">返回任务列表</el-button></template>
    </el-result>
    <el-result v-else-if="pageState === 'forbidden'" icon="warning" title="无权访问该测验" :sub-title="pageError || '该测验未分配给当前学生。'">
      <template #extra><el-button type="primary" @click="backToTasks">返回任务列表</el-button></template>
    </el-result>
    <el-result v-else-if="pageState === 'error'" icon="error" title="测验加载失败" :sub-title="pageError || '请稍后重试。'">
      <template #extra><el-button @click="backToTasks">返回任务列表</el-button><el-button type="primary" @click="loadQuiz">重新加载</el-button></template>
    </el-result>
    <template v-else-if="pageState === 'ready'">
      <p class="st-alert" v-if="expired" role="alert">测验已截止，无法继续交卷。草稿仍保留在当前标签页。</p>

      <div class="st-panel st-stack">
       <div class="st-row spread"><h2>{{task.taskName||'课程测验'}}</h2><span class="st-tag" :class="submitted?'completed':'learning'">{{submitted?'已提交':'共 '+questions.length+' 题'}}</span></div>
       <p>{{task.description}}</p>
       <small>满分 {{task.score??'待定'}} 分 · {{submitted?'已提交本次答卷':'本次为第 '+(task.attempts+1)+' 次作答，最多 '+task.maxAttempts+' 次'}}</small>
       <div v-if="questions.length" class="quiz-index" aria-label="答题进度">
         <span>已答 {{ questions.length - remaining.length }} / {{questions.length}}</span>
         <button v-for="(q,i) of questions" type="button" :key="q.questionId" :class="{answered:!remaining.includes(q.questionId)}" :aria-label="`第 ${i+1} 题，${remaining.includes(q.questionId)?'未答':'已答'}`" @click="scrollToQuestion(q.questionId)">{{i+1}}</button>
       </div>
       <small v-if="questions.length && !submitted">{{draftError || '草稿只保存在当前标签页，交卷后计入课程成绩。'}}</small>
      </div>
      <el-alert v-if="questionError" type="error" :closable="false" show-icon title="题目加载失败" :description="questionError" />
      <el-form v-else-if="questions.length" label-width="60px">
      <el-card v-for="(q, i) in questions" :id="`quiz-question-${q.questionId}`" :key="i" style="margin-bottom:16px">
        <template #header>
          <span><b>{{ i + 1 }}.</b> {{ q.stem }}</span>
          <span style="float:right">
            <el-tag size="small">{{ typeLabel(q.type) }}</el-tag>
            <span style="color:#999;font-size:12px;margin-left:6px">{{ q.score }}分</span>
          </span>
        </template>
        <template v-if="q.type==='single'">
          <el-radio-group v-model="getAns[q.questionId]" class="option-list" :disabled="submitted || submitting">
            <el-radio v-for="(o, j) in parseOptions(q.options)" :key="j" :value="o" class="option-item">{{ o }}</el-radio>
          </el-radio-group>
          <el-alert v-if="!parseOptions(q.options).length" type="warning" show-icon :closable="false" title="该题选项格式异常，请联系教师处理" />
        </template>
        <template v-else-if="q.type==='multi'">
          <el-checkbox-group v-model="getAns[q.questionId]" class="option-list" :disabled="submitted || submitting">
            <el-checkbox v-for="(o, j) in parseOptions(q.options)" :key="j" :value="o" :label="o" class="option-item" />
          </el-checkbox-group>
          <el-alert v-if="!parseOptions(q.options).length" type="warning" show-icon :closable="false" title="该题选项格式异常，请联系教师处理" />
        </template>
        <template v-else-if="q.type==='fill'">
          <el-input v-model="getAns[q.questionId]" placeholder="请输入答案" :disabled="submitted || submitting" />
        </template>
        <template v-else-if="q.type==='essay'||q.type==='program'">
          <el-input v-model="getAns[q.questionId]" type="textarea" :rows="q.type==='program' ? 8 : 4" :placeholder="q.type==='program' ? '请输入代码或解题思路' : '请输入答案'" :disabled="submitted || submitting" />
        </template>
      </el-card>
      <el-button type="primary" @click="submitQuiz" :disabled="expired || submitted || submitting || confirming" :loading="submitting" style="width:100%" size="large">{{ expired ? '已截止' : submitted ? '已提交' : submitting ? '提交中' : confirming ? '等待确认' : '提交答卷' }}</el-button>
    </el-form>
      <el-empty v-else-if="!loading" description="暂无题目，请联系教师检查测验组卷。" />
    </template>
  </div>
</StudyShell>
</template>

<script setup>
import StudyShell from '../student/study/StudyShell.vue'
import { ref, reactive, onMounted, onBeforeUnmount, watch, computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { taskDetail, quizPaper, sendWork, draftKey, stored, reason, context } from '../student/study/api'
import { parseQuestionOptions as parseOptions } from '../utils/answerMatcher'
import { buildQuizContent, unansweredQuestionIds } from '../utils/quizAnswers'

const route = useRoute()
const router = useRouter()
const taskNo = route.params.taskNo
const task = ref(null)
const now = ref(Date.now())
const expired = computed(() => !!task.value?.deadline && !task.value.allowLate && Date.parse(task.value.deadline) <= now.value)
const timer = setInterval(() => { now.value = Date.now() }, 1000)
onBeforeUnmount(() => clearInterval(timer))
const questions = ref([])
const loading = ref(true)
const pageState = ref('loading')
const pageError = ref('')
const questionError = ref('')
const submitted = ref(false)
const submitting = ref(false)
const confirming = ref(false)
const key = draftKey(taskNo,'quiz')
const getAns = reactive(stored(key) || {})
const draftError = ref('')
const remaining = computed(() => unansweredQuestionIds(buildQuizContent(questions.value, getAns)))
watch(getAns, value => {
  if (submitted.value) return
  try {sessionStorage.setItem(key, JSON.stringify(value))}
  catch {draftError.value='此浏览器无法保存草稿，离开前请先交卷。'}
})
const typeLabel = t => ({single:'单选',multi:'多选',fill:'填空',essay:'简答',program:'编程'}[t]||t)


const loadQuiz = async () => {
  loading.value = true
  pageState.value = 'loading'
  pageError.value = ''
  questionError.value = ''
  try {
    task.value = await taskDetail(taskNo)
    if (route.query.courseId && String(task.value.courseCode) !== route.query.courseId) throw new Error('这份测验属于其他课程，请从课程任务重新进入。')
    if (!task.value.canSubmit || !task.value.isQuiz) throw new Error(reason(task.value) || '当前无法答题，请查看任务记录')
    const paper = await quizPaper(taskNo)
    if (!Array.isArray(paper)) throw new Error('未能读取试卷，请重新加载。')
    questions.value = paper
    for (const q of questions.value) if (q.type==='multi' && !Array.isArray(getAns[q.questionId])) getAns[q.questionId]=[]
    pageState.value = 'ready'
  } catch (error) {
    pageError.value = error?.message || '测验加载失败，请稍后重试。'
    pageState.value = error.code === 403 ? 'forbidden' : error.code === 404 ? 'not_found' : 'error'
  } finally { loading.value = false }
}

const backToTasks = () => {
  const courseCode = context(route).courseId
  router.replace(courseCode ? {name:'TaskList',params:{courseCode},query:context(route)} : {name:'CourseList'})
}
onMounted(loadQuiz)

const submitQuiz = async () => {
  if (submitting.value || confirming.value || submitted.value || expired.value) return
  const content = buildQuizContent(questions.value, getAns)
  const unanswered = unansweredQuestionIds(content)
  if (unanswered.length === content.length) {
    ElMessage.warning('请至少完成一道题后再提交')
    scrollToQuestion(unanswered[0])
    return
  }
  confirming.value = true
  try {
    const left = Math.max(0, task.value.maxAttempts - task.value.attempts - 1)
    const summary = unanswered.length ? `还有 ${unanswered.length} 道题未作答。` : `共 ${content.length} 题，已全部作答。`
    await ElMessageBox.confirm(
      `${summary}交卷后还可提交 ${left} 次。`,
      `提交「${task.value.taskName || '课程测验'}」`,
      {confirmButtonText: '确认正式提交', cancelButtonText:'继续作答', type:unanswered.length?'warning':'info', customClass:'study-confirm'}
    )
  } catch {
    if (unanswered.length) scrollToQuestion(unanswered[0])
    return
  } finally {confirming.value = false}

  now.value = Date.now()
  if (expired.value) return ElMessage.warning('测验已截止，草稿已保留。')
  submitting.value = true
  try {
    const fd = new FormData()
    fd.append('taskNo', taskNo)
    fd.append('content', JSON.stringify(content))
    const receipt=await sendWork(fd)
    submitted.value = true
    sessionStorage.removeItem(key)
    await router.replace({name:'TaskDetail',params:{taskNo},query:context(route,{courseId:task.value.courseCode,receipt:String(receipt || '')})})
  } catch (error) {
    ElMessage.error(error.message || '提交失败，草稿已保留')
  } finally {
    submitting.value = false
  }
}

const scrollToQuestion = questionId => {
  if (!questionId) return
  document.getElementById(`quiz-question-${questionId}`)?.scrollIntoView({ behavior: 'smooth', block: 'center' })
}
</script>

<style scoped>
.option-list { display:flex; flex-direction:column; gap:10px; align-items:flex-start; }
.option-item { margin:0; text-align:left; }
.quiz-index {display:flex;align-items:center;gap:8px;flex-wrap:wrap}
.quiz-index button {border:1px solid #cab996;border-radius:6px;color:#704919;min-width:34px;padding:7px 9px;background:#fffdf5;cursor:pointer}
.quiz-index button.answered {background:#1d6657;color:#fff;border-color:#1d6657}
</style>
