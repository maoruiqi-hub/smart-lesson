<template>
  <div class="task-detail-page" :style="pageStyle">
    <div class="task-detail-shell">
    <el-button class="detail-back" @click="$router.back()">← 返回活动挑战</el-button>
    <div v-loading="loading" element-loading-text="正在加载任务详情..." style="min-height:200px">
      <el-card v-if="task" class="detail-card">
        <template #header><h3 style="margin:0">{{ task.description || task.taskType }}</h3></template>
        <el-descriptions :column="2" border>
          <el-descriptions-item label="任务编号">{{ task.taskNo }}</el-descriptions-item>
          <el-descriptions-item label="任务类型">{{ task.taskType }}</el-descriptions-item>
          <el-descriptions-item label="截止时间">{{ task.deadline || '不限' }}</el-descriptions-item>
          <el-descriptions-item label="提交方式">{{ task.submitMethod }}</el-descriptions-item>
          <el-descriptions-item label="分值">{{ task.score }}分</el-descriptions-item>
          <el-descriptions-item label="任务说明" :span="2">{{ task.description || '暂无' }}</el-descriptions-item>
          <el-descriptions-item label="附件资源" :span="2">
            <el-link v-if="task.resourceUrl" :href="'/practical-training/' + task.resourceUrl" target="_blank" type="primary">
              📎 {{ task.resourceUrl.split('/').pop() }}
            </el-link>
            <span v-else>无</span>
          </el-descriptions-item>
        </el-descriptions>
        <div v-if="recordMode" class="task-record" v-loading="recordLoading">
          <h4 class="record-title">我的提交记录（只读）</h4>
          <template v-if="latestSubmission">
            <el-descriptions :column="2" border>
              <el-descriptions-item label="提交状态">
                <el-tag :type="latestSubmission.status === 'graded' ? 'success' : 'warning'" size="small">
                  {{ latestSubmission.status === 'graded' ? '已批改' : latestSubmission.status === 'returned' ? '已退回' : '待批改' }}
                </el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="提交次数">第{{ latestSubmission.attemptNumber || 1 }}次</el-descriptions-item>
              <el-descriptions-item label="提交时间">{{ latestSubmission.submitTime || '—' }}</el-descriptions-item>
              <el-descriptions-item label="得分">
                {{ latestSubmission.status === 'graded' && latestSubmission.score != null ? latestSubmission.score + '分' : '暂未批改' }}
              </el-descriptions-item>
              <el-descriptions-item label="提交内容" :span="2">
                <span class="record-text">{{ latestSubmission.content || '无' }}</span>
              </el-descriptions-item>
              <el-descriptions-item v-if="latestSubmission.filePath" label="提交附件" :span="2">
                <el-link :href="'/practical-training/' + latestSubmission.filePath" target="_blank" type="primary">
                  📎 {{ latestSubmission.filePath.split('/').pop() }}
                </el-link>
              </el-descriptions-item>
              <el-descriptions-item v-if="latestSubmission.feedback" label="教师评语" :span="2">
                <span class="record-text">{{ latestSubmission.feedback }}</span>
              </el-descriptions-item>
            </el-descriptions>
            <p class="task-hint">当前为历史提交记录只读视图，如需修改请从任务列表进入对应作答入口。</p>
          </template>
          <el-empty v-else-if="!recordLoading" description="未找到本人的提交记录" :image-size="60" />
        </div>
        <div v-else class="task-actions">
          <el-button type="primary" :disabled="!canComplete" @click="goComplete">{{ actionLabel }}</el-button>
          <span v-if="task.status === 'closed'" class="task-hint">该任务已关闭，无法继续作答或提交</span>
          <span v-else-if="!targetLocation" class="task-hint">缺少课程上下文，暂时无法跳转完成</span>
        </div>
      </el-card>
      <el-empty v-if="!task && !loading" description="任务不存在" />
    </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getTaskDetail, getMySubmissions, reportBehaviorLog } from '../api'
import { gameBackgrounds } from '../data/gameAssetManifest'
import { getCurrentUser, getStudentId, getTeacherId } from '../utils/authContext'

const route = useRoute()
const router = useRouter()
const task = ref(null)
const loading = ref(true)
const latestSubmission = ref(null)
const recordLoading = ref(false)
const user = getCurrentUser()
const recordMode = computed(() => user?.role === 'student' && route.query.from === 'tasks')
const isQuizTask = value => ['quiz', '课堂测验'].includes(String(value?.taskType || ''))
const courseCode = computed(() => String(route.query.courseId || task.value?.courseCode || '').trim())
const targetLocation = computed(() => {
  if (!task.value) return null
  const taskNo = String(task.value.taskNo || route.params.taskNo || '')
  if (!taskNo) return null
  if (isQuizTask(task.value)) return { name: 'QuizTake', params: { taskNo } }
  if (!courseCode.value) return null
  return { name: 'TaskSubmit', params: { courseCode: courseCode.value, taskNo } }
})
const canComplete = computed(() => task.value?.status !== 'closed' && Boolean(targetLocation.value))
const actionLabel = computed(() => isQuizTask(task.value) ? '开始答题' : '去完成作业')
const goComplete = () => {
  if (!canComplete.value) return
  router.push(targetLocation.value)
}
const pageStyle = computed(() => ({
  backgroundImage: `linear-gradient(180deg, rgba(6, 8, 12, .2), rgba(6, 8, 12, .82)), url(${gameBackgrounds.mapAct1})`
}))

const loadMySubmissionRecord = async () => {
  recordLoading.value = true
  try {
    const res = await getMySubmissions()
    const list = res.data?.code === 200 && Array.isArray(res.data.data) ? res.data.data : []
    const taskNo = String(route.params.taskNo)
    const mine = list
      .filter(item => String(item?.taskNo) === taskNo)
      .sort((a, b) => Number(b.attemptNumber || 0) - Number(a.attemptNumber || 0)
        || String(b.submitTime || '').localeCompare(String(a.submitTime || ''))
        || String(b.submissionId || '').localeCompare(String(a.submissionId || '')))
    latestSubmission.value = mine.find(item => item.status !== 'superseded') || mine[0] || null
  } catch {
    latestSubmission.value = null
  } finally {
    recordLoading.value = false
  }
}

onMounted(async () => {
  try {
    if (recordMode.value) loadMySubmissionRecord()
    const res = await getTaskDetail(route.params.taskNo)
    if (res.data.code === 200) {
      task.value = res.data.data
      // 记录查看任务详情的行为日志
      reportBehaviorLog({
        userId: user.role === 'student' ? getStudentId(user) : getTeacherId(user),
        userType: user.role || 'student',
        resourceType: 'task',
        resourceId: route.params.taskNo,
        taskNo: route.params.taskNo,
        actionType: 'task_view'
      }).catch(() => {})
    }
  } finally { loading.value = false }
})
</script>

<style scoped>
.task-detail-page { min-height: 100vh; margin: -20px; padding: 28px; color: #f8edcf; background-position: center; background-size: cover; background-attachment: fixed; }
.task-detail-shell { width: min(980px, 100%); margin: 0 auto; }
.detail-back { margin-bottom: 18px; border-color: rgba(238, 181, 91, .36); color: #f8ebcb; background: rgba(255, 255, 255, .08); }
.detail-card { border: 1px solid rgba(232, 184, 91, .3); border-radius: 10px; background: linear-gradient(145deg, rgba(55, 29, 21, .92), rgba(9, 11, 15, .92)); box-shadow: 0 18px 44px rgba(0, 0, 0, .34); }
.detail-card :deep(.el-card__header) { border-bottom-color: rgba(232, 184, 91, .22); }
.detail-card :deep(h3) { color: #fff1c9; font-family: Georgia, serif; font-size: 25px; }
.detail-card :deep(.el-descriptions__label) { color: #d8b779; background: rgba(232, 184, 91, .08); }
.detail-card :deep(.el-descriptions__content) { color: #eadfc8; background: rgba(8, 10, 14, .3); }
.task-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 12px; margin-top: 18px; }
.task-hint { color: #d8b779; font-size: 13px; }
.task-record { margin-top: 18px; }
.record-title { margin: 0 0 12px; color: #fff1c9; font-size: 16px; }
.record-text { white-space: pre-wrap; word-break: break-word; }
.task-actions :deep(.el-button--primary) { border-color: rgba(238, 181, 91, .5); background: linear-gradient(135deg, #c98a35, #8f5a22); color: #fff6df; }
@media (max-width: 760px) { .task-detail-page { margin: -16px; padding: 20px 16px 40px; } }
</style>
