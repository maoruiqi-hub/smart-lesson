<template>
  <div v-if="isStudent" class="tower-select-page">
    <div class="tower-select-shell">
      <header class="academy-hero">
        <p class="academy-label">魔法学院 · 课程目录</p>
        <h1>选择课程</h1>
        <p class="select-copy">选择课程进入营地，继续学习或查看试炼进度。</p>
      </header>

      <div class="toolbar">
        <el-input v-model="keyword" class="search-input" placeholder="搜索课程" clearable @keyup.enter="doSearch" />
        <el-button class="ghost-button" @click="doSearch">搜索</el-button>
      </div>

      <div v-loading="loading" class="select-content" element-loading-text="正在加载课程…">
        <div class="academy-grid">
          <article
            v-for="c in courses"
            :key="c.courseCode"
            class="tower-card academy-panel"
            @click="selectCourse(c)"
          >
            <img v-if="c.coverUrl" :src="resolveCoverUrl(c.coverUrl)" class="cover-img" />
            <img v-else class="cover-img" src="../student/tower/art/island.webp" alt="" />
            <div class="tower-card-body">
              <p class="tower-kicker">课程编号 · {{ c.courseCode }}</p>
              <h4>{{ c.courseName }}</h4>
              <p v-if="c.description" class="course-desc">{{ c.description }}</p>
              <div class="card-info">
                <span v-if="c.teacher">授课 {{ c.teacher }}</span>
                <span v-if="c.credits != null">{{ c.credits }} 学分</span>
                <span>{{ c.lessonCount }} 课时</span>
              </div>
              <el-button class="tower-entry-button academy-button" @click.stop="selectCourse(c)">进入课程</el-button>
            </div>
          </article>
        </div>
        <el-empty v-if="!loading && courses.length===0" class="select-empty" description="暂无匹配的课程" :image-size="90" />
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
import { cacheCourseNames, rememberCourse, getCurrentUser } from '../utils/authContext'


const keyword = ref('')
const courses = ref([])
const loading = ref(true)
const route = useRoute()
const router = useRouter()
const user = getCurrentUser()
const isStudent = computed(() => user.role === 'student')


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
    if (res.data.code === 200) {
      courses.value = res.data.data
      if (isStudent.value && !keyword.value) cacheCourseNames(courses.value)
    } else ElMessage.error(res.data.msg)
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


.tower-card.academy-panel { padding:0; overflow:hidden; cursor:pointer; transition:transform .18s }
.tower-card:hover { transform:translateY(-3px) }
.tower-card .cover-img { height:154px }
.tower-card-body { padding:22px; display:flex; flex-direction:column; flex:1 }
.tower-kicker { margin:0; font-size:13px; color:#21679e }
.tower-card h4 { margin:8px 0 16px; font-size:21px }
.tower-card .card-info { margin-top:auto; gap:12px; color:#506e89; font-size:14px }
.tower-select-page .toolbar { max-width:480px }
</style>
