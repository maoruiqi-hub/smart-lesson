<script setup lang="ts">
import WorkspaceShell from '../../components/shared/WorkspaceShell.vue'
import {
  Bell, Calendar, ChatDotRound, Connection, Document, Files, HomeFilled,
  Key, MagicStick, Notebook, OfficeBuilding, Reading, TrendCharts, User, VideoPlay,
} from '@element-plus/icons-vue'
import ProfileMenu from '../../components/shared/ProfileMenu.vue'
import TeachingAi from '../../components/teacher/TeachingAi.vue'
import { computed, onMounted, provide, ref, watch } from 'vue'
import { teaching, semesters, semesterClasses, refreshTeaching, selectScope } from '../../stores/teaching'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '../../stores/user'
import { getConversations } from '../../api/messages'

const menuItems = [
  { label: '工作台', icon: HomeFilled, path: '/teacher/workbench' },
  { label: '备课中心', icon: Calendar, path: '/teacher/assistant' },
  { label: '知识图谱', icon: Connection, path: '/teacher/knowledge-graph' },
  { label: '教学资源', icon: Files, path: '/teacher/resources' },
  { label: '任务中心', icon: Notebook, path: '/teacher/tasks' },
  { label: '题库组卷', icon: Document, path: '/teacher/exams' },
  { label: '成绩分析', icon: TrendCharts, path: '/teacher/grades' },
  { label: '互动答疑', icon: ChatDotRound, path: '/teacher/qa' },
  { label: '视频学习', icon: VideoPlay, path: '/teacher/video-study' },
  { label: '课程建设', icon: Reading, path: '/teacher/courses' },
  { label: '班级管理', icon: OfficeBuilding, path: '/teacher/classes' },
  { label: '学生管理', icon: User, path: '/teacher/students' },
]

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const displayName = computed(() => userStore.state.user?.realName || userStore.state.user?.username || '老师')
const resolveAssetUrl = (url: string) => {
  if (!url) return ''
  if (/^(https?:|data:|blob:)/.test(url)) return url
  const apiBase = import.meta.env.VITE_API_BASE_URL || ''
  return apiBase ? `${apiBase.replace(/\/$/, '')}${url.startsWith('/') ? url : `/${url}`}` : url
}
const avatarUrl = computed(() => resolveAssetUrl(userStore.state.user?.avatarUrl || ''))
const profileInfo = computed(() => {
  const user = userStore.state.user
  const profile = user?.profile
  return [
    { label: '工号', value: String(profile?.teacherNo || user?.username || '未绑定工号') },
    { label: '学校', value: String(profile?.school || '未填写') },
    { label: '院系', value: String(profile?.department || '未填写') },
    ...(profile?.title ? [{ label: '职称', value: String(profile.title) }] : []),
  ]
})
const unreadMessageCount = ref(0)

const loadMessageBadge = async () => {
  try {
    const response = await getConversations()
    unreadMessageCount.value = (response.data || []).reduce((total, item) => total + Number(item.unreadCount || 0), 0)
  } catch {
    unreadMessageCount.value = 0
  }
}

provide('refreshUnreadCount', loadMessageBadge)

const scopeGuard = ref<(() => Promise<boolean>) | null>(null)
provide('teacherScopeGuard', scopeGuard)
const ready = ref(false)
const failed = ref(false)
function scopeName(c: {className:string;semester:string}){
  const name=c.className.replace(/^Python\s*数据分析\s*·\s*/, '') || c.className
  return !teaching.semester && semesters.value.length>1 ? name+' · '+c.semester : name
}
const preparing = computed(() => route.path === '/teacher/assistant')
const availableClasses = computed(() => preparing.value ? semesterClasses.value.filter(c=>c.status==='OPEN') : semesterClasses.value)
// 备课页只显示可用班级。默认第一班不写入全局筛选。
const displayedClass = computed(() => preparing.value
  ? availableClasses.value.find(c=>c.id===teaching.classId)?.id ?? availableClasses.value[0]?.id
  : teaching.classId ?? 0)
const coursePage = computed(() => route.name==='teacher-task-submissions' || route.path.startsWith('/teacher/courses') ||
  ['api-keys','knowledge-graph','classes','profile','messages'].includes(route.path.split('/')[2] ?? ''))
async function setupScope() {
  failed.value = false
  try {
    const user = await userStore.fetchUser()
    if (!user) { await router.replace('/login'); return }
    await refreshTeaching(user.id)
    applyLinkedScope()
    ready.value = true
  } catch { failed.value = true }
}
function applyLinkedScope() {
  const id = Number(route.query.classId)
  if (!['/teacher/exams','/teacher/qa','/teacher/workbench','/teacher/grades','/teacher/video-study','/teacher/assistant','/teacher/tasks','/teacher/students','/teacher/resources'].includes(route.path) || !id || !userStore.state.user) return
  const target = teaching.classes.find(c=>c.id===id)
  if (target && (!preparing.value || target.status==='OPEN')) selectScope(userStore.state.user.id, target.semester, target.id)
}
async function switchScope(semester: string, id: number | null) {
  const user = userStore.state.user
  if (!user) return
  if (scopeGuard.value && !await scopeGuard.value()) return
  if (route.path.endsWith('/submissions')) {
    if (await router.replace('/teacher/tasks')) return
  } else if (route.query.classId && route.path!=='/teacher/grades') {
    if (await router.replace({path:route.path,query:{...route.query,classId:undefined,lesson:undefined}})) return
  }
  if (route.path === '/teacher/grades') await router.replace({path:route.path,query:{tab:route.query.tab}})
  selectScope(user.id, semester || '', id || null)
}
onMounted(() => {
  void setupScope()
  void loadMessageBadge()
})

watch([() => route.path, () => route.query.classId], () => {
  applyLinkedScope()
  void loadMessageBadge()
})
const toastMessage = ref('')
let toastTimer: number | undefined

const showToast = (message: string) => {
  toastMessage.value = message
  window.clearTimeout(toastTimer)
  toastTimer = window.setTimeout(() => {
    toastMessage.value = ''
  }, 1600)
}

provide('showTeacherToast', showToast)

function handleUserCommand(command: string, openAi: () => void) {
  switch (command) {
    case 'settings': return router.push('/teacher/profile')
    case 'messages': return router.push('/teacher/messages')
    case 'ai': return openAi()
    case 'agent': return router.push('/teacher/api-keys')
    case 'logout': return userStore.logout()
  }
}

// Only the call room owns the full viewport.
const flush = computed(() => route.name === 'teacher-qa-meeting')
</script>

<template>
  <WorkspaceShell class="teacher-admin-layout" home="/teacher" nav-label="教师端导航" :items="menuItems" :flush="flush">
    <template #context>
      <div v-if="ready" class="scope-bar" :class="{ 'course-only': coursePage }">
        <span class="course-name" :title="teaching.course?.courseName">{{ teaching.course?.courseName }}</span>
        <template v-if="!coursePage">
          <el-select aria-label="当前学期" :model-value="teaching.semester" placeholder="全部学期" class="term" @change="switchScope($event,null)">
            <el-option label="全部学期" value="" />
            <el-option v-for="s in semesters" :key="s" :label="s" :value="s"/>
          </el-select>
          <el-select aria-label="当前教学班" :model-value="displayedClass" class="room" @change="switchScope(teaching.semester,$event)">
            <el-option v-if="!preparing" label="全部教学班" :value="0"/>
            <el-option v-for="c in availableClasses" :key="c.id" :label="scopeName(c)" :value="c.id"/>
          </el-select>
        </template>
      </div>
    </template>
    <template #account>
      <!-- Keep AI status mounted independently of the dropdown's visibility. -->
      <TeachingAi v-slot="{ label, open }">
        <RouterLink to="/teacher/messages" class="inbox-link" :aria-label="unreadMessageCount ? '私信，未读 ' + unreadMessageCount + ' 条' : '私信'" title="私信">
          <el-badge :hidden="!unreadMessageCount" is-dot><el-icon :size="19"><Bell /></el-icon></el-badge>
        </RouterLink>
        <ProfileMenu :display-name="displayName" :avatar-src="avatarUrl" identity="教师端账号"
          :info="profileInfo" settings-label="个人中心"
          @command="handleUserCommand($event, open)">
          <el-dropdown-item command="messages" class="message-action">
            <el-icon><Bell /></el-icon>消息
            <span v-if="unreadMessageCount" class="message-badge">{{ unreadMessageCount }}</span>
          </el-dropdown-item>
          <el-dropdown-item command="ai" class="ai-action">
            <el-icon><MagicStick /></el-icon>{{ label }}
          </el-dropdown-item>
          <el-dropdown-item command="agent">
            <el-icon><Key /></el-icon>外部 Agent
          </el-dropdown-item>
        </ProfileMenu>
      </TeachingAi>
    </template>
    <template #overlay>
      <Transition name="toast-fade">
        <div v-if="toastMessage" class="toast">
          <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2">
            <circle cx="12" cy="12" r="10"></circle>
            <path d="M12 8v4M12 16h.01"></path>
          </svg>
          {{ toastMessage }}
        </div>
      </Transition>
    </template>
    <router-view v-if="ready" :key="coursePage ? route.path : route.path + teaching.semester + teaching.classId" />
    <el-result v-else-if="failed" icon="warning" title="无法读取课程与教学班"><template #extra><el-button @click="setupScope">重试</el-button></template></el-result>
    <el-skeleton v-else :rows="6" animated />
  </WorkspaceShell>
</template>

<style scoped>
.inbox-link { display:grid; place-items:center; width:34px; height:34px; color:#526273; border-radius:8px }
.inbox-link:hover,.inbox-link.router-link-active { background:#eaf7f4; color:#077466 }
.inbox-link .el-badge { display:flex }
.scope-bar { min-width:0; display:flex; align-items:center; gap:12px; flex:1; color:#526273; font-size:14px }
.course-name { white-space:nowrap; overflow:hidden; text-overflow:ellipsis; margin-right:6px }
.scope-bar .el-select { width:auto; max-width:240px; flex-shrink:0 }
@media (min-width:681px) {
  .scope-bar :deep(.el-select__placeholder) { position:static; transform:none; width:auto; max-width:200px }
  .scope-bar :deep(.el-select__selection) { flex-wrap:nowrap }
}
.scope-bar :deep(.el-select__wrapper) {
  background:transparent; box-shadow:none; border-radius:8px; padding-inline:10px; gap:6px;
}
.scope-bar :deep(.el-select__wrapper:hover) { background:#f5f7f8 }
.scope-bar :deep(.el-select__wrapper.is-focused) { box-shadow:0 0 0 1px var(--el-color-primary) inset }
.scope-bar :deep(.el-select__placeholder) { color:#526273 }
@media(max-width:1080px) {
  .scope-bar:not(.course-only) .course-name { display:none }
}
.message-badge {
  margin-left:auto; padding:2px 6px; line-height:1.2; background:#fce9e9;
  border-radius:10px; color:#b32533; font-size:12px;
}

/* --- 修复的 Toast 样式 --- */
.toast {
  position: absolute;
  top: 76px; /* 位于 Topbar 下方 */
  left: 50%;
  transform: translateX(-50%);
  z-index: 3000;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 20px;
  background: #077466;
  border: none;
  border-radius: 8px;
  color: #ffffff;
  font-size: 14px;
  font-weight: 500;
  box-shadow: 0 4px 16px rgba(69, 185, 170, 0.3);
}

.toast svg {
  color: #ffffff;
}

/* Toast 动画 */
.toast-fade-enter-active,
.toast-fade-leave-active {
  transition: all 0.3s cubic-bezier(0.2, 0, 0, 1);
}

.toast-fade-enter-from,
.toast-fade-leave-to {
  opacity: 0;
  transform: translate(-50%, -16px);
}
@media (max-width:860px) {
  .scope-bar { gap:8px }
}
@media (max-width:680px) {
  .scope-bar:not(.course-only) { flex:1 1 100% }
  .scope-bar .el-select { flex:1; min-width:0 }
  .scope-bar .term { flex:0 1 45% }
  .scope-bar .el-select { max-width:none }
}
</style>
