<script setup lang="ts">
import { qaReplies } from '../../components/shared/qaReplies'
import QaHeading from '../../components/shared/QaHeading.vue'
import { studentScope } from '../../stores/studentClass'
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { 
  ChatDotRound, Message, VideoCamera,
  InfoFilled, Timer, Calendar, User, VideoPlay, Delete
} from '@element-plus/icons-vue'
import { getStudentClasses, type TeachingClass } from '../../api/classes'
import {
  createQaQuestion,
  deleteQaMeeting,
  getQaQuestionDetail,
  getStudentQaMeetings,
  getStudentQaQuestions,
  type QaDetail,
  type QaMeeting,
  type QaQuestion,
  type QaQuestionStatus,
} from '../../api/qa'

const router = useRouter()
const loading = ref(false)
const submitting = ref(false)
const classes = ref<TeachingClass[]>([])
const questions = ref<QaQuestion[]>([])
const selectedDetail = ref<QaDetail | null>(null)
const replies = computed(() => qaReplies(selectedDetail.value))
const liveMeetings = ref<QaMeeting[]>([])

const form = reactive({
  classId: undefined as number | undefined,
  title: '',
  content: '',
})

const selectedClass = computed(() => classes.value.find((item) => item.id === form.classId))

const stats = computed(() => ({
  open: questions.value.filter((item) => item.status === 'OPEN').length,
  answered: questions.value.filter((item) => item.status === 'ANSWERED').length,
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

async function loadData() {
  loading.value = true
  try {
    const [classRes, questionRes] = await Promise.all([
      getStudentClasses(),
      getStudentQaQuestions(),
    ])
    const meetingRes = await getStudentQaMeetings()
    classes.value = classRes.data.filter(c => c.id === studentScope.classId)
    questions.value = questionRes.data.filter(q => q.classId === studentScope.classId)
    liveMeetings.value = meetingRes.data.filter(m => m.classId === studentScope.classId)
    form.classId = studentScope.classId
    if (!selectedDetail.value && questions.value.length > 0) {
      await selectQuestion(questions.value[0])
    }
  } finally {
    loading.value = false
  }
}

async function submitQuestion() {
  if (!form.classId || !form.title.trim() || !form.content.trim()) {
    ElMessage.warning('请选择教学班并填写标题和问题内容')
    return
  }
  submitting.value = true
  try {
    const res = await createQaQuestion({
      classId: form.classId,
      title: form.title.trim(),
      content: form.content.trim(),
    })
    ElMessage.success('问题已发送给教师')
    form.title = ''
    form.content = ''
    selectedDetail.value = res.data
    await loadData()
  } finally {
    submitting.value = false
  }
}

async function selectQuestion(question: QaQuestion) {
  const res = await getQaQuestionDetail(question.id)
  selectedDetail.value = res.data
}

function enterMeeting(meetingId: number) {
  router.push(`/student/qa/meetings/${meetingId}`)
  ElMessage.success('正在连接视频答疑室信号...')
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

onMounted(loadData)
</script>

<template>
  <section class="wenshu-qa-container" v-loading="loading">
    
    <!-- 1. 顶部数据看板区 -->
    <QaHeading :stats="stats" @refresh="loadData" />

    <!-- 🌟 2. 视频实时答疑专区 (全新加入) 🌟 -->
    <div class="live-meetings-container" v-if="liveMeetings.length > 0">
      <h2 class="section-heading">
        <el-icon class="heading-icon"><VideoCamera /></el-icon> 视频实时答疑
      </h2>
      
      <div class="live-meetings-grid">
        <article 
          v-for="meeting in liveMeetings" 
          :key="meeting.id" 
          class="live-card"
          :class="meeting.status === 'IN_PROGRESS' ? 'is-active' : 'is-pending'"
        >
          <!-- 正在进行的状态徽章 -->
          <div v-if="meeting.status === 'IN_PROGRESS'" class="live-badge">
            <span class="live-dot"></span> 正在直播
          </div>

          <div class="live-card-main">
            <!-- 讲师头像区 -->
            <div class="live-avatar-box">
              <el-avatar :size="42">{{ (meeting.teacherName || '教师').slice(0, 1) }}</el-avatar>
              <div class="teacher-name">{{ meeting.teacherName || '授课教师' }}</div>
            </div>
            
            <!-- 会议信息区 -->
            <div class="live-info-box">
              <h3 class="live-topic">{{ meeting.topic }}</h3>
              <div class="live-meta-row">
                <span class="meta-time">
                  <el-icon><Calendar /></el-icon> {{ formatTime(meeting.scheduledAt) }}
                </span>
                <span class="meta-participants" v-if="meeting.status === 'IN_PROGRESS'">
                  <el-icon><User /></el-icon> {{ meeting.className || `班级 ${meeting.classId}` }}
                </span>
                <span class="meta-participants pending" v-else>
                  <el-icon><User /></el-icon> {{ meeting.status === 'ENDED' ? '已结束' : '待开始' }}
                </span>
              </div>
            </div>
          </div>

          <!-- 操作按钮区 -->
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
              <el-icon><Timer /></el-icon> 等待开始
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

    <!-- 3. 图文答疑分栏区 (防溢出完美锁死) -->
    <div class="qa-main-grid">
      
      <!-- 左侧：提交问题 -->
      <article class="modern-card panel-col">
        <div class="card-header">
          <div class="card-title">
            <el-icon class="icon-blue"><ChatDotRound /></el-icon>
            <h2>图文提问</h2>
          </div>
        </div>
        <div class="panel-body">
          <div class="form-group">
            <div class="teacher-hint">
              <el-icon><InfoFilled /></el-icon> 授课教师：{{ selectedClass?.teacherName || '待确认' }}
            </div>
          </div>

          <div class="form-group">
            <el-input 
              v-model="form.title" 
              maxlength="80" 
              class="modern-input"
              placeholder="问题核心标题 (如: 递归函数的出口设置)" 
            />
          </div>

          <div class="form-group flex-1">
            <el-input
              v-model="form.content"
              type="textarea"
              :rows="6"
              maxlength="1000"
              class="modern-textarea"
              placeholder="详细描述你遇到的问题、代码片段或不理解的知识点..."
            />
          </div>

          <button class="primary-btn submit-btn" :disabled="submitting" @click="submitQuestion">
            {{ submitting ? '发送中...' : '发送问题' }}
          </button>
        </div>
      </article>

      <!-- 中间：我的问题列表 -->
      <article class="modern-card panel-col">
        <div class="card-header">
          <div class="card-title">
            <el-icon class="icon-dark"><Message /></el-icon>
            <h2>历史提问</h2>
          </div>
        </div>
        <div class="panel-body scroll-body">
          <div class="question-list">
            <div
              v-for="question in questions"
              :key="question.id"
              class="question-item"
              :class="{ 'is-active': selectedDetail?.question.id === question.id }"
              @click="selectQuestion(question)"
            >
              <div class="q-item-header">
                <span class="status-chip small" :class="statusMeta[question.status].class">
                  {{ statusText[question.status] }}
                </span>
                <span class="q-time">{{ formatTime(question.updatedAt || question.createdAt) }}</span>
              </div>
              <strong class="q-title">{{ question.title }}</strong>
              <span class="q-course">{{ question.className || `班级 ${question.classId}` }}</span>
            </div>
            
            <div v-if="questions.length === 0" class="empty-hint">
              还没有提交过图文问题。
            </div>
          </div>
        </div>
      </article>

      <!-- 右侧：问题与回复详情 -->
      <article class="modern-card panel-col detail-col">
        <div class="panel-body scroll-body no-padding" v-if="selectedDetail">
          
          <!-- 详情头部 -->
          <div class="detail-header-box">
            <div class="detail-title-row">
              <h2 class="detail-title">{{ selectedDetail.question.title }}</h2>
              <span class="status-chip" :class="statusMeta[selectedDetail.question.status].class">
                {{ statusText[selectedDetail.question.status] }}
              </span>
            </div>
            <span class="detail-meta">{{ selectedDetail.question.teacherName || '授课教师' }} · {{ formatTime(selectedDetail.question.createdAt) }}</span>
            <div class="question-bubble mine">
              <p>{{ selectedDetail.question.content }}</p>
            </div>
          </div>

          <!-- 回复列表 -->
          <div class="messages-area">
            <div
              v-for="message in replies"
              :key="message.id"
              class="msg-bubble"
              :class="message.senderType === 'TEACHER' ? 'teacher' : 'mine-reply'"
            >
              <div class="msg-sender">{{ message.senderType === 'TEACHER' ? '教师回复' : '我的追问' }}</div>
              <div class="msg-content"><p>{{ message.content }}</p></div>
            </div>
          </div>

        </div>
        
        <div class="empty-state" v-else>
          <el-empty :image-size="70" description=" " aria-hidden="true" />
          <p>选择问题查看对话</p>
        </div>
      </article>

    </div>
  </section>
</template>

<style scoped>
/* =========== 核心防溢出补丁 (锁定全屏) =========== */
:global(body) { margin: 0; padding: 0; overflow: hidden; }

/* =========== 核心设计系统变量 (全站统一) =========== */
.wenshu-qa-container {
  --success-color: #087d69;
  --warning-color: #FF7D00;
  --danger-color: #F53F3F;
  --text-main: #1D2129;
  --text-regular: #4E5969;
  --text-secondary: #617087;
  --border-light: #F2F3F5;
  --bg-white: #FFFFFF;
  --card-shadow: 0 4px 20px rgb(14 39 86 / 4%);

  flex: 1;
  width: 100%; height: 100%; min-height: 0; 
  display: flex; flex-direction: column; gap: 20px; overflow: hidden; 
}

/* 基础卡片规范 */
.modern-card {
  background: var(--bg-white);
  border-radius: 18px;
  box-shadow: var(--card-shadow);
  border: 1px solid var(--border-light);
}

.card-header { margin-bottom: 20px; display: flex; justify-content: space-between; align-items: center; }
.card-title { display: flex; align-items: center; gap: 8px; }
.card-title h2 { margin: 0; font-size: 16px; font-weight: 700; color: var(--text-main); }
.icon-blue { color: var(--primary-color); font-size: 18px; }
.icon-dark { color: var(--text-main); font-size: 18px; }

/* 状态标签 */
.status-chip {
  display: inline-flex; align-items: center; padding: 4px 10px;
  border-radius: 8px; font-size: 12px; font-weight: 600;
}
.status-chip.small { padding: 2px 6px; font-size: 13px; border-radius: 4px; }
.status-chip.success { background: #E6FFF7; color: var(--success-color); }
.status-chip.warning { background: #FFF7E8; color: var(--warning-color); }
.status-chip.primary { background: #F0F4FF; color: var(--primary-color); }
.status-chip.info { background: #F2F3F5; color: var(--text-secondary); }

/* 通用按钮 */
.primary-btn {
  display: flex; align-items: center; justify-content: center; gap: 6px;
  color: white; border: none; border-radius: 10px; background: var(--primary-color);
  cursor: pointer; font-weight: 600; font-size: 14px;
  transition: 0.3s; box-shadow: 0 4px 12px rgba(59, 108, 255, 0.2);
}
.primary-btn:hover:not(:disabled) { background: var(--primary-hover); transform: translateY(-1px); }
.primary-btn:disabled { opacity: 0.6; cursor: not-allowed; box-shadow: none; }

.action-btn.ghost {
  background: var(--bg-white); color: var(--primary-color); border: 1px solid #DCE5FF;
  padding: 8px 16px; border-radius: 10px; font-size: 13px; font-weight: 600;
  cursor: pointer; display: flex; align-items: center; gap: 6px; transition: 0.3s;
}
.action-btn.ghost:hover { background: #F0F4FF; border-color: var(--primary-color); }

.danger-btn {
  color: var(--danger-color);
  border-color: #ffd2cc;
}

.danger-btn:hover {
  background: #fff2f0;
  border-color: var(--danger-color);
}

/* =========== 🌟 2. 视频实时答疑专栏 🌟 =========== */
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

/* 状态：即将开始 */
.live-card.is-pending {
  background: #F8FAFC;
  border: 1px solid var(--border-light);
}

/* 状态：正在直播 (带呼吸和渐变) */
.live-card.is-active {
  background: #F0F4FF;
  border: 1px solid #DCE5FF;
  box-shadow: 0 8px 24px rgba(59, 108, 255, 0.08);
}

.live-badge {
  position: absolute; top: 0; right: 0;
  background: #FFECE8; color: var(--danger-color); font-size: 13px; font-weight: 700;
  padding: 4px 12px; border-bottom-left-radius: 12px; display: flex; align-items: center; gap: 4px;
}
.live-dot {
  width: 6px; height: 6px; border-radius: 50%; background: var(--danger-color);
  animation: blink 1.5s infinite;
}
@keyframes blink { 0% { opacity: 1; } 50% { opacity: 0.3; } 100% { opacity: 1; } }

.live-card-main { display: flex; align-items: center; gap: 16px; flex: 1; }

.live-avatar-box {
  display: flex; flex-direction: column; align-items: center; gap: 4px;
}
.el-avatar { background: #E0EAFF; color: #2955d9; }
.teacher-name { font-size: 13px; color: var(--text-secondary); font-weight: 600; }

.live-info-box { display: flex; flex-direction: column; gap: 6px; }
.live-topic { margin: 0; font-size: 16px; font-weight: 700; color: var(--text-main); }
.live-meta-row { display: flex; align-items: center; gap: 16px; font-size: 12px; color: var(--text-secondary); font-weight: 500;}
.meta-time { display: flex; align-items: center; gap: 4px; color: var(--primary-color); }
.meta-participants { display: flex; align-items: center; gap: 4px; color: #10B981; }
.meta-participants.pending { color: var(--text-secondary); }

.live-card-action {
  margin-left: 16px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-width: 132px;
}

/* 正在进行：呼吸按钮 */
.pulse-btn {
  padding: 10px 20px; font-size: 14px;
  animation: pulse-ring 2s infinite;
}
@keyframes pulse-ring {
  0% { box-shadow: 0 0 0 0 rgba(59, 108, 255, 0.4); }
  70% { box-shadow: 0 0 0 6px rgba(59, 108, 255, 0); }
  100% { box-shadow: 0 0 0 0 rgba(59, 108, 255, 0); }
}


/* =========== 3. 图文分栏 (极简锁死) =========== */
.qa-main-grid {
  display: grid;
  grid-template-columns: 320px minmax(280px, 1fr) minmax(360px, 1.4fr);
  gap: 20px;
  flex: 1; min-height: 0; overflow: hidden;
}

.panel-col {
  display: flex; flex-direction: column; padding: 24px; min-height: 0; overflow: hidden;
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

/* --- 左侧表单 --- */
.form-group { margin-bottom: 16px; display: flex; flex-direction: column; }
.form-group.flex-1 { flex: 1; margin-bottom: 20px; }

.modern-select :deep(.el-input__wrapper),
.modern-input :deep(.el-input__wrapper) {
  background-color: #F7F8FA; border-radius: 10px; box-shadow: none; border: 1px solid transparent; height: 42px; padding: 0 14px; transition: 0.3s;
}
.modern-textarea :deep(.el-textarea__inner) {
  background-color: #F7F8FA; border-radius: 10px; box-shadow: none; border: 1px solid transparent; padding: 12px 14px; transition: 0.3s; resize: none; font-family: inherit; height: 100%;
}
:deep(.el-input__wrapper.is-focus),
:deep(.el-textarea__inner:focus) { background-color: var(--bg-white); border-color: var(--primary-color); box-shadow: 0 0 0 3px rgba(59, 108, 255, 0.1); }

.teacher-hint { font-size: 12px; color: var(--text-secondary); margin-top: 8px; margin-left: 4px; display: flex; align-items: center; gap: 4px; }
.submit-btn { width: 100%; padding: 12px; font-size: 15px; }

/* --- 中间列表 --- */
.question-list { display: flex; flex-direction: column; gap: 12px; }
.question-item {
  padding: 16px; border: 1px solid var(--border-light); border-radius: 14px;
  background: #F7F8FA; cursor: pointer; transition: 0.25s;
  display: flex; flex-direction: column; gap: 8px;
}
.question-item:hover { background: var(--bg-white); border-color: #DCE5FF; }
.question-item.is-active { background: #F0F4FF; border-color: var(--el-color-primary); box-shadow: 0 4px 12px rgba(26,98,255,0.08); }

.q-item-header { display: flex; justify-content: space-between; align-items: center; }
.q-time { font-size: 13px; color: var(--text-secondary); }
.q-title { font-size: 14px; font-weight: 600; color: var(--text-main); line-height: 1.4; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.q-course { font-size: 12px; color: var(--text-secondary); }

.empty-hint { padding: 40px 0; text-align: center; color: var(--text-secondary); font-size: 13px; }

/* --- 右侧详情 (Chat Bubble) --- */
.detail-col { padding: 0; } 
.detail-header-box { padding: 24px; border-bottom: 1px solid var(--border-light); background: var(--bg-white); }
.detail-title-row { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; margin-bottom: 8px; }
.detail-title { margin: 0; font-size: 18px; font-weight: 700; color: var(--text-main); line-height: 1.4; }
.detail-meta { font-size: 12px; color: var(--text-secondary); display: block; margin-bottom: 16px; }

.question-bubble {
  background: #F7F8FA; padding: 16px; border-radius: 14px; border-top-left-radius: 4px;
}
.question-bubble p { margin: 0; font-size: 14px; color: var(--text-main); line-height: 1.6; white-space: pre-wrap; }

.messages-area { padding: 24px; display: flex; flex-direction: column; gap: 20px; }

.msg-bubble { display: flex; flex-direction: column; max-width: 90%; }
.msg-bubble.teacher { align-self: flex-start; }
.msg-bubble.mine-reply { align-self: flex-end; align-items: flex-end; }

.msg-sender { font-size: 12px; font-weight: 600; margin-bottom: 6px; }
.teacher .msg-sender { color: var(--primary-color); }
.mine-reply .msg-sender { color: var(--text-secondary); }

.msg-content { padding: 14px 18px; border-radius: 16px; font-size: 14px; line-height: 1.6; }
.teacher .msg-content { background: #F0F4FF; color: var(--text-main); border-top-left-radius: 4px; }
.mine-reply .msg-content { background: #F7F8FA; color: var(--text-main); border-top-right-radius: 4px; }
.msg-content p { margin: 0; white-space: pre-wrap; }

.empty-state {
  flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center;
}
.el-empty { padding: 0; --el-empty-description-margin-top: 0; }
.empty-state p { color: var(--text-secondary); font-size: 14px; }

/* =========== 响应式 =========== */
@media (max-width: 1200px) {
  .qa-main-grid { grid-template-columns: 280px 1fr; overflow-y: auto; grid-auto-rows: minmax(390px, 1fr) }
  .detail-col { grid-column: span 2; }
}

@media (max-width: 768px) {
  .live-meetings-grid { grid-template-columns: 1fr; }
  .live-card-main { flex-direction: column; align-items: flex-start; }
  .live-card-action { margin-left: 0; margin-top: 12px; width: 100%; }
  .live-card-action button { width: 100%; justify-content: center; }
  .qa-main-grid { grid-template-columns: 1fr; overflow-y: auto; }
  .detail-col { grid-column: auto; }
  .panel-col { overflow: visible; min-height: 400px; }
}
</style>
