<script setup lang="ts">
import { qaReplies } from '../../components/shared/qaReplies'
import QaHeading from '../../components/shared/QaHeading.vue'
import { scopedClasses } from '../../stores/teaching'
const classLabel = (id: number) => {
  const cls = scopedClasses.value.find(item => item.id === id)
  return cls ? `${cls.className} · ${cls.semester}` : ''
}
import SegmentedControl from '../../components/shared/SegmentedControl.vue'
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ChatDotRound, Message, VideoCamera, ChatLineRound,
  Timer, Calendar, User, VideoPlay, Delete,
} from '@element-plus/icons-vue'
import {
  createQaMeeting,
  deleteQaMeeting,
  getQaQuestionDetail,
  getTeacherQaMeetings,
  getTeacherQaQuestions,
  sendQaMessage,
  updateQaQuestionStatus,
  type QaDetail,
  type QaMeeting,
  type QaQuestion,
  type QaQuestionStatus,
} from '../../api/qa'

const router = useRouter()
const loading = ref(false)
const loadFailed = ref(false)
const replying = ref(false)
const scheduling = ref(false)
const statusFilter = ref<QaQuestionStatus | ''>(router.currentRoute.value.query.status === 'OPEN' ? 'OPEN' : '')
const allQuestions = ref<QaQuestion[]>([])
const questions = computed(() => allQuestions.value.filter(q => !statusFilter.value || q.status === statusFilter.value))
const action = ref<'reply' | 'meeting'>('reply')
const reading = ref(false)
const list = ref<HTMLElement>()
const backButton = ref<HTMLButtonElement>()
const drafts = new Map<number, string>()
let selection = 0

function backToList() {
  reading.value = false
  nextTick(() => list.value?.querySelector<HTMLButtonElement>('.is-active')?.focus())
}
const selectedDetail = ref<QaDetail | null>(null)
const replies = computed(() => qaReplies(selectedDetail.value))
const replyContent = ref('')

const liveMeetings = ref<QaMeeting[]>([])

const meetingForm = reactive({
  topic: '',
  description: '',
  scheduledAt: '',
})

const stats = computed(() => ({
  open: allQuestions.value.filter((item) => item.status === 'OPEN').length,
  answered: allQuestions.value.filter((item) => item.status === 'ANSWERED').length,
  scheduled: liveMeetings.value.length,
}))

const statusText: Record<QaQuestionStatus, string> = {
  OPEN: '待回复',
  ANSWERED: '已回复',
  SCHEDULED: '已预约',
  COMPLETED: '已完成',
}

const statusMeta: Record<QaQuestionStatus, { class: string }> = {
  OPEN: { class: 'warning' },
  ANSWERED: { class: 'success' },
  SCHEDULED: { class: 'primary' },
  COMPLETED: { class: 'info' },
}

function formatTime(value?: string) {
  return value ? value.replace('T', ' ').slice(0, 16) : '暂无时间'
}

function formatDate(value?: string) {
  return value ? value.replace('T', ' ').slice(0, 16) : ''
}

async function loadData() {
  loadFailed.value=false
  loading.value = true
  try {
    const [questionRes, meetingRes] = await Promise.all([
      getTeacherQaQuestions(),
      getTeacherQaMeetings(),
    ])
    const visible = new Set(scopedClasses.value.map(cls => cls.id))
    allQuestions.value = questionRes.data.filter(item => visible.has(item.classId))
    liveMeetings.value = meetingRes.data.filter(item => visible.has(item.classId))
    selection++
    if (!questions.value.some(item => item.id === selectedDetail.value?.question.id)) {
      if (selectedDetail.value) drafts.set(selectedDetail.value.question.id, replyContent.value)
      selectedDetail.value = null
      reading.value = false
    }
    if (!selectedDetail.value && questions.value.length > 0) {
      await selectQuestion(questions.value[0])
    }
  } catch {
    loadFailed.value=true
  } finally {
    loading.value = false
  }
}

async function selectQuestion(question: QaQuestion, fromList = false) {
  const ticket = ++selection
  const res = await getQaQuestionDetail(question.id)
  if (ticket !== selection) return
  if (selectedDetail.value) drafts.set(selectedDetail.value.question.id, replyContent.value)
  replyContent.value = drafts.get(question.id) ?? ''
  if (fromList) {
    reading.value = true
    action.value = 'reply'
    nextTick(() => backButton.value?.focus())
  }
  selectedDetail.value = res.data
  meetingForm.topic = `${question.title}答疑`
  meetingForm.description = ''
  meetingForm.scheduledAt = ''
}

async function submitReply() {
  if (!selectedDetail.value || !replyContent.value.trim()) {
    ElMessage.warning('请先选择问题并填写回复内容')
    return
  }
  const { question } = selectedDetail.value
  const sent = replyContent.value
  replying.value = true
  try {
    await sendQaMessage(question.id, sent.trim())
    if (drafts.get(question.id) === sent) drafts.delete(question.id)
    if (selectedDetail.value?.question.id === question.id && replyContent.value === sent) replyContent.value = ''
    ElMessage.success('回复已发送')
    if (question.status === 'OPEN') await updateQaQuestionStatus(question.id, 'ANSWERED')
    if (selectedDetail.value?.question.id === question.id) await selectQuestion(question)
    await loadData()
  } finally {
    replying.value = false
  }
}

async function submitMeeting() {
  if (!selectedDetail.value || !meetingForm.topic.trim() || !meetingForm.scheduledAt) {
    ElMessage.warning('请填写会议主题和预约时间')
    return
  }
  const { question } = selectedDetail.value
  scheduling.value = true
  try {
    await createQaMeeting(question.id, {
      topic: meetingForm.topic.trim(),
      description: meetingForm.description.trim(),
      scheduledAt: meetingForm.scheduledAt,
    })
    ElMessage.success('预约已发送给学生')
    if (selectedDetail.value?.question.id === question.id) await selectQuestion(question)
    await loadData()
  } finally {
    scheduling.value = false
  }
}

async function completeQuestion(question: QaQuestion) {
  try {
    await updateQaQuestionStatus(question.id, 'COMPLETED')
    ElMessage.success('问题已标记为已完成')
    await selectQuestion(question)
    await loadData()
  } catch {
    ElMessage.error('操作失败')
  }
}

async function removeMeeting(meeting: QaMeeting) {
  try {
    await ElMessageBox.confirm(
      `确定删除“${meeting.topic}”这条答疑记录吗？删除后将无法恢复。`,
      '删除答疑记录',
      {
        type: 'warning',
        confirmButtonText: '删除',
        cancelButtonText: '取消',
      },
    )

    await deleteQaMeeting(meeting.id)
    ElMessage.success('答疑记录已删除')
    await loadData()

    if (selectedDetail.value?.question.id === meeting.questionId) {
      const currentQuestion = questions.value.find((item) => item.id === meeting.questionId)
      if (currentQuestion) {
        await selectQuestion(currentQuestion)
      } else {
        selectedDetail.value = null
      }
    }
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error('删除失败')
    }
  }
}

function enterMeeting(meetingId: number) {
  router.push(`/teacher/qa/meetings/${meetingId}`)
}

onMounted(loadData)
</script>

<template>
  <section class="wenshu-qa-container" v-loading="loading">

    <!-- ============ 1. 顶部数据看板 ============ -->
    <el-result v-if="loadFailed" icon="warning" title="答疑数据读取失败" sub-title="请检查当前账号的教学班权限或稍后重试">
      <template #extra><el-button @click="loadData">重新加载</el-button></template>
    </el-result>
    <template v-else>
    <QaHeading :stats="stats" @refresh="loadData" />

    <!-- ============ 2. 视频答疑会议区 ============ -->
    <div class="live-meetings-container" v-if="liveMeetings.length > 0">
      <h2 class="section-heading">
        <el-icon class="heading-icon"><VideoCamera /></el-icon> 已预约答疑会议
      </h2>

      <div class="live-meetings-grid">
        <article
          v-for="meeting in liveMeetings"
          :key="meeting.id"
          class="live-card"
          :class="meeting.status === 'IN_PROGRESS' ? 'is-active' : 'is-pending'"
        >
          <div v-if="meeting.status === 'IN_PROGRESS'" class="live-badge">
            <span class="live-dot"></span> 进行中
          </div>

          <div class="live-card-main">
            <div class="live-info-box">
              <h3 class="live-topic">{{ meeting.topic }}</h3>
              <div class="live-meta-row">
                <span class="meta-time">
                  <el-icon><Calendar /></el-icon> {{ formatDate(meeting.scheduledAt) }}
                </span>
                <span class="meta-participants" :class="meeting.status === 'IN_PROGRESS' ? '' : 'pending'">
                  <el-icon><User /></el-icon> {{ meeting.studentName || `学生 ${meeting.studentId}` }}
                </span>
                <span class="meta-status">
                  状态: {{ meeting.status === 'IN_PROGRESS' ? '进行中' : meeting.status === 'SCHEDULED' ? '待开始' : '已结束' }}
                </span>
              </div>
            </div>
          </div>

          <div class="live-card-action">
            <button
              v-if="meeting.status === 'IN_PROGRESS'"
              class="primary-btn pulse-btn"
              @click="enterMeeting(meeting.id)"
            >
              <el-icon><VideoPlay /></el-icon> 进入答疑室
            </button>
            <button
              v-else-if="meeting.status === 'SCHEDULED'"
              class="action-btn ghost"
              @click="enterMeeting(meeting.id)"
            >
              <el-icon><Timer /></el-icon> 进入会议
            </button>
            <button
              v-if="meeting.status !== 'IN_PROGRESS'"
              class="action-btn ghost danger-btn"
              @click="removeMeeting(meeting)"
            >
              <el-icon><Delete /></el-icon> 删除记录
            </button>
          </div>
        </article>
      </div>
    </div>

    <!-- ============ 3. 三栏主区域 ============ -->
    <div class="qa-main-grid" :class="{ reading: reading && selectedDetail }">

      <!-- 左侧：问题列表 -->
      <article ref="list" class="modern-card panel-col question-col">
        <div class="card-header">
          <div class="card-title">
            <el-icon class="icon-dark"><ChatDotRound /></el-icon>
            <h2>学生提问</h2>
          </div>
        </div>
        <div class="filter-row">
          <el-select v-model="statusFilter" placeholder="全部状态" clearable @change="loadData" class="modern-select filter-select">
            <el-option label="待回复" value="OPEN" />
            <el-option label="已回复" value="ANSWERED" />
            <el-option label="已预约" value="SCHEDULED" />
            <el-option label="已完成" value="COMPLETED" />
          </el-select>
        </div>
        <div class="panel-body scroll-body">
          <div class="question-list">
            <button type="button"
              v-for="question in questions"
              :key="question.id"
              class="question-item"
              :class="{ 'is-active': selectedDetail?.question.id === question.id }"
              :aria-pressed="selectedDetail?.question.id === question.id"
              :disabled="replying || scheduling"
              @click="selectQuestion(question, true)"
            >
              <div class="q-item-header">
                <span class="status-chip small" :class="statusMeta[question.status].class">
                  {{ statusText[question.status] }}
                </span>
                <span class="q-time">{{ formatTime(question.updatedAt || question.createdAt) }}</span>
              </div>
              <strong class="q-title">{{ question.title }}</strong>
              <span class="q-course">{{ question.studentName || `学生 ${question.studentId}` }} · {{ classLabel(question.classId) }}</span>
            </button>

            <div v-if="questions.length === 0" class="empty-hint">
              {{ statusFilter ? '没有符合条件的提问' : '暂无学生提问' }}
            </div>
          </div>
        </div>
      </article>

      <!-- 中间：问题详情 & 消息记录 -->
      <article v-if="questions.length || selectedDetail" class="modern-card panel-col detail-col">
        <button ref="backButton" type="button" class="back" @click="backToList">‹ 返回提问列表</button>
        <div class="panel-body scroll-body no-padding" v-if="selectedDetail" :key="'question-' + selectedDetail.question.id">

          <!-- 详情头部 -->
          <div class="detail-header-box">
            <div class="detail-title-row">
              <h2 class="detail-title">{{ selectedDetail.question.title }}</h2>
              <span class="status-chip" :class="statusMeta[selectedDetail.question.status].class">
                {{ statusText[selectedDetail.question.status] }}
              </span>
            </div>
            <span class="detail-meta">{{ selectedDetail.question.studentName || `学生 ${selectedDetail.question.studentId}` }} · {{ classLabel(selectedDetail.question.classId) }} · {{ formatTime(selectedDetail.question.createdAt) }}</span>
            <div class="question-bubble">
              <p>{{ selectedDetail.question.content }}</p>
            </div>
          </div>

          <!-- 消息记录 -->
          <div class="messages-area">
            <div class="messages-header">
              <el-icon><ChatLineRound /></el-icon> 消息记录
            </div>
            <div
              v-for="message in replies"
              :key="message.id"
              class="msg-bubble"
              :class="message.senderType === 'TEACHER' ? 'teacher' : 'student'"
            >
              <div class="msg-sender">
                {{ message.senderType === 'TEACHER' ? '我的回复' : '学生追问' }}
              </div>
              <div class="msg-content"><p>{{ message.content }}</p></div>
            </div>
            <div v-if="!replies.length" class="empty-msg-hint">
              暂无回复
            </div>
          </div>

        </div>

        <div class="empty-state" v-else>
          <p>选择问题查看详情</p>
        </div>
      </article>

      <!-- 右侧：回复 & 预约 -->
      <article v-if="selectedDetail" class="modern-card panel-col action-col">
        <div class="card-header">
          <div class="card-title">
            <el-icon class="icon-blue"><Message /></el-icon>
            <h2>处理问题</h2>
          </div>
        </div>

          <SegmentedControl v-model="action" label="处理方式" :options="[
            { id: 'reply', label: '文字回复' }, { id: 'meeting', label: '预约视频答疑' }
          ]" />
          <div class="panel-body action-body scroll-body" :key="'question-' + selectedDetail.question.id">

            <!-- 回复区 -->
            <div v-show="action === 'reply'" class="reply-section">
              <el-input
                v-model="replyContent"
                type="textarea"
                :rows="4"
                class="modern-textarea"
                aria-label="文字回复" placeholder="输入回复内容..."
              />
              <button class="primary-btn reply-btn" :disabled="replying" @click="submitReply">
                {{ replying ? '发送中...' : '发送回复' }}
              </button>
            </div>

            <div v-show="action === 'meeting'" class="meeting-section">
              <el-input
                v-model="meetingForm.topic"
                class="modern-input"
                placeholder="会议主题（自动填充）"
              />
              <el-date-picker
                v-model="meetingForm.scheduledAt"
                class="modern-datepicker"
                type="datetime"
                value-format="YYYY-MM-DDTHH:mm:ss"
                placeholder="选择预约时间"
              />
              <el-input
                v-model="meetingForm.description"
                type="textarea"
                :rows="2"
                class="modern-textarea"
                placeholder="会议说明（可选）"
              />
              <button class="primary-btn primary-outline" :disabled="scheduling" @click="submitMeeting">
                {{ scheduling ? '预约中...' : '发送预约' }}
              </button>
            </div>

            <div class="section-divider"></div>

            <!-- 状态操作 -->
            <div class="status-section" v-if="selectedDetail.question.status !== 'COMPLETED' || selectedDetail.meeting">
              <button
                v-if="selectedDetail.question.status !== 'COMPLETED'"
                class="action-btn ghost complete-btn"
                @click="completeQuestion(selectedDetail.question)"
              >
                标记为已完成
              </button>
              <button
                v-if="selectedDetail.meeting"
                class="action-btn ghost"
                @click="enterMeeting(selectedDetail.meeting.id)"
              >
                <el-icon><VideoCamera /></el-icon> 进入答疑室
              </button>
              <button
                v-if="selectedDetail.meeting && selectedDetail.meeting.status !== 'IN_PROGRESS'"
                class="action-btn ghost danger-btn"
                @click="removeMeeting(selectedDetail.meeting)"
              >
                <el-icon><Delete /></el-icon> 删除记录
              </button>
            </div>

          </div>
      </article>

    </div>
    </template>
  </section>
</template>

<style scoped>
/* =========== 核心防溢出 =========== */
:global(body) { margin: 0; padding: 0; overflow: hidden; }

/* =========== 设计系统变量 =========== */
.wenshu-qa-container {
  --primary-color: var(--el-color-primary);
  --primary-hover: var(--el-color-primary-dark-2);
  --success-color: #087d69;
  --warning-color: #FF7D00;
  --danger-color: #F53F3F;
  --text-main: #20363e;
  --text-regular: #425c62;
  --text-secondary: #61747b;
  --border-light: #e2eaea;
  --bg-white: #FFFFFF;
  --card-shadow: none;

  flex: 1;
  width: 100%; height: 100%; min-height: 0;
  display: flex; flex-direction: column; gap: 20px; overflow-y: auto;
  box-sizing: border-box;
}

/* 基础卡片 */
.modern-card {
  background: var(--bg-white);
  border-radius: 10px;
  box-shadow: var(--card-shadow);
  border: 1px solid var(--border-light);
}

.card-header { margin-bottom: 16px; display: flex; justify-content: space-between; align-items: center; }
.card-title { display: flex; align-items: center; gap: 8px; }
.card-title h2 { margin: 0; font-size: 16px; font-weight: 700; color: var(--text-main); }
.icon-blue { color: var(--primary-color); font-size: 18px; }
.icon-dark { color: var(--text-main); font-size: 18px; }

/* 状态标签 */
.status-chip {
  display: inline-flex; align-items: center; padding: 4px 10px;
  border-radius: 8px; font-size: 12px; font-weight: 600;
}
.status-chip.small { padding: 2px 6px; font-size: 11px; border-radius: 4px; }
.status-chip.success { background: #E6FFF7; color: var(--success-color); }
.status-chip.warning { background: #FFF7E8; color: var(--warning-color); }
.status-chip.primary { background: #edf7f5; color: var(--primary-color); }
.status-chip.info { background: #e2eaea; color: var(--text-secondary); }

/* 通用按钮 */
.primary-btn {
  display: flex; align-items: center; justify-content: center; gap: 6px;
  color: white; border: none; border-radius: 10px; background: var(--primary-color);
  cursor: pointer; font-weight: 600; font-size: 14px;
  transition: 0.3s; box-shadow: 0 4px 12px rgba(8, 127, 114, 0.2);
}
.primary-btn:hover:not(:disabled) { background: var(--primary-hover); transform: translateY(-1px); }
.primary-btn:disabled { opacity: 0.6; cursor: not-allowed; box-shadow: none; }
.primary-outline {
  background: var(--bg-white); color: var(--primary-color);
  border: 1px solid #DCE5FF; box-shadow: none;
}
.primary-outline:hover:not(:disabled) { background: #edf7f5; border-color: var(--primary-color); transform: none; }

.action-btn.ghost {
  background: var(--bg-white); color: var(--primary-color); border: 1px solid #DCE5FF;
  padding: 8px 16px; border-radius: 10px; font-size: 13px; font-weight: 600;
  cursor: pointer; display: flex; align-items: center; gap: 6px; transition: 0.3s; width: 100%; justify-content: center;
}
.action-btn.ghost:hover { background: #edf7f5; border-color: var(--primary-color); }

.danger-btn {
  color: var(--danger-color);
  border-color: #ffd2cc;
}

.danger-btn:hover {
  background: #fff2f0;
  border-color: var(--danger-color);
}

.complete-btn { color: var(--success-color); border-color: #B8EDDF; }
.complete-btn:hover { background: #E6FFF7; border-color: var(--success-color); }

/* =========== 2. 视频答疑会议区 =========== */
.live-meetings-container {
  display: flex; flex-direction: column; gap: 12px; flex-shrink: 0;
}
.section-heading {
  margin: 0 0 0 4px; font-size: 15px; font-weight: 700; color: var(--text-main);
  display: flex; align-items: center; gap: 6px;
}
.heading-icon { color: var(--danger-color); font-size: 18px;}

.live-meetings-grid {
  display: grid; grid-template-columns: repeat(auto-fit, minmax(400px, 1fr)); gap: 16px;
}

.live-card {
  display: flex; justify-content: space-between; align-items: center;
  padding: 16px 20px; border-radius: 16px; position: relative; overflow: hidden;
  transition: 0.3s;
}
.live-card.is-pending {
  background: #F8FAFC;
  border: 1px solid var(--border-light);
}
.live-card.is-active {
  background: #edf7f5;
  border: 1px solid #DCE5FF;
  box-shadow: 0 8px 24px rgba(8, 127, 114, 0.08);
}

.live-badge {
  position: absolute; top: 0; right: 0;
  background: #FFECE8; color: var(--danger-color); font-size: 11px; font-weight: 700;
  padding: 4px 12px; border-bottom-left-radius: 12px; display: flex; align-items: center; gap: 4px;
}
.live-dot {
  width: 6px; height: 6px; border-radius: 50%; background: var(--danger-color);
  animation: blink 1.5s infinite;
}
@keyframes blink { 0% { opacity: 1; } 50% { opacity: 0.3; } 100% { opacity: 1; } }

.live-card-main { display: flex; align-items: center; gap: 16px; flex: 1; }

.live-info-box { display: flex; flex-direction: column; gap: 6px; }
.live-topic { margin: 0; font-size: 16px; font-weight: 700; color: var(--text-main); }
.live-meta-row { display: flex; align-items: center; gap: 16px; font-size: 12px; color: var(--text-secondary); font-weight: 500;}
.meta-time { display: flex; align-items: center; gap: 4px; color: var(--primary-color); }
.meta-participants { display: flex; align-items: center; gap: 4px; color: #10B981; }
.meta-participants.pending { color: var(--text-secondary); }
.meta-status { color: var(--text-secondary); }

.live-card-action {
  margin-left: 16px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-width: 132px;
}

.pulse-btn {
  padding: 10px 20px; font-size: 14px;
  animation: pulse-ring 2s infinite;
}
@keyframes pulse-ring {
  0% { box-shadow: 0 0 0 0 rgba(8, 127, 114, 0.4); }
  70% { box-shadow: 0 0 0 6px rgba(8, 127, 114, 0); }
  100% { box-shadow: 0 0 0 0 rgba(8, 127, 114, 0); }
}

/* =========== 3. 三栏主布局 =========== */
.qa-main-grid {
  display: grid;
  grid-template-columns: minmax(230px, .95fr) minmax(0, 1.3fr) minmax(300px, 1fr);
  gap: 20px;
  flex: 1 0 260px; min-width: 0;
}

.panel-col {
  display: flex; flex-direction: column; padding: 20px; min-height: 0; overflow: hidden;
}
.panel-body {
  flex: 1; display: flex; flex-direction: column; min-height: 0;
}
.scroll-body {
  overflow-y: auto; padding-right: 6px;
}
.scroll-body::-webkit-scrollbar { width: 4px; }
.scroll-body::-webkit-scrollbar-thumb { background: #E5E6EB; border-radius: 10px; }
.no-padding { padding-right: 0; }

/* --- 左侧：筛选 + 列表 --- */
.filter-row { margin-bottom: 14px; }
.filter-select { width: 100%; max-width: 280px; }
.panel-col:only-child { grid-column: 1 / -1; }
.filter-select :deep(.el-input__wrapper) {
  background-color: #F7F8FA; border-radius: 10px; box-shadow: none; border: 1px solid transparent; height: 40px; padding: 0 14px; transition: 0.3s;
}
.filter-select :deep(.el-input__wrapper.is-focus) { background-color: var(--bg-white); border-color: var(--primary-color); box-shadow: 0 0 0 3px rgba(8, 127, 114, 0.1); }

.question-list { display: flex; flex-direction: column; gap: 10px; }
.question-item {
  padding: 14px; border: 1px solid var(--border-light); border-radius: 14px;
  background: #F7F8FA; cursor: pointer; transition: 0.25s;
  display: flex; flex-direction: column; gap: 6px;
}
.question-item:hover { background: var(--bg-white); border-color: #DCE5FF; }
.question-item.is-active { background: #edf7f5; border-color: var(--el-color-primary); box-shadow: 0 4px 12px rgba(26,98,255,0.08); }

.q-item-header { display: flex; justify-content: space-between; align-items: center; }
.q-time { font-size: 11px; color: var(--text-secondary); }
.q-title { font-size: 14px; font-weight: 600; color: var(--text-main); line-height: 1.4; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.q-course { font-size: 12px; color: var(--text-secondary); }

.empty-hint { padding: 40px 0; text-align: center; color: var(--text-secondary); font-size: 13px; }

/* --- 中间：详情 & 消息 --- */
.detail-col { padding: 0; }
.detail-col:last-child { grid-column: 2 / -1; }
.detail-header-box { padding: 20px; border-bottom: 1px solid var(--border-light); background: var(--bg-white); }
.detail-title-row { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; margin-bottom: 6px; }
.detail-title { margin: 0; font-size: 18px; font-weight: 700; color: var(--text-main); line-height: 1.4; }
.detail-meta { font-size: 12px; color: var(--text-secondary); display: block; margin-bottom: 14px; }

.question-bubble {
  background: #edf7f5; padding: 14px; border-radius: 14px; border-top-left-radius: 4px;
}
.question-bubble p { margin: 0; font-size: 14px; color: var(--text-main); line-height: 1.6; white-space: pre-wrap; }

.messages-area { padding: 20px; display: flex; flex-direction: column; gap: 16px; }
.messages-header {
  display: flex; align-items: center; gap: 6px;
  font-size: 14px; font-weight: 600; color: var(--text-regular);
}

.msg-bubble { display: flex; flex-direction: column; max-width: 92%; }
.msg-bubble.teacher { align-self: flex-end; align-items: flex-end; }
.msg-bubble.student { align-self: flex-start; }

.msg-sender { font-size: 12px; font-weight: 600; margin-bottom: 4px; }
.teacher .msg-sender { color: var(--primary-color); }
.student .msg-sender { color: var(--text-secondary); }

.msg-content { padding: 12px 16px; border-radius: 14px; font-size: 14px; line-height: 1.6; }
.teacher .msg-content { background: #edf7f5; color: var(--text-main); border-top-right-radius: 4px; }
.student .msg-content { background: #F7F8FA; color: var(--text-main); border-top-left-radius: 4px; }
.msg-content p { margin: 0; white-space: pre-wrap; }

.empty-msg-hint { text-align: center; color: var(--text-secondary); font-size: 13px; padding: 20px 0; }

/* --- 右侧：处理区 --- */
.action-col { padding: 20px; }
.action-body { display: flex; flex-direction: column; gap: 0; }

.section-label {
  display: flex; align-items: center; gap: 6px;
  font-size: 13px; font-weight: 600; color: var(--text-regular); margin-bottom: 10px;
}

.reply-section,
.meeting-section,
.status-section {
  display: flex; flex-direction: column; gap: 10px;
}

.reply-btn { padding: 10px; font-size: 14px; margin-top: 4px; }

.section-divider { height: 1px; background: var(--border-light); margin: 18px 0; }

.modern-input :deep(.el-input__wrapper),
.modern-textarea :deep(.el-textarea__inner),
.modern-datepicker :deep(.el-input__wrapper) {
  background-color: #F7F8FA; border-radius: 10px; box-shadow: none; border: 1px solid transparent; transition: 0.3s;
}
.modern-input :deep(.el-input__wrapper) { height: 42px; padding: 0 14px; }
.modern-textarea :deep(.el-textarea__inner) { padding: 12px 14px; resize: none; font-family: inherit; }
:deep(.el-input__wrapper.is-focus),
:deep(.el-textarea__inner:focus) { background-color: var(--bg-white); border-color: var(--primary-color); box-shadow: 0 0 0 3px rgba(8, 127, 114, 0.1); }

.modern-datepicker { width: 100%; }

/* 空状态 */
.empty-state {
  flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; padding: 40px;
}
.empty-state p { color: var(--text-secondary); font-size: 14px; }

 .live-meetings-grid { max-height: 27dvh; overflow-y: auto; grid-template-columns: repeat(auto-fit,minmax(min(100%,400px),1fr)) }
.panel-col { min-width: 0; overflow-wrap: anywhere; border-color: #e1ebe9 }
.question-item { width: 100%; text-align: left; font: inherit }
.q-time,.status-chip.small { font-size: 12px }
.action-col .segmented-control { width: 100%; margin-bottom: 14px }
.action-col :deep(.segment-btn) { flex: auto; padding-inline: 8px }
.action-body > * { flex: none }
.action-body :deep(.modern-datepicker) { width: 100% }
.primary-outline { min-height: 38px }
.back { display:none }
@media (max-width: 1120px) {
  .qa-main-grid { flex-basis:210px; grid-template-columns: minmax(210px,.65fr) minmax(0,1.35fr); grid-template-rows: minmax(180px,1fr) auto; overflow-y:auto; gap:12px }
  .question-col { grid-row: span 2; position: sticky; align-self:start; top:0; max-height:calc(100dvh - 200px) }
  .action-col { grid-column: 2; overflow:visible }
  .action-body { flex: none; overflow: visible }
  .panel-col { padding:14px }
}
@media (max-width: 768px) {
  .wenshu-qa-container { gap:12px }
  .live-card-main,.live-card-action { flex-wrap:wrap }
  .live-card { flex-direction: column; align-items: stretch; gap: 12px }
  .qa-main-grid { display:block }
  .question-col { height:100%; max-height:none; position:static }
  .reading .question-col,.qa-main-grid:not(.reading) :is(.detail-col,.action-col) { display:none }
  .back { display:block; color:var(--primary-color); background:none; border:0; padding:6px 0 14px; text-align:left }
  .detail-col { margin-bottom:12px }
  .detail-col .scroll-body { flex:none; overflow:visible }
}
</style>
