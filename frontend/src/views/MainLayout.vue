<template>
  <main v-if="isStudent" :class="['student-page-shell', `student-${visualMode}-shell`]">
    <nav v-if="route.name !== 'FloorView'" class="student-nav" aria-label="学习导航">
      <router-link v-for="[action,label] in links" :key="action" :to="destination(action,{courseId})">{{ label }}</router-link>
      <router-link :to="{name:'CourseList'}">{{ courseName || '选课' }}</router-link>
      <router-link :to="destination('ability',{courseId})">{{ user.name || '成长档案' }}</router-link>
      <button @click="logout">退出</button>
    </nav>
    <div v-if="visualMode === VISUAL_MODE.LEARNING" class="student-learning-content">
      <router-view :key="route.fullPath" />
    </div>
    <router-view v-else :key="route.fullPath" />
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
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { DataAnalysis, DocumentChecked, HomeFilled, Reading, Setting, TrendCharts, User } from '@element-plus/icons-vue'
import { destination } from '../student/tower/navigation'
import { logout as endSession } from '../student/tower/api'
import { getCourseId, getCurrentUser } from '../utils/authContext'
import { resolveVisualMode, VISUAL_MODE } from '../utils/visualMode'

const route = useRoute()
const router = useRouter()
const user = getCurrentUser()
const isAdmin = computed(() => user.role === 'admin')
const isStudent = computed(() => user.role === 'student')
const visualMode = computed(() => resolveVisualMode(route.meta.visualMode))
const userRoleLabel = computed(() => isAdmin.value ? '管理员' : user.role === 'student' ? '学生' : '教师')

const links = [['home','营地'],['map','塔图'],['graph','知识地图'],['tasks','委托'],['resources','资源'],['mistakes','错题']]
const courseId = computed(() => getCourseId(route))
const courseName = computed(() => courseId.value === localStorage.getItem('courseId') ? localStorage.getItem('courseName') : courseId.value)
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

.student-nav { display:flex; align-items:center; gap:16px; padding:10px 18px; background:white; overflow:auto; white-space:nowrap; position:sticky; top:0; z-index:30; }
.student-nav a,.student-nav button { color:#245472; font:inherit; text-decoration:none; padding:6px; border:0; background:none; cursor:pointer }
.student-nav a:nth-child(7) { margin-left:auto }
.student-nav .router-link-exact-active { color:#0079b4; font-weight:700 }
.student-page-shell {
  min-height: 100vh;
}

.student-learning-shell {
  padding: 24px;
  color: var(--app-text-primary);
  background: var(--app-page-background);
}

.student-learning-content {
  width: min(100%, 1320px);
  min-height: calc(100vh - 48px);
  margin: 0 auto;
  padding: 24px;
  border: 1px solid var(--app-border-color);
  border-radius: var(--app-surface-radius);
  background: var(--app-content-surface);
  box-shadow: var(--app-surface-shadow);
}

.student-game-shell {
  min-height: 100vh;
  overflow-x: hidden;
  color: #f8edcf;
  background: var(--game-page-background);
}

.student-game-shell :deep(.challenge-page),
.student-game-shell :deep(.task-detail-page),
.student-game-shell :deep(.task-submit-page),
.student-game-shell :deep(.data-center) {
  margin: 0;
}

@media (max-width: 767px) {
  .student-learning-shell {
    padding: 14px;
  }

  .student-learning-content {
    min-height: calc(100vh - 28px);
    padding: 16px;
    border-radius: 10px;
  }
}
</style>
