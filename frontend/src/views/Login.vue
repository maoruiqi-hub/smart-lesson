<template>
  <div class="login-container" :class="{academy: loginType==='student'}">
    <main class="login-shell">
      <section v-if="loginType==='student'" class="brand-panel">
        <div class="brand-badge">智慧课程　 / 　学生端</div>
        <h1>星火营地</h1>
        <p>从一门课出发，踏上你的登塔之旅。</p>
      </section>
      <section v-else class="brand-panel">
        <div class="brand-badge">AI Course</div>
        <h1>AI智慧课程平台</h1>
        <p>让课程管理、学习分析与智能辅助保持清晰、高效、易用。</p>
      </section>

      <section class="login-card" aria-label="登录">
        <div class="card-heading">
          <p v-if="loginType!=='student'">欢迎回来</p>
          <h2>{{ loginType === 'student' ? '欢迎回来' : '教师端登录' }}</h2>
        </div>

        <el-tabs v-model="loginType" class="login-tabs" stretch @tab-change="clearErrors">
          <el-tab-pane label="学生登录" name="student" />
          <el-tab-pane label="教师登录" name="teacher" />
        </el-tabs>

        <el-form :model="form" class="login-form" label-position="top" @submit.prevent="handleLogin">
          <el-form-item label="用户名" required :error="formErrors.username">
            <el-input v-model="form.username" placeholder="请输入用户名" autocomplete="username" size="large" />
          </el-form-item>
          <el-form-item label="密码" required :error="formErrors.password">
            <el-input
              v-model="form.password"
              type="password"
              placeholder="请输入密码" autocomplete="current-password"
              show-password
              size="large"
            />
          </el-form-item>
          <el-button
            class="login-button"
            type="primary"
            size="large"
            :loading="loginPending"
            :disabled="loginPending"
            native-type="submit"
          >
            {{loginType==='student'?'进入营地':'登录'}}
          </el-button>
        </el-form>

        <div class="register-link">
          <span>还没有账号？</span>
          <el-link type="primary" @click="$router.push('/register')">去注册</el-link>
        </div>
      </section>
    </main>
  </div>
</template>

<script setup>
import { ref, reactive } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { searchCourse, studentLogin, teacherLogin } from '../api'
import { clearCourse, rememberCourse, getStudentId, cacheCourseNames } from '../utils/authContext'
import { resolveLink, explicitCourse, destination } from '../student/tower/navigation'
import { validateLoginForm } from '../utils/authFormValidation'
import { forgetIntegrationSession } from '../integration/session'

const router = useRouter()
const route = useRoute()
// Registration passes only a username in this navigation entry. No credentials in the URL.
const registered = window.history.state
const loginType = ref(registered?.registeredRole === 'teacher' ? 'teacher' : 'student')
const form = reactive({ username: typeof registered?.registeredUser === 'string' ? registered.registeredUser : '', password: '' })
const loginPending = ref(false)
const formErrors = reactive({})

const clearErrors = () => Object.keys(formErrors).forEach(key => delete formErrors[key])

const getErrorMessage = error =>
  (error?.code === 'ECONNABORTED' ? '登录超时，请检查网络后重试' : '') ||
  error?.response?.data?.msg ||
  error?.response?.data?.message ||
  error?.message ||
  '登录失败'

const handleLogin = async () => {
  if (loginPending.value) return
  const validation = validateLoginForm(form)
  clearErrors()
  Object.assign(formErrors, validation.errors)
  if (!validation.valid) return
  loginPending.value = true
  try {
    const role = loginType.value
    const api = role === 'student' ? studentLogin : teacherLogin
    const res = await api(validation.normalized)
    if (res.data.code === 200) {
      const user = res.data.data
      user.role = role === 'student' ? 'student' : (res.data.data.role || 'teacher')
      forgetIntegrationSession()
      localStorage.setItem('user', JSON.stringify(user))
      if (role!=='student') ElMessage.success('登录成功')
      const link = resolveLink(router, route.query.redirect, user.role)
      if (user.role !== 'student') {
        clearCourse()
        return await router.replace(link?.fullPath || '/dashboard')
      }
      if (localStorage.getItem('courseStudentNo') !== getStudentId(user)) clearCourse()
      const requested = explicitCourse(link) || localStorage.getItem('courseId')
      const response = await searchCourse('').catch(() => null)
      if (!response || response.data.code !== 200) ElMessage.warning('课程列表加载失败，请重新查询')
      const courses = response?.data.code === 200 ? response.data.data || [] : []
      cacheCourseNames(courses)
      const course = courses.find(c => String(c.courseCode) === requested) ||
        (!requested && courses.length === 1 ? courses[0] : null)
      if (!course || link?.name === 'CourseList') {
        clearCourse()
        return await router.replace({ name: 'CourseList', query: link && link.name !== 'CourseList' ? { redirect: link.fullPath } : {} })
      }
      const current = localStorage.getItem('courseId')
      if (link && explicitCourse(link) && current && current !== requested &&
          courses.some(c => String(c.courseCode) === current)) {
        return await router.replace(link.fullPath)
      }
      rememberCourse(course, user)
      await router.replace(link?.fullPath || destination('home', { courseId: course.courseCode }))
    } else {
      ElMessage.error(res.data.msg || '登录失败')
    }
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  } finally {
    loginPending.value = false
  }
}
</script>

<style scoped>
.login-container {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px 24px;
  overflow: hidden;
  background: #eef3f7;
}

.login-shell {
  width: min(1040px, 100%);
  min-height: 620px;
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(360px, 440px);
  overflow: hidden;
  border: 1px solid rgba(20, 38, 58, 0.08);
  border-radius: 28px;
  background: #ffffff;
  box-shadow: 0 24px 70px rgba(31, 51, 73, 0.14);
}

.brand-panel {
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 56px;
  color: #112236;
  background: #f7fafc;
}

.brand-panel::after {
  content: '';
  position: absolute;
  left: 56px;
  bottom: 58px;
  width: 96px;
  height: 4px;
  border-radius: 999px;
  background: #147f91;
}

.brand-badge {
  width: fit-content;
  padding: 8px 14px;
  border-radius: 999px;
  color: #0e6671;
  font-size: 13px;
  font-weight: 700;
  letter-spacing: 0;
  background: rgba(40, 176, 164, 0.12);
}

.brand-panel h1 {
  max-width: 420px;
  margin: 26px 0 16px;
  font-size: 46px;
  line-height: 1.15;
  letter-spacing: 0;
}

.brand-panel p {
  max-width: 470px;
  margin: 0;
  color: #526274;
  font-size: 17px;
  line-height: 1.8;
}

.login-card {
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 58px 48px;
  background: #ffffff;
}

.card-heading {
  text-align: center;
}

.card-heading p {
  margin: 0 0 8px;
  color: #7a8797;
  font-size: 14px;
}

.card-heading h2 {
  margin: 0;
  color: #15263a;
  font-size: 28px;
  line-height: 1.3;
  letter-spacing: 0;
}

.login-tabs {
  margin: 34px 0 26px;
}

.login-tabs :deep(.el-tabs__header) {
  margin: 0;
}

.login-tabs :deep(.el-tabs__nav-wrap::after) {
  display: none;
}

.login-tabs :deep(.el-tabs__nav) {
  width: 100%;
  padding: 5px;
  border-radius: 14px;
  background: #eef3f7;
}

.login-tabs :deep(.el-tabs__item) {
  height: 42px;
  padding: 0;
  border-radius: 10px;
  color: #647386;
  font-weight: 700;
}

.login-tabs :deep(.el-tabs__item.is-active) {
  color: #0e6671;
  background: #ffffff;
  box-shadow: 0 10px 22px rgba(20, 45, 70, 0.1);
}

.login-tabs :deep(.el-tabs__active-bar) {
  display: none;
}

.login-form :deep(.el-form-item) {
  margin-bottom: 20px;
}

.login-form :deep(.el-form-item__label) {
  margin-bottom: 8px;
  color: #2c3d50;
  font-weight: 700;
}

.login-form :deep(.el-input__wrapper) {
  min-height: 48px;
  border-radius: 12px;
  box-shadow: 0 0 0 1px #dbe4ec inset;
}

.login-form :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 1px #1d8a91 inset, 0 8px 22px rgba(29, 138, 145, 0.12);
}

.login-button {
  width: 100%;
  height: 48px;
  margin-top: 4px;
  border: 0;
  border-radius: 12px;
  font-weight: 700;
  background: #147f91;
  box-shadow: 0 12px 24px rgba(20, 127, 145, 0.18);
}

.login-button:hover,
.login-button:focus {
  background: #0f6f7f;
}

.register-link {
  display: flex;
  justify-content: center;
  align-items: center;
  gap: 6px;
  margin-top: 26px;
  color: #7a8797;
  font-size: 14px;
}

@media (max-width: 860px) {
  .login-container {
    padding: 24px 16px;
  }

  .login-shell {
    min-height: auto;
    grid-template-columns: 1fr;
    border-radius: 22px;
  }

  .brand-panel {
    padding: 34px 28px 28px;
  }

  .brand-panel::after {
    left: 28px;
    bottom: 28px;
  }

  .brand-panel h1 {
    font-size: 34px;
  }

  .login-card {
    padding: 34px 28px 36px;
  }
}

@media (max-width: 560px) {
  .brand-panel::after {
    display: none;
  }

  .card-heading h2 {
    font-size: 24px;
  }
}

.academy {
  box-sizing: border-box;
  background: linear-gradient(90deg, #090f1199, #0b121422 48%, #070d10bb),
    linear-gradient(0deg,#080e12aa,transparent 40%),
    url('../assets/game/backgrounds/generated/bg-rest-site-study-campfire.jpg') center/cover no-repeat #101a1d;
  --serif: 'Noto Serif SC', 'STZhongsong', 'Songti SC', 'SimSun', serif;
  color: #fff4d9;
}
.academy .login-shell {width:min(1120px,100%);min-height:auto;overflow:visible;background:none;box-shadow:none;border:0;grid-template-columns:1fr minmax(360px,404px);gap:34px}
.academy .brand-panel {align-items:flex-start;padding:0 10px;background:none;color:inherit;text-shadow:0 3px 14px #060807}
.academy .brand-panel::after {display:none}
.academy .brand-badge {padding:0;background:transparent;letter-spacing:.16em;color:#f6d89d;font-size:15px}
.academy .brand-panel h1 {font:700 clamp(54px,6vw,84px)/1.2 var(--serif);letter-spacing:.08em;margin:16px 0 20px}
.academy .brand-panel p {color:#fff1d5;font-size:17px}
.academy .login-card {box-sizing:border-box;padding:42px 40px 34px;border-radius:7px;border:1px solid #bb9c655c;background:#101918ed;box-shadow:0 12px 45px #0005}
.academy .card-heading h2 {color:#fff0ce;font:700 29px/1.4 var(--serif);letter-spacing:.1em}
.academy .login-tabs {margin:22px 0}
.academy .login-tabs :deep(.el-tabs__nav) {border-bottom:1px solid #b4a3834d;background:none;border-radius:0;padding:0}
.academy .login-tabs :deep(.el-tabs__item) {border-radius:0;font-weight:400;color:#c0beb0}
.academy .login-tabs :deep(.el-tabs__item.is-active) {color:#f4ce8e;box-shadow:inset 0 -2px #e0b468;background:none;font-weight:600}
.academy .login-form :deep(.el-form-item__label) {font-weight:400;color:#f7eed9}
.academy .login-form :deep(.el-input__wrapper) {box-shadow:inset 0 0 0 1px #82735688;background:#0b1010a6;border-radius:4px}
.academy .login-form :deep(.el-input__inner) {color:#fff3dd;--el-input-placeholder-color:#a09f92}
.academy .login-form :deep(.el-input__wrapper.is-focus) {box-shadow:inset 0 0 0 1px #e5bd7c}
.academy .login-button {background:linear-gradient(#f7dca8,#d8ad67);border-radius:4px;color:#362515;box-shadow:inset 0 0 0 2px #835c3444;font:700 19px var(--serif);letter-spacing:.15em}
.academy .login-button:hover,.academy .login-button:focus-visible {filter:brightness(1.09)}
.academy .register-link {color:#bfbfb2;margin-top:22px}
.academy .register-link :deep(.el-link) {color:#efcb91}
.academy :deep(.el-form-item__error) {color:#ffb6a0}
@media (max-width: 860px) {
 .academy .login-shell {grid-template-columns:1fr;max-width:420px;gap:24px}
 .academy .brand-panel {align-items:center}
 .academy .brand-panel h1 {font-size:42px;margin:8px 0 0}
 .academy .brand-panel p {display:none}
 .academy .login-card {padding:26px 25px}
 .academy .card-heading h2 {font-size:23px}
 .academy .login-tabs {margin:12px 0 18px}
}
</style>
