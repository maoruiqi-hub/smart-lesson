<script setup lang="ts">
import WorkspaceShell from '../../components/shared/WorkspaceShell.vue'
import { computed, onBeforeUnmount, onMounted, provide, ref, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { useUserStore } from '../../stores/user'
import { getWeeklyOverview } from '../../api/student'
import { getNotifications, type Notification } from '../../api/notifications'
import { getConversations, type Conversation } from '../../api/messages'
import { getStudentQaMeetings, type QaMeeting } from '../../api/qa'
import {
  Bell,
  Calendar,
  ChatDotRound,
  Document,
  Files,
  HomeFilled,
  MagicStick,
  Notebook,
  Reading,
  Setting,
  TrendCharts,
} from '@element-plus/icons-vue'

import ProfileMenu from '../../components/shared/ProfileMenu.vue'
import JoinClassForm from '../../components/student/JoinClassForm.vue'
import { currentClass, refreshStudentClasses, resetStudentClass, studentScope } from '../../stores/studentClass'
import { studentClassKey } from '../../stores/authStorage'
import { openCamp } from '../../api/camp'
import {
  campBridge,
  resetCampBridge,
  retryCampEntry,
  returnToCamp as exchangeCampReturn,
  switchCampClass,
  syncCampEnabled,
  syncCampReturn,
} from '../../stores/campBridge'

const router = useRouter()
const route = useRoute()
const joinDialog = ref(false)
const campBusy = ref(false)
const campEnabled = computed(() => campBridge.enabled)
syncCampEnabled()

function parseClassId(value: unknown) {
  return typeof value === 'string' && /^[1-9][0-9]{0,14}$/.test(value) ? Number(value) : undefined
}

function storedStudentClassId(userId?: number) {
  try {
    const saved = JSON.parse(sessionStorage.getItem(studentClassKey) || 'null')
    return saved && saved.userId === userId && Number.isInteger(saved.classId) ? saved.classId as number : undefined
  } catch {
    sessionStorage.removeItem(studentClassKey)
    return undefined
  }
}

async function openAfterExchange(exchange: () => ReturnType<typeof retryCampEntry>) {
  if (campBusy.value) return
  campBusy.value = true
  try {
    const result = await exchange()
    if (result.ok) openCamp(result.session)
    else if (result.reason === 'unauthorized') await router.replace('/login')
  } finally {
    campBusy.value = false
  }
}

const returnToCamp = () => openAfterExchange(exchangeCampReturn)
const retryCamp = () => openAfterExchange(retryCampEntry)

async function applyCampReturnQuery(previousClass: number | undefined) {
  if (route.query.from !== 'camp') return
  const requested = parseClassId(route.query.classId)
  const query = { ...route.query }
  delete query.from
  delete query.classId
  const result = await syncCampReturn(requested, previousClass)
  if (result && !result.ok && result.reason === 'unauthorized') {
    await router.replace('/login')
    return
  }
  await router.replace({ path: route.path, query })
}

async function changeClass(id: number) {
  for (const parent of ['/student/courses', '/student/tasks', '/student/qa']) {
    if (route.path.startsWith(parent + '/')) {
      await router.replace(parent)
    }
  }
  const previous = studentScope.classId
  if (previous === id) return
  const autoEnter = campBridge.autoEnter
  const result = await switchCampClass(id, previous)
  if (result?.ok) {
    if (autoEnter) openCamp(result.session)
  } else if (result && !result.ok && result.reason === 'unauthorized') {
    await router.replace('/login')
  }
}

const userStore = useUserStore()

const user = computed(() => userStore.state.user)
const profile = computed(() => (user.value?.profile || {}) as Record<string, unknown>)
const profileInfo = computed(() => {
  const grade = profile.value.grade || profile.value.title
  return [
    { label: '学号', value: String(profile.value.studentNo || '未绑定学号') },
    { label: '学校', value: String(profile.value.school || '未填写学院') },
    ...(grade ? [{ label: '年级', value: String(grade) }] : []),
  ]
})
const displayName = computed(() => user.value?.realName || user.value?.username || '同学')
const avatarSrc = computed(() => user.value?.avatarUrl || '')

function handleUserCommand(command: string) {
  if (command === 'settings') {
    router.push('/student/settings')
    return
  }
  if (command === 'logout') {
    resetStudentClass()
    resetCampBridge()
    userStore.logout()
  }
}

onMounted(async () => {
  if (!await userStore.fetchUser()) {
    await router.replace('/login')
    return
  }
  syncCampEnabled()
  const campQuery = route.query.from === 'camp'
  const requestedClass = campQuery ? parseClassId(route.query.classId) : undefined
  const previousClass = studentScope.classId ?? storedStudentClassId(user.value?.id)
  await refreshStudentClasses(requestedClass)
  if (campQuery) await applyCampReturnQuery(previousClass)
})

watch(() => [route.query.from, route.query.classId], async () => {
  if (route.query.from !== 'camp') return
  const requestedClass = parseClassId(route.query.classId)
  const previousClass = studentScope.classId ?? storedStudentClassId(user.value?.id)
  await refreshStudentClasses(requestedClass)
  await applyCampReturnQuery(previousClass)
})

watch(() => user.value?.id, (id, previous) => {
  if (previous && previous !== id) resetStudentClass()
})

// ================= 本周学习概览数据 =================
const weeklyStudyHours = ref(0)
const weeklyStudySeconds = ref(0)
const continuousStudyDays = ref(0)
const studyDaysThisWeek = ref(0)
const weeklyReady = ref(false)

async function fetchWeeklyOverview() {
  try {
    const id = studentScope.classId
    weeklyReady.value = false
    weeklyStudyHours.value = continuousStudyDays.value = studyDaysThisWeek.value = 0
    if (!id) return
    const res = await getWeeklyOverview(id)
    if (studentScope.classId !== id) return
    weeklyStudyHours.value = res.data?.weeklyStudyHours ?? 0
    weeklyStudySeconds.value = res.data?.weeklyStudySeconds ?? 0
    continuousStudyDays.value = res.data?.continuousStudyDays ?? 0
    studyDaysThisWeek.value = res.data?.studyDaysThisWeek ?? 0
    weeklyReady.value = true
  } catch {
    // handled by interceptor
  }
}

// ================= 未读消息数量 =================
const unreadMessageCount = ref(0)
const scheduledMeetingCount = ref(0)

async function loadUnreadMessageCount() {
  try {
    const res = await getConversations()
    const conversations = res.data || []
    unreadMessageCount.value = conversations.reduce((sum: number, c: Conversation) => sum + (c.unreadCount || 0), 0)
  } catch {
    unreadMessageCount.value = 0
  }
}

async function loadScheduledMeetingCount() {
  try {
    const res = await getStudentQaMeetings()
    const meetings = res.data || []
    scheduledMeetingCount.value = meetings.filter((meeting: QaMeeting) => meeting.classId === studentScope.classId && meeting.status === 'SCHEDULED').length
  } catch {
    scheduledMeetingCount.value = 0
  }
}

// 提供给子组件刷新未读数的函数
provide('refreshUnreadCount', loadUnreadMessageCount)

// 定时刷新未读数
let refreshTimer: ReturnType<typeof setInterval> | null = null

watch(() => studentScope.classId, () => {
  fetchWeeklyOverview()
  loadScheduledMeetingCount()
})

onMounted(() => {
  loadNotifications()
  loadUnreadMessageCount()
  loadScheduledMeetingCount()
  window.addEventListener('focus', handleWindowFocus)
  // 每30秒刷新一次未读数
  refreshTimer = setInterval(() => {
    loadUnreadMessageCount()
    loadScheduledMeetingCount()
  }, 30000)
})

onBeforeUnmount(() => {
  if (refreshTimer) {
    clearInterval(refreshTimer)
  }
  window.removeEventListener('focus', handleWindowFocus)
  if (qaBadgeTimer !== null) {
    window.clearInterval(qaBadgeTimer)
    qaBadgeTimer = null
  }
})

const navItems = [
  { path: '/student/home', label: '首页', icon: HomeFilled },
  { path: '/student/courses', label: '我的课程', icon: Reading },
  { path: '/student/tasks', label: '任务中心', icon: Notebook },
  { path: '/student/resources', label: '资源学习', icon: Files },
  { path: '/student/grades', label: '成绩反馈', icon: TrendCharts },
  { path: '/student/reports', label: '学习报告', icon: Document },
  { path: '/student/qa', label: '互动答疑', icon: ChatDotRound, badge: () => scheduledMeetingCount.value },
  { path: '/student/messages', label: '学生私信', icon: Bell, badge: () => unreadMessageCount.value },
  { path: '/student/ai-assistant', label: 'AI 助理', icon: MagicStick },
  { path: '/student/settings', label: '个人设置', icon: Setting },
]

// ================= 消息通知交互逻辑 =================
interface NotificationMsg {
  id: number
  title: string
  content: string
  time: string
  type: 'warning' | 'course' | 'reply'
  isRead: boolean
  detail: string
}

const notifications = ref<NotificationMsg[]>([])
const notificationsLoading = ref(false)

async function loadNotifications() {
  notificationsLoading.value = true
  try {
    const res = await getNotifications()
    notifications.value = (res.data || []).map((n: Notification) => ({
      id: n.id,
      title: n.title,
      content: n.content || '',
      time: formatNotificationTime(n.createdAt),
      type: (n.type === 'TASK_DUE' ? 'warning' : n.type === 'GRADE' ? 'course' : 'reply') as 'warning' | 'course' | 'reply',
      isRead: n.isRead,
      detail: n.content || '',
    }))
  } catch {
    notifications.value = []
  } finally {
    notificationsLoading.value = false
  }
}

function formatNotificationTime(time: string): string {
  if (!time) return ''
  const d = new Date(time)
  const now = new Date()
  const diffMs = now.getTime() - d.getTime()
  const diffMinutes = Math.floor(diffMs / (1000 * 60))
  if (diffMinutes < 1) return '刚刚'
  if (diffMinutes < 60) return `${diffMinutes} 分钟前`
  const diffHours = Math.floor(diffMinutes / 60)
  if (diffHours < 24) return `${diffHours} 小时前`
  const diffDays = Math.floor(diffHours / 24)
  if (diffDays < 2) return '昨天'
  return `${(d.getMonth() + 1).toString().padStart(2, '0')}-${d.getDate().toString().padStart(2, '0')}`
}

let qaBadgeTimer: number | null = null

function handleWindowFocus() {
  void refreshStudentClasses()
  loadScheduledMeetingCount()
}

// qaBadgeTimer is handled in the main onMounted/onBeforeUnmount
</script>

<template>
  <WorkspaceShell class="wenshu-layout" home="/student/home" nav-label="学生端导航" :items="navItems">
    <template #footer>
      <footer v-if="currentClass && weeklyReady && studyDaysThisWeek" class="sidebar-footer">
        <div class="weekly-label"><el-icon><Calendar /></el-icon>本周学习</div>
        <div class="weekly-figures">
          <strong v-if="weeklyStudySeconds < 60">{{ weeklyStudySeconds }} 秒</strong>
          <strong v-else-if="weeklyStudySeconds < 3600">{{ Math.floor(weeklyStudySeconds / 60) }} 分钟</strong>
          <strong v-else>{{ weeklyStudyHours }} 小时</strong>
          <span>{{ studyDaysThisWeek }} 天</span>
        </div>
        <div class="weekly-streak" v-if="continuousStudyDays > 1">连续学习 <b>{{ continuousStudyDays }} 天</b></div>
      </footer>
    </template>
    <template #context>
      <div v-if="route.name !== 'student-home' || !currentClass || studentScope.classes.length > 1" class="class-switch">

        <el-select v-if="studentScope.classes.length > 1" :model-value="studentScope.classId"
          placeholder="选择学期和教学班" aria-label="学期和教学班" style="width: 290px" @change="changeClass">
          <el-option v-for="item in studentScope.classes" :key="item.id" :value="item.id"
            :label="[item.className.replace(/^Python\s*数据分析\s*·\s*/, '') || item.className,item.semester].filter(Boolean).join(' · ')" />
        </el-select>
        <span v-else-if="currentClass && route.name !== 'student-home'">{{ currentClass.className }} · {{ currentClass.semester }}</span>
        <el-button v-if="route.name !== 'student-home' || !currentClass" text type="primary" :disabled="route.name === 'student-task-quiz'" @click="joinDialog = true">加入教学班</el-button>
      </div>
      <el-button v-if="campEnabled" class="camp-return" text type="primary" :loading="campBusy" @click="returnToCamp">返回营地</el-button>
    </template>
    <template #account>
      <ProfileMenu :display-name="displayName" :avatar-src="avatarSrc" identity="学生端账号"
        :info="profileInfo" settings-label="个人设置" @command="handleUserCommand" />
    </template>
    <div v-if="campEnabled && campBridge.status === 'failed'" class="camp-notice" role="alert">
      <span>{{ campBridge.message }}</span>
      <el-button size="small" :loading="campBusy" @click="retryCamp">重试</el-button>
    </div>
    <el-skeleton v-if="!studentScope.ready" :rows="6" animated />
    <el-empty v-else-if="studentScope.failed" description="未能获取教学班">
      <el-button @click="refreshStudentClasses()">重新加载</el-button>
    </el-empty>
    <RouterView v-else-if="currentClass || route.path === '/student/settings' || route.path === '/student/messages'"
      :key="String(user?.id) + ':' + studentScope.classId + ':' + route.path" />
    <el-empty v-else-if="!studentScope.classes.length" description="尚未加入教学班">
      <el-button type="primary" @click="joinDialog = true">使用邀请码加入</el-button>
    </el-empty>
    <section v-else class="class-choices">
      <h1>选择教学班</h1>
      <el-table :data="studentScope.classes" @row-click="(item: { id: number }) => changeClass(item.id)">
        <el-table-column prop="semester" label="学期" />
        <el-table-column prop="className" label="教学班" />
        <el-table-column width="110"><template #default="{ row }"><el-button link type="primary" @click.stop="changeClass(row.id)">进入班级</el-button></template></el-table-column>
      </el-table>
    </section>
    <el-dialog v-model="joinDialog" title="加入教学班" width="400px" append-to-body destroy-on-close>
      <JoinClassForm dialog @joined="joinDialog = false" @cancel="joinDialog = false" />
    </el-dialog>
  </WorkspaceShell>
</template>

<style scoped>
:global(body) {
  margin: 0; padding: 0; overflow: hidden;
}

/* 仅在学生工作区内启用蓝色，也覆盖挂到 body 的下拉框、对话框和抽屉。 */
:global(body:has(.wenshu-layout)) {
  --el-color-primary: #3b6cff;
  --el-color-primary-rgb: 59, 108, 255;
  --el-color-primary-dark-2: #2955d9;
  --el-color-primary-light-3: #6087ff;
  --el-color-primary-light-5: #9db6ff;
  --el-color-primary-light-7: #c4d3ff;
  --el-color-primary-light-8: #d8e2ff;
  --el-color-primary-light-9: #edf3ff;
  --el-table-row-hover-bg-color: #f4f7ff;
  --el-mask-color: rgb(15 28 58 / 42%);
  --el-text-color-regular: #475569;
  --el-text-color-secondary: #66768b;
  --el-box-shadow-light: 0 4px 15px rgb(32 68 145 / 8%);
  --primary-color: var(--el-color-primary);
  --primary-hover: var(--el-color-primary-dark-2);
}
.wenshu-layout {
  --text-main: #1e293b;
  --text-regular: #475569;
  --border-color: #e2e8f0;
  --bg-page: #f4f7fc;
  --card-shadow: 0 3px 14px rgb(32 68 145 / 5%);
}
.wenshu-layout :deep(.workspace-shell) { background: var(--bg-page) }
.wenshu-layout :deep(.app-main) { scrollbar-color: #b9c6df transparent }
.wenshu-layout :deep(.class-card .icon-green) { color: var(--primary-color) }
.wenshu-layout :deep(.brand img) { filter: hue-rotate(65deg) brightness(1.35) }
.wenshu-layout :deep(.profile-avatar) { --el-avatar-bg-color: var(--el-color-primary-light-9) }
.wenshu-layout :deep(.nav-item.is-active) {
  color: var(--primary-hover);
  background: #e5eeff;
}
.wenshu-layout :deep(:focus-visible) { outline-color: var(--primary-color) }
.wenshu-layout :deep(::selection) { background: #d6e3ff; color: #183367 }
.wenshu-layout :deep(.el-table) {
  --el-table-header-bg-color: #f5f8fe;
  --el-table-row-hover-bg-color: #f3f7ff;
  --el-table-border-color: #e5ecf8;
}
.wenshu-layout :deep(.el-table th) { color: #475569 }
.wenshu-layout :deep(.detail-header .status-chip.primary),
.wenshu-layout :deep(.my-videos .next),
:global(body:has(.wenshu-layout) .info-toggle .action),
:global(body:has(.wenshu-layout) .el-pagination .el-pager li.is-active),
:global(body:has(.wenshu-layout) .el-pagination .el-pager li:hover),
:global(body:has(.wenshu-layout) .el-pagination :is(.btn-prev,.btn-next):enabled:hover) {
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary-dark-2);
}
:global(body:has(.wenshu-layout) .info-toggle:is(:hover,[aria-expanded="true"]) .action) {
  background: var(--el-color-primary-light-8);
}
:global(body:has(.wenshu-layout) .info-toggle:focus-visible) { outline-color: var(--el-color-primary) }
:global(body:has(.wenshu-layout) .mastery-drill .drill.personal a),
:global(body:has(.wenshu-layout) .my-videos a),
:global(body:has(.wenshu-layout) .smart-confirm-dialog.is-primary .el-message-box__status) {
  color: var(--el-color-primary-dark-2);
}
:global(body:has(.wenshu-layout) .smart-confirm-dialog .smart-confirm-primary) {
  background: var(--el-color-primary);
  border-color: var(--el-color-primary);
}
:global(body:has(.wenshu-layout) .smart-confirm-dialog .smart-confirm-primary:is(:hover,:focus)) {
  background: var(--el-color-primary-dark-2);
  border-color: var(--el-color-primary-dark-2);
}

.action-btn { width: 40px; height: 40px; border-radius: 50%; color: var(--text-regular); background: transparent; border: none; cursor: pointer; display: flex; align-items: center; justify-content: center; transition: background-color 0.2s ease, color 0.2s ease; }
.action-btn:hover { background-color: var(--bg-page); color: var(--primary-color); }

/* =========== 🔔 消息通知菜单 (现代重构) =========== */
:global(.notification-dropdown-popper) {
  min-width: 360px; border-radius: 16px !important; box-shadow: 0 14px 40px rgba(15, 23, 42, 0.12) !important;
  padding: 0 !important; border: 1px solid var(--border-color) !important; overflow: hidden;
}

.notification-menu-card { display: flex; flex-direction: column; }

.notification-head {
  display: flex; align-items: center; justify-content: space-between;
  padding: 16px 20px; border-bottom: 1px solid #F1F5F9; background: var(--bg-white);
}
.head-left { display: flex; align-items: center; gap: 8px; }
.head-left strong { color: var(--text-main); font-size: 16px; font-weight: 700; }

.unread-badge { background: #F0F4FF; color: var(--primary-color); padding: 4px 10px; border-radius: 12px; font-size: 11px; font-weight: 700; }
.clear-btn { background: transparent; border: none; color: var(--text-secondary); font-size: 13px; font-weight: 500; cursor: pointer; transition: 0.2s; padding: 4px; }
.clear-btn:hover { color: var(--primary-color); }

.notification-list { display: flex; flex-direction: column; max-height: 380px; overflow-y: auto; padding-bottom: 8px;}
.notification-list::-webkit-scrollbar { width: 4px; }
.notification-list::-webkit-scrollbar-thumb { background: #E5E6EB; border-radius: 4px; }

.empty-notif { padding: 40px 0; display: flex; flex-direction: column; align-items: center; color: var(--text-secondary); font-size: 13px; }
.empty-img { width: 80px; height: 80px; opacity: 0.8; margin-bottom: 8px; }

.notification-item {
  position: relative; width: 100%; display: flex; align-items: flex-start; gap: 14px;
  padding: 16px 20px; border: 0; border-bottom: 1px solid #F8FAFC; background: var(--bg-white);
  color: inherit; cursor: pointer; text-align: left; transition: 0.2s ease;
}
.notification-item:last-child {
  border-bottom: none;
}
.notification-item:hover {
  background: #F8FBFF;
}

/* 🌟 已读状态视觉明显减弱 🌟 */
.notification-item.is-read { opacity: 0.6; background: var(--bg-white); }
.notification-item.is-read:hover { opacity: 1; background: #F8FAFC; }
.notification-item.is-read .notification-content strong { color: var(--text-regular); font-weight: 500; }
.notification-item.is-read .notification-content p { color: var(--text-secondary); }

/* 🌟 加大未读点，彻底隐藏已读点 🌟 */
.notification-dot-wrapper { padding-top: 5px; flex-shrink: 0; width: 10px; display: flex; justify-content: center; }
.notification-dot { display: block; width: 10px; height: 10px; border-radius: 50%; background: var(--primary-color); box-shadow: 0 0 0 3px rgba(26, 98, 255, 0.1); }
.notification-dot.is-warning { background: var(--warning-color); box-shadow: 0 0 0 3px rgba(249, 115, 22, 0.1); }
.notification-dot.is-course { background: var(--success-color); box-shadow: 0 0 0 3px rgba(16, 185, 129, 0.1); }
.notification-dot.is-reply { background: var(--ai-purple); box-shadow: 0 0 0 3px rgba(139, 92, 246, 0.1); }
.notification-dot.is-read-dot { background: transparent; box-shadow: none; }

.notification-content { flex: 1; display: flex; flex-direction: column; gap: 4px; min-width: 0; }
.content-header { display: flex; justify-content: space-between; align-items: center; }
.content-header strong { color: var(--text-main); font-size: 14px; font-weight: 700; line-height: 1.4; }
.content-header time { color: var(--text-secondary); font-size: 12px; }

.notification-content p { margin: 0; color: var(--text-regular); font-size: 13px; line-height: 1.5; padding-right: 16px;}

/* 🌟 放大删除按钮 🌟 */
.delete-action { position: absolute; right: 16px; top: 50%; transform: translateY(-50%); opacity: 0; transition: 0.2s; }
.notification-item:hover .delete-action { opacity: 1; }
.del-btn {
  width: 36px; height: 36px; border-radius: 50%; border: none; background: #FFFFFF;
  color: var(--text-secondary); display: flex; align-items: center; justify-content: center;
  font-size: 18px; cursor: pointer; box-shadow: 0 2px 8px rgba(0,0,0,0.08); transition: 0.2s;
}
.del-btn:hover { color: var(--danger-color); background: #FFECE8; transform: scale(1.05); }

/* 🌟 底部查看全部 🌟 */
.notification-footer {
  width: 100%; padding: 14px; border: 0; border-top: 1px solid var(--border-color);
  background: var(--bg-white); color: var(--primary-color); cursor: pointer;
  font-size: 13px; font-weight: 600; transition: 0.2s ease;
}
.notification-footer:hover { background: #F8FBFF; }


.sidebar-footer {
  margin: 16px;
  padding: 16px;
  border-radius: 12px;
  background: var(--bg-page);
  color: #556781;
  font-size: 13px;
  white-space: nowrap;
}
.weekly-label, .weekly-figures, .weekly-streak { display: flex; align-items: center; gap: 6px }
.weekly-figures, .weekly-streak { justify-content: space-between; margin-top: 8px }
.weekly-figures strong { font-weight: 650; font-size: 19px; color: var(--text-main) }
.weekly-figures span { color: var(--primary-hover) }
.weekly-streak { padding-top: 10px; border-top: 1px solid var(--border-color) }
.weekly-streak b { color: var(--text-main) }
@media (max-height: 650px) { .sidebar-footer { display: none } }

/* =========== 🌟 全局现代弹窗样式 (El-Dialog 覆盖) 🌟 =========== */
:global(.modern-msg-dialog) {
  border-radius: 20px !important; overflow: hidden; box-shadow: 0 20px 60px rgba(0, 0, 0, 0.15) !important;
}
:global(.modern-msg-dialog .el-dialog__header),
:global(.modern-msg-dialog .el-dialog__body),
:global(.modern-msg-dialog .el-dialog__footer) {
  padding: 0 !important; margin: 0 !important;
}

.msg-dialog-header { padding: 24px 24px 16px; background: var(--bg-white); }
.msg-title { margin: 0; font-size: 18px; font-weight: 700; color: var(--text-main); line-height: 1.4; }
.msg-dialog-body { padding: 0 24px 24px; }
.msg-meta-row { display: flex; align-items: center; gap: 12px; margin-bottom: 20px; }
.msg-time-full { font-size: 13px; color: var(--text-secondary); }
.msg-detail-box { background: #F7F8FA; border-radius: 14px; padding: 20px; }
.msg-detail-box p { margin: 0; font-size: 14px; color: var(--text-main); line-height: 1.7; white-space: pre-wrap; }
.msg-dialog-footer { padding: 16px 24px 24px; display: flex; justify-content: center; }
.primary-btn {
  background: var(--primary-color); color: white; border: none;
  padding: 10px 24px; border-radius: 10px; font-size: 14px; font-weight: 600;
  cursor: pointer; transition: 0.3s;
}
.primary-btn.full-width { width: 100%; padding: 12px 0; font-size: 15px; }
.primary-btn:hover { background: var(--primary-hover); }

/* =========== 全部消息大弹窗 =========== */
:global(.all-messages-dialog) {
  border-radius: 18px !important;
  overflow: hidden;
  box-shadow: 0 20px 60px rgba(15, 23, 42, 0.16) !important;
}
:global(.all-messages-dialog .el-dialog__header),
:global(.all-messages-dialog .el-dialog__body) {
  padding: 0 !important;
  margin: 0 !important;
}

.all-messages-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 20px 24px;
  border-bottom: 1px solid var(--border-color);
  background: var(--bg-white);
}
.all-messages-header h3 {
  margin: 0 0 4px;
  color: var(--text-main);
  font-size: 18px;
  font-weight: 700;
}
.all-messages-header span {
  color: var(--text-secondary);
  font-size: 13px;
}
.dialog-close-btn {
  height: 34px;
  padding: 0 14px;
  border: 0;
  border-radius: 8px;
  background: var(--el-color-primary-light-9);
  color: var(--primary-color);
  cursor: pointer;
  font-size: 13px;
  font-weight: 700;
}
.dialog-close-btn:hover {
  background: #e0e7ff;
}

.all-messages-shell {
  display: grid;
  grid-template-columns: 320px minmax(0, 1fr);
  min-height: 440px;
  max-height: 560px;
  background: #f8fafc;
}
.all-messages-list {
  display: flex;
  flex-direction: column;
  overflow-y: auto;
  border-right: 1px solid var(--border-color);
  background: var(--bg-white);
}
.all-message-item {
  width: 100%;
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 16px 18px;
  border: 0;
  border-bottom: 1px solid #f1f5f9;
  background: transparent;
  color: inherit;
  cursor: pointer;
  text-align: left;
  transition: background-color 0.2s ease;
}
.all-message-item:hover,
.all-message-item.active {
  background: #f8fbff;
}
.all-message-item.active {
  background: var(--el-color-primary-light-9);
  border-radius: 10px;
}
.all-message-item.is-read {
  opacity: 0.68;
}
.all-message-item.active.is-read,
.all-message-item.is-read:hover {
  opacity: 1;
}
.all-message-summary {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.all-message-summary strong {
  color: var(--text-main);
  font-size: 14px;
  line-height: 1.35;
}
.all-message-summary span {
  overflow: hidden;
  color: var(--text-regular);
  font-size: 13px;
  line-height: 1.45;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.all-message-summary time {
  color: var(--text-secondary);
  font-size: 12px;
}

.all-message-detail {
  padding: 28px 32px;
  overflow-y: auto;
  background: #f8fafc;
}
.all-message-detail-head {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 18px;
}
.all-message-detail-head time {
  color: var(--text-secondary);
  font-size: 13px;
}
.all-message-detail h4 {
  margin: 0 0 16px;
  color: var(--text-main);
  font-size: 20px;
  line-height: 1.4;
}
.all-message-detail p {
  margin: 0;
  color: var(--text-regular);
  font-size: 14px;
  line-height: 1.8;
  white-space: pre-wrap;
}
.all-message-detail.is-empty {
  display: flex;
  flex-direction: column;
  justify-content: center;
  text-align: center;
}
.all-messages-empty {
  padding: 48px 20px;
  color: var(--text-secondary);
  font-size: 14px;
  text-align: center;
}

@media (max-width: 760px) {
  :global(.all-messages-dialog) {
    width: calc(100vw - 24px) !important;
  }
  .all-messages-shell {
    grid-template-columns: 1fr;
    max-height: 70vh;
  }
  .all-messages-list {
    max-height: 240px;
    border-right: 0;
    border-bottom: 1px solid var(--border-color);
  }
  .all-message-detail {
    padding: 22px;
  }
}
.class-switch { display:flex; gap:18px; align-items:center; min-width:0; flex:1; font-size:14px; color:#526273 }
.class-switch > span { text-overflow: ellipsis; overflow: hidden; white-space: nowrap }
.camp-return { margin-left: auto; flex-shrink: 0 }
.camp-notice {
  display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap;
  margin-bottom: 16px; padding: 10px 14px; border: 1px solid #f0d9c8; border-radius: 10px;
  background: #fff8f2; color: #7a4322; font-size: 14px; line-height: 1.6; overflow-wrap: anywhere;
}
.class-choices { max-width:850px; width:100%; margin:20px auto; }
.class-choices h1 { font-size:21px; margin-bottom:18px }

@media (max-width: 860px) {
  .class-switch { gap: 8px }
}
@media (max-width: 680px) {
  .class-switch { flex: 1 1 100% }
  .class-switch .el-select { flex: 1; min-width: 0 }
}
.wenshu-layout :deep(.page-title){font-weight:650;color:var(--text-main);font-size:22px}
.wenshu-layout :deep(.modern-card){border:1px solid var(--border-color);box-shadow:none;border-radius:10px}
@media(max-width:760px){
 .wenshu-layout :deep(.page-title){font-size:19px}
 .wenshu-layout :deep(.segmented-control){flex-wrap:wrap;gap:4px;width:100%;min-width:0}
 .wenshu-layout :deep(.segment-btn){padding:7px 10px;font-size:13px;min-width:0}
 .wenshu-layout :deep(.toolbar-area){width:100%;min-width:0}
}
</style>
