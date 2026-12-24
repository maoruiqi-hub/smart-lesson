<template>
  <WrongBook v-if="showMistakes" :course-code="route.params.courseCode" class="academy-panel" />
  <div v-else>
    <section v-if="userRole==='student'" class="challenge-page">
      <div class="challenge-shell">
        <header class="academy-hero">
          <p class="academy-label">魔法学院 · 课程任务</p>
          <h1>任务大厅</h1>
          <p>查看老师布置的任务、截止时间和提交记录。</p>
        </header>

        <div class="academy-stats">
          <div class="academy-panel"><span>全部任务</span><strong>{{ challengeStats.total }}</strong></div>
          <div class="academy-panel"><span>待完成</span><strong>{{ challengeStats.pending }}</strong></div>
          <div class="academy-panel"><span>已完成</span><strong>{{ challengeStats.completed }}</strong></div>
        </div>

        <section class="challenge-toolbar">
          <div>
            <p class="academy-label">QUEST BOARD</p>
            <h2>老师的任务</h2>
          </div>
          <el-select v-model="filters.taskType" clearable placeholder="全部类型" class="challenge-filter" @change="loadTasks">
            <el-option label="全部类型" value="" />
            <el-option label="编程作业" value="编程作业" />
            <el-option label="实验报告" value="实验报告" />
            <el-option label="课堂测验" value="课堂测验" />
            <el-option label="章节作业" value="章节作业" />
            <el-option label="测验套题" value="quiz" />
          </el-select>
        </section>

        <div v-loading="loading" class="challenge-content" element-loading-text="正在加载任务…">
          <div v-if="!loading && !tasks.length" class="challenge-empty academy-panel">
            <img src="../student/tower/art/owl.webp" alt="" />
            <h3>暂时没有课程任务</h3>
            <p>老师发布新任务后，它会出现在这里。</p>
          </div>
          <div v-else class="academy-grid">
            <article v-for="task in tasks" :key="task.taskNo" class="challenge-card academy-panel" :class="challengeStatus(task)">
              <div class="challenge-card-top">
                <span class="challenge-type">{{ taskTypeLabel(task.taskType) }}</span>
                <span class="challenge-status">{{ challengeStatusLabel(task) }}</span>
              </div>

              <h3>{{ task.taskName || task.description || '未命名任务' }}</h3>
              <p class="challenge-description">{{ task.description || '老师暂未填写任务说明。' }}</p>
              <div class="challenge-meta">
                <span>⌛ {{ task.deadline || '不限时' }}</span>
                <span>✦ {{ task.score || 0 }} 分</span>
              </div>
              <el-button class="challenge-action academy-button" :disabled="task.status==='closed'" @click="openChallenge(task)">
                {{ challengeActionLabel(task) }} <span>→</span>
              </el-button>
            </article>
          </div>
        </div>
      </div>
    </section>

    <!-- 筛选栏 -->
    <el-card v-if="userRole!=='student'" style="margin-bottom:16px">
      <el-form :inline="true">
        <el-form-item label="任务类型">
          <el-select v-model="filters.taskType" clearable placeholder="全部类型" style="width:140px" @change="loadTasks">
            <el-option label="编程作业" value="编程作业" />
            <el-option label="实验报告" value="实验报告" />
            <el-option label="课堂测验" value="课堂测验" />
            <el-option label="章节作业" value="章节作业" />
            <el-option label="视频观看" value="video" />
            <el-option label="PPT阅读" value="reading" />
            <el-option label="课程报告" value="课程报告" />
            <el-option label="实践项目" value="实践项目" />
            <el-option label="测验套题" value="quiz" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="userRole!=='student'" label="状态">
          <el-select v-model="filters.status" clearable placeholder="全部状态" style="width:120px" @change="loadTasks">
            <el-option label="草稿" value="draft" />
            <el-option label="已发布" value="published" />
            <el-option label="已关闭" value="closed" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="loadTasks">筛选</el-button>
          <el-button @click="filters={}; loadTasks()">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 学生端：按学生视角展示任务状态 -->
    <el-table v-if="userRole!=='student'" :data="tasks" style="width:100%" v-loading="loading" element-loading-text="正在加载任务..." empty-text="暂无任务">
      <el-table-column prop="taskNo" label="编号" width="70" />
      <el-table-column prop="taskName" label="任务名称" min-width="140" />
      <el-table-column prop="taskType" label="类型" width="100" />
      <el-table-column prop="description" label="任务说明" min-width="200" show-overflow-tooltip />
      <el-table-column prop="deadline" label="截止时间" width="170" />
      <el-table-column prop="submitMethod" label="提交方式" width="100" />
      <el-table-column prop="score" label="分值" width="70" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag v-if="row.status==='draft'" type="info">草稿</el-tag>
          <el-tag v-else-if="row.status==='published'" type="success">已发布</el-tag>
          <el-tag v-else-if="row.status==='closed'" type="danger">已关闭</el-tag>
          <el-tag v-else type="info">{{ row.status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="240" fixed="right">
        <template #default="{ row }">
          <el-button size="small" type="primary" @click="$router.push(`/task/${route.params.courseCode}/submit/${row.taskNo}`)">查看提交</el-button>
          <el-button size="small" type="warning" @click="openEditDialog(row)">编辑</el-button>
          <el-dropdown @command="(cmd) => handleStatus(row, cmd)" style="margin-left:4px">
            <el-button size="small">状态 ▾</el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="draft" :disabled="row.status==='draft'">设为草稿</el-dropdown-item>
                <el-dropdown-item command="published" :disabled="row.status==='published'">设为发布</el-dropdown-item>
                <el-dropdown-item command="closed" :disabled="row.status==='closed'">设为关闭</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <el-button size="small" type="danger" @click="doDeleteTask(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-divider v-if="userRole!=='student'" />

    <!-- 教师发布新任务（增强版） -->
    <el-card v-if="userRole!=='student'" header="发布新任务">
      <el-form :model="newTask" label-width="100px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="任务名称" required :error="taskErrors.taskName"><el-input v-model="newTask.taskName" placeholder="如：第一章Python基础作业" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="任务类型" required :error="taskErrors.taskType">
              <el-select v-model="newTask.taskType" style="width:100%">
                <el-option label="章节作业" value="章节作业" />
                <el-option label="编程作业" value="编程作业" />
                <el-option label="课堂测验" value="课堂测验" />
                <el-option label="测验套题" value="quiz" />
                <el-option label="实验报告" value="实验报告" />
                <el-option label="课程报告" value="课程报告" />
                <el-option label="视频观看" value="video" />
                <el-option label="PPT阅读" value="reading" />
                <el-option label="实践项目" value="实践项目" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="任务说明" required :error="taskErrors.description"><el-input v-model="newTask.description" type="textarea" :rows="2" /></el-form-item>
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="截止时间"><el-date-picker v-model="newTask.deadline" type="datetime" placeholder="选择截止时间" format="YYYY-MM-DD HH:mm:ss" value-format="YYYY-MM-DD HH:mm:ss" style="width:100%" /></el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="提交方式" required :error="taskErrors.submitMethod"><el-input v-model="newTask.submitMethod" placeholder="在线提交/文档上传/在线答题" /></el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="分值" required :error="taskErrors.score"><el-input-number v-model="newTask.score" :min="0" :max="100" /></el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="允许逾期"><el-switch v-model="newTask.allowLateBool" /></el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="最大提交次数" :error="taskErrors.maxAttempts"><el-input-number v-model="newTask.maxAttempts" :min="1" :max="10" /></el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="附件格式"><el-input v-model="newTask.attachmentFormats" placeholder=".pdf,.doc,.zip" /></el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="关联章节"><el-input v-model="newTask.lessonNo" placeholder="章节编号" /></el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="关联知识点"><el-input v-model="newTask.knowledgePoints" placeholder='如["函数","循环"]' /></el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="评分规则"><el-input v-model="newTask.gradingRule" placeholder="评分细则" /></el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="初始状态">
              <el-radio-group v-model="newTask.status">
                <el-radio value="draft">草稿</el-radio>
                <el-radio value="published">发布</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="附件"><el-upload :auto-upload="false" :limit="1" :on-change="handleFile">
              <el-button size="small">选择文件</el-button>
            </el-upload></el-form-item>
          </el-col>
        </el-row>
        <el-form-item><el-button type="primary" :loading="publishing" :disabled="publishing" @click="publishTask" size="large">发布任务</el-button></el-form-item>
      </el-form>
    </el-card>

    <!-- 编辑任务弹窗 -->
    <el-dialog v-model="editVisible" title="编辑任务" width="700px">
      <el-form v-if="editTask" :model="editTask" label-width="100px">
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="任务名称"><el-input v-model="editTask.taskName" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="任务类型"><el-input v-model="editTask.taskType" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="任务说明"><el-input v-model="editTask.description" type="textarea" :rows="2" /></el-form-item>
        <el-row :gutter="16">
          <el-col :span="8"><el-form-item label="截止时间"><el-date-picker v-model="editTask.deadline" type="datetime" placeholder="选择截止时间" format="YYYY-MM-DD HH:mm:ss" value-format="YYYY-MM-DD HH:mm:ss" style="width:100%" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="提交方式"><el-input v-model="editTask.submitMethod" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="分值"><el-input-number v-model="editTask.score" :min="0" :max="100" /></el-form-item></el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="8"><el-form-item label="允许逾期"><el-switch v-model="editTask.allowLateBool" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="最大提交次数"><el-input-number v-model="editTask.maxAttempts" :min="1" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="附件格式"><el-input v-model="editTask.attachmentFormats" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="评分规则"><el-input v-model="editTask.gradingRule" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible=false">取消</el-button>
        <el-button type="primary" @click="doEdit">保存修改</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { destination } from '../student/tower/navigation'
import { getCurrentUser, getStudentId } from '../utils/authContext'
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getTaskList, addTask, updateTask, deleteTask as apiDeleteTask, toggleTaskStatus } from '../api'
import WrongBook from './WrongBook.vue'
import { validateTaskForm } from '../utils/taskFormValidation'

const route = useRoute()
const router = useRouter()
const user = getCurrentUser()
const userRole = user.role
const tasks = ref([])
const loading = ref(true)
const filters = reactive({ taskType: '', status: '' })
const file = ref(null)
const publishing = ref(false)
const taskErrors = reactive({})

const newTask = reactive({
  taskName: '', taskType: '', description: '', deadline: '', submitMethod: '', score: 0,
  lessonNo: '', knowledgePoints: '', gradingRule: '', status: 'published',
  allowLateBool: false, maxAttempts: 1, attachmentFormats: ''
})

const editVisible = ref(false)
const editTask = ref(null)


const challengeStats = computed(() => ({
  total: tasks.value.length,
  pending: tasks.value.filter(task => !['completed', 'submitted'].includes(task.studentStatus) && task.status !== 'closed').length,
  completed: tasks.value.filter(task => ['completed', 'submitted'].includes(task.studentStatus)).length
}))

const taskTypeLabel = type => ({
  quiz: '测验套题',
  课堂测验: '课堂测验',
  编程作业: '编程作业',
  实验报告: '实验报告',
  章节作业: '章节作业',
  video: '视频学习',
  reading: '资料阅读'
})[type] || type || '学习任务'

const challengeStatus = task => {
  if (task.status === 'closed') return 'closed'
  if (task.studentStatus === 'completed') return 'completed'
  if (task.studentStatus === 'submitted') return 'submitted'
  if (task.studentStatus === 'overdue') return 'overdue'
  return 'pending'
}

const challengeStatusLabel = task => ({
  closed: '已关闭',
  completed: '已完成',
  submitted: '待批改',
  overdue: '已逾期',
  pending: '待完成'
})[challengeStatus(task)]

const challengeActionLabel = task => {
  if (task.status === 'closed') return '任务已关闭'
  if (['completed', 'submitted'].includes(task.studentStatus)) return '查看记录'
  if (task.taskType === 'quiz' || task.taskType === '课堂测验') return '开始答题'
  return '完成作业'
}

const openChallenge = task => {
  if (task.taskType === 'quiz' || task.taskType === '课堂测验') {
    router.push(destination('quiz', { courseId: route.params.courseCode, taskNo: task.taskNo }))
    return
  }
  router.push(destination('submit', { courseId: route.params.courseCode, taskNo: task.taskNo }))
}

const handleFile = (f) => { file.value = f.raw }

const loadTasks = async () => {
  loading.value = true
  try {
    const res = await getTaskList(route.params.courseCode, {
      taskType: filters.taskType,
      status: userRole === 'student' ? '' : filters.status,
      studentId: userRole === 'student' ? getStudentId(user) : ''
    })
    if (res.data.code === 200) {
      tasks.value = res.data.data
      // 学生端加载每个任务的状态
      if (userRole === 'student') {
        // 简单标注状态（后端可以在list接口中直接提供）
        tasks.value.forEach(t => {
          if (t.status === 'closed') t.studentStatus = 'closed'
          // studentStatus 由后端在列表返回中包含
        })
      }
    } else ElMessage.error(res.data.msg)
  } catch {
    ElMessage.error('任务加载失败')
  } finally { loading.value = false }
}

const showMistakes = userRole === 'student' && route.query.tab === 'mistakes'
if (!showMistakes) onMounted(loadTasks)

const publishTask = async () => {
  if (publishing.value) return
  const validation = validateTaskForm(newTask, { requireTaskName: true })
  Object.keys(taskErrors).forEach(key => delete taskErrors[key])
  Object.assign(taskErrors, validation.errors)
  if (!validation.valid) {
    ElMessage.warning('请修正标红的任务信息')
    return
  }
  const task = validation.normalized
  const fd = new FormData()
  fd.append('courseCode', route.params.courseCode)
  fd.append('taskName', task.taskName)
  fd.append('taskType', task.taskType)
  fd.append('description', task.description)
  fd.append('deadline', task.deadline)
  fd.append('submitMethod', task.submitMethod)
  fd.append('score', String(task.score))
  fd.append('lessonNo', task.lessonNo || '')
  fd.append('knowledgePoints', task.knowledgePoints || '')
  fd.append('gradingRule', task.gradingRule || '')
  fd.append('status', task.status)
  fd.append('allowLate', task.allowLateBool ? '1' : '0')
  fd.append('maxAttempts', String(task.maxAttempts))
  fd.append('attachmentFormats', task.attachmentFormats || '')
  if (file.value) fd.append('file', file.value)

  publishing.value = true
  try {
    const res = await addTask(fd)
    if (res.data.code === 200 && res.data.data) { ElMessage.success('发布成功'); await loadTasks(); resetForm() }
    else ElMessage.error(res.data.msg)
  } catch {
    ElMessage.error('发布失败')
  } finally { publishing.value = false }
}

const resetForm = () => {
  Object.assign(newTask, { taskName: '', taskType: '', description: '', deadline: '', submitMethod: '', score: 0,
    lessonNo: '', knowledgePoints: '', gradingRule: '', status: 'published', allowLateBool: false, maxAttempts: 1, attachmentFormats: '' })
  Object.keys(taskErrors).forEach(key => delete taskErrors[key])
  file.value = null
}

const openEditDialog = (row) => {
  editTask.value = {
    ...row,
    allowLateBool: row.allowLate === 1
  }
  editVisible.value = true
}

const doEdit = async () => {
  const t = editTask.value
  const body = {
    taskName: t.taskName || t.description,
    taskType: t.taskType,
    description: t.description,
    deadline: t.deadline,
    submitMethod: t.submitMethod,
    score: t.score,
    lessonNo: t.lessonNo || null,
    knowledgePoints: t.knowledgePoints || null,
    gradingRule: t.gradingRule || null,
    status: t.status,
    allowLate: t.allowLateBool ? 1 : 0,
    maxAttempts: t.maxAttempts || 1,
    attachmentFormats: t.attachmentFormats || null
  }

  try {
    const res = await updateTask(t.courseCode || route.params.courseCode, t.taskNo, body)
    if (res.data.code === 200) { ElMessage.success('修改成功'); editVisible.value = false; loadTasks() }
    else ElMessage.error(res.data.msg)
  } catch {
    ElMessage.error('修改失败')
  }
}

const handleStatus = async (row, newStatus) => {
  try {
    const res = await toggleTaskStatus(row.courseCode || route.params.courseCode, row.taskNo, newStatus)
    if (res.data.code === 200) { ElMessage.success(res.data.data || '状态已更新'); loadTasks() }
    else ElMessage.error(res.data.msg)
  } catch {
    ElMessage.error('状态更新失败')
  }
}

const doDeleteTask = async (row) => {
  try {
    await ElMessageBox.confirm(
      `确认删除任务「${row.taskName || row.description}」吗？`,
      '删除任务',
      { confirmButtonText: '确认删除', cancelButtonText: '取消', type: 'warning' }
    )
    const res = await apiDeleteTask(row.courseCode || route.params.courseCode, row.taskNo, true)
    if (res.data.code === 200) {
      ElMessage.success('已删除')
      await loadTasks()
    } else {
      ElMessage.error(res.data.msg || '删除失败')
    }
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') {
      console.error('Delete error:', e)
      ElMessage.error('删除失败，请重试')
    }
  }
}
</script>


<style scoped>
.challenge-toolbar,.challenge-card-top,.challenge-meta { display:flex; align-items:center; justify-content:space-between; gap:12px }
.challenge-toolbar { margin:24px 0 16px }
.challenge-toolbar h2,.challenge-toolbar p { margin:4px 0 }
.challenge-filter { width:150px }
.challenge-empty { text-align:center }
.challenge-empty img { width:112px; height:112px; object-fit:contain }
.challenge-status,.challenge-type { font-size:14px; color:#266297; background:#ebf5ff; padding:5px 10px; border-radius:8px }
.completed .challenge-status { color:#187455; background:#e2f8ef }
.challenge-card h3 { margin:20px 0 10px }
.challenge-description,.challenge-meta,.challenge-empty p { color:#526e87; line-height:1.6; margin:0 0 14px }
.challenge-meta { margin-top:auto; font-size:14px }
</style>
