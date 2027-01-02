<script setup lang="ts">
import AuthFrame from './AuthFrame.vue'
import { isTeacherEntry } from '../../router/entry'
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '../../stores/user'
import { openCamp } from '../../api/camp'
import { storedToken } from '../../stores/authStorage'
import { consumeLoginNotice } from '../../stores/loginNotice'
import {
  campBridge,
  connectCamp,
  resetCampBridge,
  setCampReason,
  syncCampEnabled,
} from '../../stores/campBridge'
import {
  currentClass,
  refreshStudentClasses,
  resetStudentClass,
  studentScope,
} from '../../stores/studentClass'

const router = useRouter()
const userStore = useUserStore()

const studentSession = computed(() => userStore.state.user?.userType === 'STUDENT' && !!userStore.state.token)
type LoginEntry = 'student' | 'teacher'
const entry = ref<LoginEntry>(isTeacherEntry(router.currentRoute.value.query.next) || studentSession.value ? 'teacher' : 'student')
const teacherEntry = computed(() => entry.value === 'teacher')
const noticeMessage = ref(consumeLoginNotice())
const account = ref('')
const password = ref('')
const remember = ref(true)
const isSubmitting = ref(false)
const errorMessage = ref('')

const canSubmit = computed(() => account.value.trim() !== '' && password.value.trim() !== '')
const positiveId = (value: unknown) => typeof value === 'string' && /^[1-9][0-9]{0,14}$/.test(value) ? value : undefined

function selectEntry(nextEntry: LoginEntry) {
  entry.value = nextEntry
  errorMessage.value = ''
}

function campTargetPath(value: unknown) {
  if (value === 'tasks') return '/student/tasks'
  if (value === 'grades') return '/student/grades'
  if (value === 'home') return '/student/home'
  return undefined
}

async function enterStudentWorkspace() {
  const query = router.currentRoute.value.query
  resetStudentClass()
  resetCampBridge()
  if (query.next === 'chat') {
    await router.push('/student/ai-assistant')
    return
  }
  if (query.next === 'camp') {
    const path = campTargetPath(query.target)
    const classId = positiveId(query.classId)
    if (path && classId) {
      await router.push({ path, query: { from: 'camp', classId } })
      return
    }
  }
  if (!syncCampEnabled()) {
    await router.push('/student/home')
    return
  }
  await refreshStudentClasses()
  if (studentScope.failed) {
    setCampReason('classes-failed')
    await router.replace('/student/home')
    return
  }
  if (!studentScope.classes.length) {
    setCampReason('no-classes')
    await router.replace('/student/home')
    return
  }
  const classId = currentClass.value?.id
  if (!classId) {
    setCampReason('no-class')
    campBridge.autoEnter = true
    await router.replace('/student/home')
    return
  }
  const result = await connectCamp(classId, storedToken())
  if (result.ok) {
    openCamp(result.session)
    return
  }
  if (result.reason === 'unauthorized') {
    errorMessage.value = result.message || '文枢登录已失效，请重新登录'
    return
  }
  await router.replace('/student/home')
}

const handleSubmit = async () => {
  errorMessage.value = ''
  noticeMessage.value = ''

  if (!canSubmit.value) {
    errorMessage.value = '请输入账号和密码'
    return
  }

  isSubmitting.value = true

  try {
    const user = await userStore.login({
      username: account.value.trim(),
      password: password.value,
    }, remember.value, teacherEntry.value)

    if (user.userType === 'TEACHER') {
      const {next,batch,tab,classId,view,action,node,knowledgeNodeId,taskId,studentId,report,lesson,reteach}=router.currentRoute.value.query
      const id=(value:unknown)=>typeof value==='string' && /^[1-9][0-9]{0,14}$/.test(value)?value:undefined
      const page = router.currentRoute.value.query.page
      if (next === 'teacher' && typeof page === 'string' && page.startsWith('/teacher/') &&
          router.resolve(page).matched.some(record => record.path === '/teacher')) {
        const status = router.currentRoute.value.query.status
        router.replace({path: page, query: {
          classId:id(classId), tab: page === '/teacher/exams' && (tab === 'classes' || tab === 'papers') ? tab : undefined,
          status: page === '/teacher/qa' && status === 'OPEN' ? status : undefined,
        }})
      } else if(next==='grading' && id(taskId)){
        router.replace({name:'teacher-task-submissions',params:{taskId:id(taskId)},query:{classId:id(classId),studentId:id(studentId)}})
      } else if(next==='knowledge'){
        router.replace({path:'/teacher/knowledge-graph',query:{
          classId:id(classId),knowledgeNodeId:id(knowledgeNodeId)??id(node),view:view==='globe'||view==='list'||view==='mastery'?view:undefined,action:action==='import'?'import':undefined,
          node:typeof node==='string'?node.slice(0,100):undefined
        }})
      } else if(next==='keys'){
        router.replace('/teacher/api-keys')
      } else if(next==='paper'){
        router.replace({path:'/teacher/exams',query:{tab:'papers',action:'ai',classId:id(classId)}})
      } else if (next==='grades') {
        router.replace({path:'/teacher/grades',query:{
          studentId:id(studentId),taskId:id(taskId),tab:typeof tab==='string' && ['student','tasks','analysis','mastery','weights'].includes(tab)?tab:undefined,
          classId:typeof classId==='string' && /^[1-9][0-9]*$/.test(classId)?classId:undefined,
        }})
      } else if (next==='assistant') {
        router.replace({path:'/teacher/assistant',query:typeof batch==='string' && /^[0-9a-f]{64}$/.test(batch) ? {batch} : {
          report:typeof report==='string'&&/^[a-f0-9]{64}$/.test(report)?report:undefined,
          lesson:typeof lesson==='string'&&/^[a-zA-Z0-9_-]{1,100}$/.test(lesson)?lesson:undefined,
          reteach:id(reteach),taskId:id(taskId),tab:typeof tab==='string' && ['today','evidence','review','checks','notes'].includes(tab)?tab:undefined,
          classId:typeof classId==='string' && /^[1-9][0-9]*$/.test(classId)?classId:undefined
        }})
      } else router.push('/teacher')
    } else {
      await enterStudentWorkspace()
    }
  } catch (err: any) {
    errorMessage.value = err?.message || '登录失败，请重试'
  } finally {
    isSubmitting.value = false
  }
}

</script>

<template>
  <AuthFrame title="文枢" subtitle="欢迎回来，请登录您的账户">
    <span id="login-mode" class="login-mode">{{ teacherEntry ? '教师登录' : '登录文枢' }}</span>
    <div class="role-switch" role="group" aria-label="选择登录入口">
      <button type="button" class="role-option" :aria-pressed="entry === 'student'"
        :class="{ active: entry === 'student' }" @click="selectEntry('student')">学生入口</button>
      <button type="button" class="role-option" :aria-pressed="entry === 'teacher'"
        :class="{ active: entry === 'teacher' }" @click="selectEntry('teacher')">教师入口</button>
    </div>
    <div v-if="noticeMessage" class="login-notice" role="status">{{ noticeMessage }}</div>
    <p v-if="studentSession" class="switch-account">
      {{ teacherEntry ? '当前为学生账号，登录后将切换到教师端。' : '当前已登录学生账号，登录后将切换到新账号。' }}
      <RouterLink to="/student/home">继续使用学生端</RouterLink>
    </p>
    <form class="login-form" aria-labelledby="login-mode" @submit.prevent="handleSubmit">
      <div class="input-wrapper">
        <input
          v-model="account"
          type="text"
          name="account"
          autocomplete="username"
          :aria-label="teacherEntry ? '教师工号' : '学号或工号'"
          :placeholder="teacherEntry ? '教师工号' : '工号或学号'"
        />
      </div>

      <div class="input-wrapper">
        <input
          v-model="password"
          type="password"
          name="password"
          autocomplete="current-password"
          aria-label="密码" placeholder="密码"
        />
      </div>

      <div class="form-actions">
        <label class="remember-box">
          <input v-model="remember" type="checkbox" />
          <span class="checkbox-custom"></span>
          <span>记住状态</span>
        </label>
        <div class="action-links">
          <a href="/forgot-password" class="forgot-link">忘记密码</a>
          <a href="/register" class="forgot-link">立即注册</a>
        </div>
      </div>

      <Transition name="fade">
        <div v-if="errorMessage" class="error-msg" role="alert">{{ errorMessage }}</div>
      </Transition>

      <button type="submit" class="submit-btn" :disabled="isSubmitting">
        <span v-if="isSubmitting" class="spinner"></span>
        {{ isSubmitting ? '正在进入...' : '进入系统' }}
      </button>
    </form>
  </AuthFrame>
</template>

<style scoped>
.login-mode {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
  white-space: nowrap;
}

.switch-account,
.login-notice {
  margin: 0 0 16px;
  font-size: 14px;
  line-height: 1.6;
  overflow-wrap: anywhere;
  color: var(--text-main);
}

.login-notice {
  padding: 9px 12px;
  border-radius: 8px;
  background: var(--bg-color);
}

.switch-account a {
  color: var(--primary-hover);
  white-space: nowrap;
}

.form-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  justify-content: space-between;
  margin-top: 4px;
}

.remember-box {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  color: var(--text-muted);
  font-size: 13.5px;
}

.remember-box input {
  width: 16px;
  height: 16px;
  accent-color: var(--primary);
  cursor: pointer;
}

.action-links {
  display: flex;
  align-items: center;
  gap: 16px;
}

.forgot-link {
  color: var(--primary);
  font-size: 13.5px;
  text-decoration: none;
  font-weight: 500;
}

.forgot-link:hover {
  text-decoration: underline;
}

.spinner {
  width: 14px;
  height: 14px;
  border: 2px solid rgba(255,255,255,0.4);
  border-top-color: white;
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

@keyframes spin { to { transform: rotate(360deg); } }

@media (max-width: 480px) {
  .action-links { gap: 10px; }
}
</style>
