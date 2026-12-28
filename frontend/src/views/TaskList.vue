<template>
  <div>
    <section v-if="userRole==='student'" class="challenge-page" :style="challengePageStyle">
      <div class="challenge-shell">
        <header class="challenge-header">
          <div class="challenge-heading">
            <el-button class="challenge-back" @click="$router.back()">← 返回地图</el-button>
            <p class="challenge-kicker">活动挑战 · 任务大厅</p>
            <h1>今日挑战</h1>
            <p>完成老师布置的任务，收集经验，继续你的爬塔路线。</p>
          </div>
          <img class="challenge-emblem" :src="referenceTokenIcons.magicOrb" alt="" />
        </header>

        <div class="challenge-stats">
          <div><span>全部任务</span><strong>{{ challengeStats.total }}</strong></div>
          <div><span>待完成</span><strong>{{ challengeStats.pending }}</strong></div>
          <div><span>已完成</span><strong>{{ challengeStats.completed }}</strong></div>
        </div>

        <section class="challenge-toolbar">
          <div>
            <p class="challenge-section-kicker">QUEST BOARD</p>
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
          <span v-if="stateFilter" class="challenge-state-filter" data-testid="task-state-filter">
            当前筛选：{{ stateLabel }} · {{ displayTasks.length }} 项
            <el-button size="small" link @click="clearStateFilter">清除筛选</el-button>
          </span>
        </section>

        <div v-loading="loading" class="challenge-content" element-loading-text="正在召集任务...">
          <div v-if="!loading && !displayTasks.length" class="challenge-empty">
            <img :src="referenceTokenIcons.magicOrb" alt="" />
            <template v-if="stateFilter">
              <h3>没有“{{ stateLabel }}”状态的任务</h3>
              <p>当前仅显示 {{ stateLabel }} 筛选结果，可清除筛选查看全部任务。</p>
              <el-button size="small" link @click="clearStateFilter">清除筛选</el-button>
            </template>
            <template v-else>
              <h3>暂时没有活动挑战</h3>
              <p>老师发布新任务后，它会出现在这里。</p>
            </template>
          </div>
          <div v-else class="challenge-grid">
            <article v-for="task in displayTasks" :key="task.taskNo" class="challenge-card" :class="challengeStatus(task)">
              <div class="challenge-card-top">
                <span class="challenge-type">{{ taskTypeLabel(task.taskType) }}</span>
                <span class="challenge-status">{{ challengeStatusLabel(task) }}</span>
              </div>
              <div class="challenge-card-icon"><img :src="referenceTokenIcons.magicOrb" alt="" /></div>
              <h3>{{ task.taskName || task.description || '未命名任务' }}</h3>
              <p class="challenge-description">{{ task.description || '老师暂未填写任务说明。' }}</p>
              <div class="challenge-meta">
                <span>⌛ {{ task.deadline || '不限时' }}</span>
                <span>✦ {{ task.score || 0 }} XP</span>
              </div>
              <el-button class="challenge-action" :disabled="task.status==='closed'" @click="openChallenge(task)">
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
    <el-table v-if="false" :data="tasks" style="width:100%" v-loading="loading" element-loading-text="正在加载任务..." empty-text="暂无任务">
      <el-table-column prop="taskName" label="任务名称" min-width="140" />
      <el-table-column prop="taskType" label="类型" width="100" />
      <el-table-column prop="description" label="任务说明" min-width="200" show-overflow-tooltip />
      <el-table-column prop="deadline" label="截止时间" width="170" />
      <el-table-column prop="submitMethod" label="提交方式" width="100" />
      <el-table-column prop="score" label="分值" width="70" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag v-if="row.status==='closed'" type="info">已关闭</el-tag>
          <el-tag v-else-if="row.studentStatus==='completed'" type="success">已完成</el-tag>
          <el-tag v-else-if="row.studentStatus==='submitted'" type="warning">待批改</el-tag>
          <el-tag v-else-if="row.studentStatus==='overdue'" type="danger">已逾期</el-tag>
          <el-tag v-else type="info">待完成</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="120" fixed="right">
        <template #default="{ row }">
          <el-button v-if="row.taskType==='quiz' || row.taskType==='课堂测验'" size="small" type="primary"
            @click="$router.push(`/quiz/take/${row.taskNo}`)" :disabled="row.status==='closed'">
            {{ row.studentStatus==='completed'||row.studentStatus==='submitted' ? '查看' : '答题' }}
          </el-button>
          <el-button v-else-if="row.taskType==='video'||row.taskType==='reading'" size="small" type="info" disabled>
            自动记录
          </el-button>
          <el-button v-else size="small" type="primary"
            @click="$router.push(`/task/${route.params.courseCode}/submit/${row.taskNo}`)" :disabled="row.status==='closed'">
            {{ row.studentStatus==='completed'||row.studentStatus==='submitted' ? '查看' : '提交' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 教师端：含编辑删除 -->
    <el-table v-else-if="userRole!=='student'" :data="tasks" style="width:100%" v-loading="loading" element-loading-text="正在加载任务..." empty-text="暂无任务">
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

    <el-divider />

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
import { getCurrentUser, getStudentId } from '../utils/authContext'
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getTaskList, getMySubmissions, addTask, updateTask, deleteTask as apiDeleteTask, toggleTaskStatus } from '../api'
import { gameBackgrounds, referenceTokenIcons } from '../data/gameAssetManifest'
import { validateTaskForm } from '../utils/taskFormValidation'
import { TASK_STATE_LABELS, filterTasksByState, normalizeTaskStateFilter, studentTaskState } from '../utils/taskState'

const route = useRoute()
const router = useRouter()
const user = getCurrentUser()
const userRole = user.role
const tasks = ref([])
const loading = ref(true)
const filters = reactive({ taskType: '', status: '' })
const stateFilter = computed(() => normalizeTaskStateFilter(route.query.state))
const stateLabel = computed(() => TASK_STATE_LABELS[stateFilter.value] || '')
const displayTasks = computed(() => userRole === 'student'
  ? filterTasksByState(tasks.value, stateFilter.value)
  : tasks.value)
const clearStateFilter = () => {
  const query = { ...route.query }
  delete query.state
  router.replace({ path: route.path, query })
}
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

const challengePageStyle = computed(() => ({
  backgroundImage: `linear-gradient(180deg, rgba(6, 8, 12, .22), rgba(6, 8, 12, .78)), url(${gameBackgrounds.mapAct1})`
}))

const challengeStats = computed(() => {
  const states = tasks.value.map(task => studentTaskState(task))
  return {
    total: tasks.value.length,
    pending: states.filter(state => !['completed', 'submitted', 'closed'].includes(state)).length,
    completed: states.filter(state => ['completed', 'submitted'].includes(state)).length
  }
})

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
  const state = studentTaskState(task)
  if (state === 'closed') return 'closed'
  if (state === 'completed') return 'completed'
  if (state === 'submitted') return 'submitted'
  if (state === 'overdue') return 'overdue'
  if (state === 'returned') return 'returned'
  return 'pending'
}

const challengeStatusLabel = task => ({
  closed: '已关闭',
  completed: '已完成',
  submitted: '待批改',
  overdue: '已逾期',
  returned: '已退回',
  pending: '待挑战'
})[challengeStatus(task)]

const challengeActionLabel = task => {
  const state = studentTaskState(task)
  if (state === 'closed') return '挑战已关闭'
  if (state === 'returned') return '按反馈修改'
  if (['completed', 'submitted'].includes(state)) return '查看记录'
  if (task.taskType === 'quiz' || task.taskType === '课堂测验') return '开始答题'
  return '完成作业'
}

const openChallenge = task => {
  const state = studentTaskState(task)
  if (['completed', 'submitted'].includes(state)) {
    // 已批改/待批改显示“查看记录”：进入任务详情记录页，避免重新打开可作答的测验页
    router.push({ name: 'TaskDetail', params: { taskNo: task.taskNo }, query: { courseId: route.params.courseCode, from: 'tasks' } })
    return
  }
  if (task.taskType === 'quiz' || task.taskType === '课堂测验') {
    router.push(`/quiz/take/${task.taskNo}`)
    return
  }
  router.push(`/task/${route.params.courseCode}/submit/${task.taskNo}`)
}

const handleFile = (f) => { file.value = f.raw }

const compareSubmission = (a, b) => {
  const attemptDiff = Number(a.attemptNumber || 0) - Number(b.attemptNumber || 0)
  if (attemptDiff !== 0) return attemptDiff
  const timeDiff = String(a.submitTime || '').localeCompare(String(b.submitTime || ''))
  if (timeDiff !== 0) return timeDiff
  return String(a.submissionId || '').localeCompare(String(b.submissionId || ''))
}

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
      // 学生端：任务列表接口只返回任务本体，需要结合本人最新有效提交补全 studentStatus
      if (userRole === 'student') {
        tasks.value.forEach(t => {
          if (t.status === 'closed') t.studentStatus = 'closed'
        })
        try {
          const subRes = await getMySubmissions()
          if (subRes?.data?.code === 200) {
            const latestByTask = new Map()
            for (const sub of subRes.data.data || []) {
              if (!sub || !sub.taskNo) continue
              const status = String(sub.status || '').toLowerCase()
              if (status === 'superseded') continue
              const prev = latestByTask.get(sub.taskNo)
              if (!prev || compareSubmission(sub, prev) > 0) latestByTask.set(sub.taskNo, sub)
            }
            tasks.value.forEach(t => {
              const latest = latestByTask.get(t.taskNo)
              if (!latest) return
              const status = String(latest.status || '').toLowerCase()
              if (status === 'graded') t.studentStatus = 'completed'
              else if (status === 'submitted') t.studentStatus = 'submitted'
              else if (status === 'returned') t.studentStatus = 'returned'
            })
          }
        } catch {
          // 提交状态补充失败不影响任务列表与引导卡片的基本展示
        }
      }
    } else ElMessage.error(res.data.msg)
  } catch {
    ElMessage.error('任务加载失败')
  } finally { loading.value = false }
}

onMounted(loadTasks)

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
.challenge-page {
  min-height: 100vh;
  margin: -20px;
  padding: 32px 28px 48px;
  color: #f8edcf;
  background-position: center;
  background-size: cover;
  background-attachment: fixed;
}

.challenge-shell {
  width: min(1120px, 100%);
  margin: 0 auto;
}

.challenge-header {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 190px;
  padding: 12px 44px 26px;
  border-bottom: 1px solid rgba(232, 184, 91, .3);
}

.challenge-back {
  margin-bottom: 24px;
  border-color: rgba(238, 181, 91, .36);
  color: #f8ebcb;
  background: rgba(255, 255, 255, .08);
}

.challenge-kicker,
.challenge-section-kicker {
  margin: 0 0 8px;
  color: #dfa54f;
  font-size: 12px;
  font-weight: 800;
  letter-spacing: .16em;
}

.challenge-heading h1 {
  margin: 0;
  color: #fff5d6;
  font-family: Georgia, serif;
  font-size: clamp(34px, 5vw, 56px);
  letter-spacing: .08em;
  text-shadow: 0 4px 18px rgba(0, 0, 0, .76);
}

.challenge-heading > p:last-child {
  margin: 10px 0 0;
  color: #dec8a4;
  font-size: 15px;
}

.challenge-emblem {
  width: 150px;
  height: 150px;
  object-fit: contain;
  filter: drop-shadow(0 16px 20px rgba(0, 0, 0, .5));
  opacity: .92;
}

.challenge-stats {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 14px;
  margin: 22px 0 30px;
}

.challenge-stats > div {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  padding: 16px 20px;
  border: 1px solid rgba(232, 184, 91, .26);
  border-radius: 8px;
  background: linear-gradient(180deg, rgba(42, 23, 19, .75), rgba(8, 10, 14, .78));
  box-shadow: 0 12px 30px rgba(0, 0, 0, .28);
}

.challenge-stats span {
  color: #cdb58e;
  font-size: 13px;
}

.challenge-stats strong {
  color: #ffda85;
  font-family: Georgia, serif;
  font-size: 28px;
}

.challenge-toolbar {
  display: flex;
  align-items: end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 18px;
  flex-wrap: wrap;
}

.challenge-toolbar h2 {
  margin: 0;
  color: #fff5d6;
  font-family: Georgia, serif;
  font-size: 26px;
}

.challenge-filter {
  width: 160px;
}

.challenge-state-filter {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 10px;
  border: 1px solid rgba(232, 184, 91, .28);
  border-radius: 999px;
  color: #ffda85;
  font-size: 13px;
}

.challenge-content {
  min-height: 300px;
}

.challenge-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 18px;
}

.challenge-card {
  position: relative;
  min-height: 280px;
  padding: 20px 22px 18px;
  overflow: hidden;
  border: 1px solid rgba(232, 184, 91, .28);
  border-radius: 10px;
  background: linear-gradient(145deg, rgba(55, 29, 21, .9), rgba(9, 11, 15, .9));
  box-shadow: 0 18px 44px rgba(0, 0, 0, .34);
}

.challenge-card::after {
  position: absolute;
  right: -40px;
  bottom: -50px;
  width: 170px;
  height: 170px;
  border: 1px solid rgba(232, 184, 91, .12);
  border-radius: 50%;
  content: '';
  box-shadow: 0 0 0 18px rgba(232, 184, 91, .04), 0 0 0 36px rgba(232, 184, 91, .03);
}

.challenge-card.completed { border-color: rgba(118, 191, 122, .48); }
.challenge-card.submitted { border-color: rgba(232, 184, 91, .62); }
.challenge-card.overdue { border-color: rgba(220, 86, 62, .58); }
.challenge-card.returned { border-color: rgba(242, 165, 139, .58); }
.challenge-card.closed { opacity: .62; }

.challenge-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.challenge-type,
.challenge-status {
  padding: 4px 9px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 800;
}

.challenge-type {
  color: #e9bd6d;
  background: rgba(232, 184, 91, .12);
}

.challenge-status {
  color: #d9c4a2;
  background: rgba(255, 255, 255, .08);
}

.completed .challenge-status { color: #a7d7a9; background: rgba(118, 191, 122, .14); }
.submitted .challenge-status { color: #ffda85; background: rgba(232, 184, 91, .14); }
.overdue .challenge-status { color: #ff9d83; background: rgba(220, 86, 62, .14); }
.returned .challenge-status { color: #f2a58b; background: rgba(242, 165, 139, .14); }

.challenge-card-icon {
  position: absolute;
  top: 42px;
  right: 18px;
  width: 68px;
  height: 68px;
  opacity: .46;
}

.challenge-card-icon img {
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.challenge-card h3 {
  position: relative;
  z-index: 1;
  max-width: calc(100% - 68px);
  margin: 28px 0 8px;
  color: #fff1c9;
  font-family: Georgia, serif;
  font-size: 23px;
}

.challenge-description {
  position: relative;
  z-index: 1;
  min-height: 44px;
  margin: 0;
  color: #cdbb9d;
  line-height: 1.7;
}

.challenge-meta {
  position: relative;
  z-index: 1;
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  margin: 16px 0;
  color: #d9b875;
  font-size: 12px;
}

.challenge-action {
  position: relative;
  z-index: 1;
  width: 100%;
  border-color: #da9a4d;
  color: #fff5d6;
  background: linear-gradient(180deg, #b75b28, #73301f);
}

.challenge-action span {
  margin-left: 8px;
  font-size: 18px;
}

.challenge-empty {
  padding: 70px 20px;
  text-align: center;
  border: 1px dashed rgba(232, 184, 91, .34);
  border-radius: 10px;
  background: rgba(12, 12, 15, .58);
}

.challenge-empty img {
  width: 88px;
  height: 88px;
  object-fit: contain;
  opacity: .7;
}

.challenge-empty h3 {
  margin: 12px 0 8px;
  color: #fff1c9;
  font-family: Georgia, serif;
}

.challenge-empty p { margin: 0; color: #cdbb9d; }

@media (max-width: 760px) {
  .challenge-page { margin: -16px; padding: 20px 16px 36px; }
  .challenge-header { min-height: 150px; padding: 8px 12px 20px; }
  .challenge-emblem { width: 92px; height: 92px; }
  .challenge-heading > p:last-child { max-width: 250px; font-size: 13px; }
  .challenge-stats { gap: 8px; }
  .challenge-stats > div { display: block; padding: 12px; }
  .challenge-stats strong { display: block; margin-top: 4px; }
  .challenge-toolbar { align-items: start; flex-direction: column; }
  .challenge-filter { width: 100%; }
  .challenge-grid { grid-template-columns: 1fr; }
}
</style>
