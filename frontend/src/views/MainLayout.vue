<template>
  <router-view v-if="isStudent && ['TowerMap','FloorView'].includes(route.name)" :key="route.fullPath" />
  <main v-else-if="isStudent" :class="['student-page-shell', `student-${visualMode}-shell`]">
    <nav class="student-nav" aria-label="学习导航">
      <router-link class="course-switch" :to="{name:'CourseList'}" :title="courseName || '选择课程'">
        ✦ {{ courseName || '选择课程' }} ▾
      </router-link>
      <template v-if="courseId">
        <router-link v-for="[action,label] in links" :key="action" :to="destination(action,{courseId})"
          custom v-slot="{ href, navigate }">
          <a :href="href" @click="navigate" :aria-current="section === action ? 'page' : undefined"
            :class="{current: section === action}">{{ label }}</a>
        </router-link>
      </template>
      <button @click="logout">{{ user.name }} · 退出</button>
    </nav>
    <div class="academy-content" :class="{'student-learning-content': visualMode === VISUAL_MODE.LEARNING}">
      <router-view :key="route.fullPath" />
    </div>
  </main>

  <el-container v-else>
    <el-header class="header">
      <span class="title">AI智慧课程平台</span>
      <div class="user-info">
        <el-tag>{{ userRoleLabel }}</el-tag>
        <span style="margin:0 10px">{{ user.name }}</span>
        <el-button type="danger" size="small" @click="logout">退出</el-button>
      </div>
    </el-header>
    <el-container>
      <el-aside width="200px" class="aside">
        <el-menu :default-active="route.path" router>
          <el-menu-item index="/dashboard"><el-icon><HomeFilled /></el-icon>首页</el-menu-item>
          <el-menu-item index="/courses"><el-icon><Reading /></el-icon>课程列表</el-menu-item>
          <el-menu-item index="/stats"><el-icon><TrendCharts /></el-icon>成绩统计</el-menu-item>
          <el-menu-item index="/profile" v-if="user.role==='student'"><el-icon><User /></el-icon>我的画像</el-menu-item>
          <el-menu-item v-if="!isStudent" index="/learning-analysis"><el-icon><TrendCharts /></el-icon>学情分析</el-menu-item>
          <el-menu-item v-if="!isStudent" index="/class-operations"><el-icon><DataAnalysis /></el-icon>班级运营</el-menu-item>
          <el-menu-item v-if="!isStudent" index="/ability-map"><el-icon><DocumentChecked /></el-icon>能力图谱</el-menu-item>
          <el-menu-item v-if="!isStudent" index="/teacher/student-profiles"><el-icon><User /></el-icon>学生画像</el-menu-item>
          <el-menu-item v-if="isStudent" index="/wrong-book"><el-icon><DocumentChecked /></el-icon>错题本</el-menu-item>
          <el-menu-item index="/progress"><el-icon><DataAnalysis /></el-icon>学习进度</el-menu-item>
          <template v-if="isAdmin">
            <el-sub-menu index="admin">
              <template #title><el-icon><Setting /></el-icon>管理后台</template>
              <el-menu-item index="/admin/students">学生管理</el-menu-item>
              <el-menu-item index="/admin/teachers">教师管理</el-menu-item>
              <el-menu-item index="/admin/courses">课程管理</el-menu-item>
              <el-menu-item index="/admin/questions">题库管理</el-menu-item>
            </el-sub-menu>
          </template>
        </el-menu>
      </el-aside>
      <el-main class="main-view">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import '../student/academy.css'
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { DataAnalysis, DocumentChecked, HomeFilled, Reading, Setting, TrendCharts, User } from '@element-plus/icons-vue'
import { destination } from '../student/tower/navigation'
import { logout as endSession } from '../student/tower/api'
import { courseLabel, getCourseId, getCurrentUser } from '../utils/authContext'
import { resolveVisualMode, VISUAL_MODE } from '../utils/visualMode'

const route = useRoute()
const router = useRouter()
const user = getCurrentUser()
const isAdmin = computed(() => user.role === 'admin')
const isStudent = computed(() => user.role === 'student')
const visualMode = computed(() => resolveVisualMode(route.meta.visualMode))
const userRoleLabel = computed(() => isAdmin.value ? '管理员' : user.role === 'student' ? '学生' : '教师')

const links = [['home','营地'],['map','塔图'],['graph','知识地图'],['tasks','任务'],['resources','资源'],['mistakes','错题本'],['ability','成长档案']]
const section = computed(() => {
  if (route.name === 'DataCenter') return ['grades','progress','ability'].includes(route.query.tab) ? 'ability' : 'home'
  if (route.name === 'TaskList' && route.query.tab === 'mistakes') return 'mistakes'
  if (['TaskList','TaskSubmit','QuizTake','TaskDetail'].includes(route.name)) return 'tasks'
  if (['KnowledgeGraph','KnowledgePointDetail'].includes(route.name)) return 'graph'
  if (['CourseResources','CourseResourcePreview','LessonDetail'].includes(route.name)) return 'resources'
  return ''
})
const courseId = computed(() => getCourseId(route))
const courseName = computed(() => courseLabel(courseId.value))
const logout = async () => {
  try { await endSession(router) }
  catch { ElMessage.error('退出失败，请检查网络后重试') }
}
</script>

<style scoped>
.header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  height: 60px;
  padding: 0 20px;
  color: #fff;
  background: #409eff;
}
.header .title { font-size:20px; font-weight:bold; }
.user-info { display:flex; align-items:center; }
.aside { background:#fff; border-right:1px solid #e6e6e6; min-height:calc(100vh - 60px); }
.main-view { background:#f5f7fb; min-height:calc(100vh - 60px); }

.student-page-shell {
  min-height:100vh;
  color:#183d61;
  --el-color-primary:#216ebc;
  background:linear-gradient(165deg,#d4ecff,#f2f9ff 55%,#e4f4ff);
}
.student-nav {
  display:flex; align-items:center; gap:clamp(6px,1.5vw,26px); padding:0 max(16px, (100% - 1180px)/2);
  background:linear-gradient(115deg,#133862,#226098); border-bottom:2px solid #e3c283;
  white-space:nowrap; overflow:auto; position:sticky; top:0; z-index:30;
}
.student-nav a,.student-nav button {
  color:#edf7ff; font:inherit; text-decoration:none; padding:18px 6px; border:0; background:none; cursor:pointer;
}
.student-nav .course-switch { color:#ffdfa2; max-width:22ch; overflow:hidden; text-overflow:ellipsis; flex-shrink:0; font-weight:700 }
.student-nav button { margin-left:auto; font-size:14px }
.student-nav .current,.student-nav a:hover,.student-nav button:hover { background:#ffffff15; box-shadow:inset 0 -3px #ffdc90 }
.academy-content { width:min(1180px,94%); margin:auto; padding:clamp(16px,3vw,36px) 0 48px }
.student-learning-content { margin-top:24px; padding:20px; border-radius:14px; background:white; overflow:auto }
</style>
