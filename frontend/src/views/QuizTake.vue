<template>
  <div v-loading="loading">
    <el-button @click="returnToTasks()" style="margin-bottom:20px">← 返回</el-button>
    <el-result v-if="pageState === 'not_found'" icon="warning" title="测验不存在" :sub-title="pageError || '请检查测验编号是否正确。'">
      <template #extra><el-button type="primary" @click="returnToTasks()">返回任务列表</el-button></template>
    </el-result>
    <el-result v-else-if="pageState === 'forbidden'" icon="warning" title="无权访问该测验" :sub-title="pageError || '该测验未分配给当前学生。'">
      <template #extra><el-button type="primary" @click="returnToTasks()">返回任务列表</el-button></template>
    </el-result>
    <el-result v-else-if="pageState === 'error'" icon="error" title="测验加载失败" :sub-title="pageError || '请稍后重试。'">
      <template #extra><el-button type="primary" @click="loadQuiz">重新加载</el-button></template>
    </el-result>
    <template v-else-if="pageState === 'ready'">
      <h3>{{ task?.description || '测验' }}</h3>
      <el-divider />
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
      <el-button type="success" @click="submitQuiz" :disabled="submitted || submitting || confirming" :loading="submitting" style="width:100%" size="large">{{ submitted ? '已提交' : submitting ? '提交中' : confirming ? '等待确认' : '提交答卷' }}</el-button>
    </el-form>
      <el-empty v-else-if="!loading" description="暂无题目，请联系教师检查测验组卷。" />
    </template>
  </div>
</template>

<script setup>
import { destination } from '../student/tower/navigation'
import { getCourseId } from '../utils/authContext'
import { ref, reactive, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getTaskDetail, getTaskQuestions, getQuestionById, submitTask } from '../api'
import { buildQuizContent, unansweredQuestionIds } from '../utils/quizAnswers'

const route = useRoute()
const router = useRouter()
const returnToTasks = () => getCourseId(route)
  ? router.push(destination('tasks', { courseId:getCourseId(route) }))
  : router.back()
const taskNo = route.params.taskNo
const task = ref(null)
const questions = ref([])
const loading = ref(true)
const pageState = ref('loading')
const pageError = ref('')
const questionError = ref('')
const submitted = ref(false)
const submitting = ref(false)
const confirming = ref(false)
const getAns = reactive({})
const typeLabel = t => ({single:'单选',multi:'多选',fill:'填空',essay:'简答',program:'编程'}[t]||t)

const parseOptions = (options) => {
  if (!options) return []
  try {
    const parsed = JSON.parse(options)
    return Array.isArray(parsed) ? parsed : []
  } catch {
    return []
  }
}

const classifyError = (message) => /未分配|无权限|禁止|权限/.test(message || '') ? 'forbidden' : 'not_found'

const loadQuiz = async () => {
  loading.value = true
  pageState.value = 'loading'
  pageError.value = ''
  questionError.value = ''
  try {
    const tRes = await getTaskDetail(taskNo)
    if (tRes.data.code !== 200 || !tRes.data.data) {
      pageError.value = tRes.data.msg || '测验不存在'
      pageState.value = classifyError(pageError.value)
      return
    }
    task.value = tRes.data.data
    pageState.value = 'ready'
    const tqRes = await getTaskQuestions(taskNo)
    if (tqRes.data.code !== 200) {
      questionError.value = tqRes.data.msg || '题目加载失败，请稍后重试。'
      return
    }
    if (tqRes.data.data?.length) {
      const qRes = await Promise.all(tqRes.data.data.map(tq => getQuestionById(tq.questionId)))
      questions.value = qRes.map(r => r.data.code === 200 ? r.data.data : null).filter(Boolean)
    }
  } catch (error) {
    pageError.value = error?.response?.data?.msg || '测验加载失败，请稍后重试。'
    pageState.value = error?.response?.status === 403 ? 'forbidden' : 'error'
  } finally { loading.value = false }
}

onMounted(loadQuiz)

const submitQuiz = async () => {
  if (submitting.value || confirming.value || submitted.value) return
  const content = buildQuizContent(questions.value, getAns)
  const unanswered = unansweredQuestionIds(content)
  if (unanswered.length === content.length) {
    ElMessage.warning('请至少完成一道题后再提交')
    scrollToQuestion(unanswered[0])
    return
  }
  if (unanswered.length) {
    confirming.value = true
    try {
      await ElMessageBox.confirm(
        `还有 ${unanswered.length} 道题未作答，是否仍要提交？`,
        '确认提交',
        { confirmButtonText: '仍要提交', cancelButtonText: '继续作答', type: 'warning' }
      )
    } catch (reason) {
      if (reason === 'cancel' || reason === 'close') scrollToQuestion(unanswered[0])
      return
    } finally {
      confirming.value = false
    }
  }

  submitting.value = true
  try {
    const fd = new FormData()
    fd.append('taskNo', taskNo)
    fd.append('content', JSON.stringify(content))
    const res = await submitTask(fd)
    if (res.data.code === 200) {
      submitted.value = true
      ElMessage.success('提交成功')
    } else {
      ElMessage.error(res.data.msg || '提交失败，请稍后重试')
    }
  } catch (error) {
    ElMessage.error(error?.response?.data?.msg || '提交失败，请稍后重试')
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
</style>
