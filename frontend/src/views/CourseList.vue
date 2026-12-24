<template>
  <div v-if="isStudent" class="tower-select-page" :style="pageStyle">
    <div class="tower-select-shell">
      <header class="select-header">
        <p class="kicker">HIGH TOWER · 副本选择</p>
        <h1>选择课程</h1>
        <p class="select-copy">选择课程进入营地，继续学习或查看试炼进度。</p>
      </header>

      <div class="toolbar">
        <el-input v-model="keyword" class="search-input" placeholder="搜索高塔 / 课程" clearable @keyup.enter="doSearch" />
        <el-button class="ghost-button" @click="doSearch">搜索</el-button>
      </div>

      <div v-loading="loading" class="select-content" element-loading-text="正在召唤高塔...">
        <div class="tower-grid">
          <article
            v-for="c in courses"
            :key="c.courseCode"
            class="tower-card"
            @click="selectCourse(c)"
          >
            <img v-if="c.coverUrl" :src="resolveCoverUrl(c.coverUrl)" class="cover-img" />
            <div v-else class="cover-placeholder"><img :src="referenceTokenIcons.magicOrb" alt="" /></div>
            <div class="tower-card-body">
              <p class="tower-kicker">第 {{ c.courseCode }} 高塔</p>
              <h4>{{ c.courseName }}</h4>
              <p v-if="c.description" class="course-desc">{{ c.description }}</p>
              <div class="card-info">
                <span>授课 {{ c.teacher }}</span>
                <span>{{ c.credits }} 学分</span>
                <span>{{ c.lessonCount }} 课时</span>
              </div>
              <el-button class="tower-entry-button" @click.stop="selectCourse(c)">进入课程</el-button>
            </div>
          </article>
        </div>
        <el-empty v-if="!loading && courses.length===0" class="select-empty" description="暂无高塔副本，请联系教师创建课程" :image-size="90" />
      </div>
    </div>
  </div>

  <div v-else>
    <div class="toolbar">
      <el-input v-model="keyword" placeholder="搜索课程" style="width:300px" @keyup.enter="doSearch" />
      <el-button type="primary" @click="doSearch">搜索</el-button>
    </div>
    <div v-loading="loading" element-loading-text="正在加载课程..." style="min-height:300px">
      <el-row :gutter="20">
        <el-col
          v-for="c in courses"
          :key="c.courseCode"
          :xs="24"
          :sm="courses.length === 1 ? 18 : 12"
          :md="courses.length === 1 ? 14 : 8"
          :lg="courses.length === 1 ? 10 : 6"
          :xl="courses.length === 1 ? 9 : 6"
          style="margin-bottom:20px"
        >
          <el-card
            shadow="hover"
            :body-style="{ padding: '0' }"
            :class="['course-card', { 'single-course-card': courses.length === 1 }]"
            @click="selectCourse(c)"
          >
            <img v-if="c.coverUrl" :src="resolveCoverUrl(c.coverUrl)" class="cover-img" />
            <div v-else class="cover-placeholder"><el-icon :size="40"><Reading /></el-icon></div>
            <div class="card-body">
              <h4>{{ c.courseName }}</h4>
              <p v-if="courses.length === 1 && c.description" class="course-desc">{{ c.description }}</p>
              <div class="card-info">
                <el-tag size="small" type="info">授课 {{ c.teacher }}</el-tag>
                <el-tag size="small">{{ c.credits }}学分</el-tag>
                <el-tag size="small">{{ c.lessonCount }}课时</el-tag>
              </div>
              <el-button
                v-if="route.query.redirect === '/tower-map'"
                type="primary"
                class="tower-entry-button"
                @click.stop="selectCourse(c, '/tower-map')"
              >
                进入塔地图
              </el-button>
            </div>
          </el-card>
        </el-col>
      </el-row>
      <el-empty v-if="!loading && courses.length===0" description="暂无课程" />
    </div>
  </div>
</template>

<script setup>
import { computed, ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { searchCourse } from '../api'
import { ElMessage } from 'element-plus'
import { resolveLink, explicitCourse, destination } from '../student/tower/navigation'
import { rememberCourse, getCurrentUser } from '../utils/authContext'
import { gameBackgrounds, referenceTokenIcons } from '../data/gameAssetManifest'

const keyword = ref('')
const courses = ref([])
const loading = ref(true)
const route = useRoute()
const router = useRouter()
const user = getCurrentUser()
const isStudent = computed(() => user.role === 'student')

const pageStyle = computed(() => ({
  backgroundImage: `linear-gradient(180deg, rgba(6, 8, 12, .3), rgba(6, 8, 12, .72)), url(${gameBackgrounds.mapAct1})`
}))

const selectCourse = (course, explicitTarget = '') => {
  rememberCourse(course, user)
  const courseId = String(course.courseCode)
  if (!isStudent.value) return router.push(explicitTarget || '/course/' + courseId)
  const link = resolveLink(router, route.query.redirect, user.role)
  if (!explicitTarget && link && link.name !== 'CourseList' && (!explicitCourse(link) || explicitCourse(link) === courseId)) {
    return router.push(link.fullPath)
  }
  router.push(destination(explicitTarget ? 'map' : 'home', { courseId }))
}

const resolveCoverUrl = (url) => {
  if (!url) return ''
  if (/^https?:\/\//i.test(url)) return url
  const normalized = url.startsWith('/') ? url : `/${url}`
  if (normalized.startsWith('/practical-training/')) return normalized
  return `/practical-training${normalized}`
}

const doSearch = async () => {
  loading.value = true
  try {
    const res = await searchCourse(keyword.value || '')
    if (res.data.code === 200) courses.value = res.data.data
    else ElMessage.error(res.data.msg)
  } catch {
    ElMessage.error('课程加载失败')
  } finally {
    loading.value = false
  }
}

onMounted(doSearch)
</script>

<style scoped>
.toolbar { margin-bottom:20px; display:flex; gap:10px; }
.course-card { cursor: pointer; border-radius: 12px; overflow: hidden; transition: transform .2s; }
.course-card:hover { transform: translateY(-6px); }
.cover-img { width:100%; height:180px; object-fit: cover; }
.cover-placeholder { width:100%; height:180px; background:#f5f7fa; display:flex; align-items:center; justify-content:center; color:#c0c4cc; }
.card-body { padding: 14px 16px; }
.card-body h4 { margin: 0 0 10px 0; font-size: 15px; }
.card-info { display: flex; gap: 6px; flex-wrap: wrap; }
.tower-entry-button { width:100%; margin-top:14px; }
.single-course-card .cover-img,
.single-course-card .cover-placeholder { height:260px; }
.single-course-card .card-body { padding: 18px 20px 20px; }
.single-course-card .card-body h4 { font-size: 20px; margin-bottom: 8px; }
.course-desc {
  margin: 0 0 14px;
  color: #64748b;
  font-size: 14px;
  line-height: 1.6;
}

/* ===== 高塔副本选择（学生游戏风格） ===== */
.tower-select-page {
  min-height: 100vh;
  margin: 0;
  padding: 34px 28px 60px;
  color: #f8edcf;
  background-position: center;
  background-size: cover;
  background-attachment: fixed;
}
.tower-select-shell { width: min(1180px, 100%); margin: 0 auto; }
.select-header { padding: 6px 4px 26px; border-bottom: 1px solid rgba(232, 184, 91, .28); }
.select-header .kicker { margin: 0 0 8px; color: #dfa54f; font-size: 11px; font-weight: 800; letter-spacing: .16em; }
.select-header h1 { margin: 0; color: #fff5d6; font-family: Georgia, serif; font-size: clamp(30px, 5vw, 52px); letter-spacing: .06em; }
.select-header .select-copy { margin: 12px 0 0; color: #d6c19d; font-size: 15px; line-height: 1.8; }
.tower-select-page .toolbar { margin: 22px 0; }
.search-input { max-width: 320px; }
.search-input :deep(.el-input__inner) { color: #eadfc8; background: rgba(8, 10, 14, .5); border-color: rgba(232, 184, 91, .3); }
.search-input :deep(.el-input__inner::placeholder) { color: #bda883; }
.ghost-button { color: #f8ebcb; border-color: rgba(238, 181, 91, .36); background: rgba(255, 255, 255, .08); }
.select-content { min-height: 240px; }
.tower-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 20px; }
.tower-card {
  cursor: pointer;
  overflow: hidden;
  border: 1px solid rgba(232, 184, 91, .28);
  border-radius: 12px;
  background: linear-gradient(145deg, rgba(55, 29, 21, .9), rgba(9, 11, 15, .92));
  box-shadow: 0 16px 38px rgba(0, 0, 0, .3);
  transition: transform .2s, box-shadow .2s;
}
.tower-card:hover { transform: translateY(-6px); box-shadow: 0 22px 48px rgba(0, 0, 0, .4); }
.tower-card .cover-img { width:100%; height:150px; object-fit: cover; display:block; }
.tower-card .cover-placeholder { width:100%; height:150px; display:grid; place-items:center; background: rgba(8,10,14,.5); }
.tower-card .cover-placeholder img { width:56px; height:56px; opacity:.9; }
.tower-card-body { padding: 16px 18px 20px; }
.tower-card-body .tower-kicker { margin: 0 0 6px; color: #dfa54f; font-size: 11px; font-weight: 800; letter-spacing: .12em; }
.tower-card-body h4 { margin: 0 0 8px; color: #fff1c9; font-family: Georgia, serif; font-size: 20px; }
.tower-card-body .course-desc { color: #cdb58e; font-size: 13px; line-height: 1.7; }
.tower-card-body .card-info { display: flex; gap: 8px; flex-wrap: wrap; color: #bda883; font-size: 12px; margin: 10px 0 16px; }
.tower-entry-button { width:100%; color: #1b1508; border-color: #e9bd6d; background: linear-gradient(135deg, #ffda85, #e9bd6d); font-weight: 700; }
.tower-entry-button:hover { background: linear-gradient(135deg, #ffe4a4, #f0c87e); border-color: #f0c87e; color: #1b1508; }
.select-empty :deep(.el-empty__description) { color: #cdb58e; }
@media (max-width: 767px) {
  .tower-select-page { padding: 24px 16px 44px; }
  .tower-grid { grid-template-columns: 1fr; }
}
</style>
