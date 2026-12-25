<template>
  <div class="register-container" :class="{academy:regType==='student'}">
    <el-card class="register-card">
      <h2>{{regType==='student'?'加入星火营地':'用户注册'}}</h2>
      <el-tabs v-model="regType" class="reg-tabs" @tab-change="clearErrors">
        <el-tab-pane label="学生注册" name="student" />
        <el-tab-pane label="教师注册" name="teacher" />
      </el-tabs>
      <el-form :model="form" label-width="100px" @submit.prevent="handleRegister">
        <el-form-item label="用户名" required :error="formErrors.username">
          <el-input v-model="form.username" placeholder="登录用户名" />
        </el-form-item>
        <el-form-item label="密码" required :error="formErrors.password">
          <el-input v-model="form.password" type="password" placeholder="密码" show-password />
        </el-form-item>
        <el-form-item v-if="regType==='student'" label="学号" :error="formErrors.studentNo">
          <el-input v-model="form.studentNo" placeholder="学号（可选，留空自动生成）" />
        </el-form-item>
        <el-form-item v-if="regType==='teacher'" label="教职工码" :error="formErrors.teacherNo">
          <el-input v-model="form.teacherNo" placeholder="工号（可选，留空自动生成）" />
        </el-form-item>
        <el-form-item label="姓名" required :error="formErrors.name">
          <el-input v-model="form.name" placeholder="真实姓名" />
        </el-form-item>
        <el-form-item label="学院">
          <el-input v-model="form.college" placeholder="所属学院" />
        </el-form-item>
        <el-form-item v-if="regType==='student'" label="班级">
          <el-input v-model="form.className" placeholder="如：计科202班" />
        </el-form-item>
        <el-form-item v-if="regType==='teacher'" label="专业">
          <el-input v-model="form.major" placeholder="专业方向" />
        </el-form-item>
        <el-form-item label="联系电话" :error="formErrors.phone">
          <el-input v-model="form.phone" placeholder="手机号码" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit" :loading="registerPending" :disabled="registerPending" style="width:100%">注册</el-button>
        </el-form-item>
      </el-form>
      <div style="text-align:center">
        <el-link type="primary" @click="$router.push('/login')">已有账号？去登录</el-link>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { studentRegister, teacherRegister } from '../api'
import { validateRegistrationForm } from '../utils/authFormValidation'

const router = useRouter()
const regType = ref('student')
const form = reactive({ username: '', password: '', name: '', studentNo: '', teacherNo: '', college: '', className: '', major: '', phone: '' })
const formErrors = reactive({})
const registerPending = ref(false)

const clearErrors = () => Object.keys(formErrors).forEach(key => delete formErrors[key])

const compact = payload => Object.fromEntries(
  Object.entries(payload)
    .map(([key, value]) => [key, typeof value === 'string' ? value.trim() : value])
    .filter(([, value]) => value !== '' && value !== null && value !== undefined)
)

const buildPayload = () => {
  const common = {
    username: form.username,
    password: form.password,
    name: form.name,
    college: form.college,
    phone: form.phone
  }

  if (regType.value === 'student') {
    return compact({
      ...common,
      studentNo: form.studentNo,
      className: form.className
    })
  }

  return compact({
    ...common,
    teacherNo: form.teacherNo,
    major: form.major,
    role: 'teacher'
  })
}

const getErrorMessage = error =>
  error?.response?.data?.msg ||
  error?.response?.data?.message ||
  error?.message ||
  '注册失败'

const handleRegister = async () => {
  if (registerPending.value) return
  const validation = validateRegistrationForm(form, regType.value)
  clearErrors()
  Object.assign(formErrors, validation.errors)
  if (!validation.valid) return
  registerPending.value = true
  try {
    const role = regType.value
    const api = role === 'student' ? studentRegister : teacherRegister
    Object.assign(form, validation.normalized)
    const payload = buildPayload()
    const res = await api(payload)
    if (res.data.code === 200) {
      ElMessage.success('注册成功，请登录')
      await router.replace({ name: 'Login', state: { registeredUser: payload.username, registeredRole: role } })
    } else {
      if (res.data.msg?.includes('用户名')) formErrors.username = res.data.msg
      else ElMessage.error(res.data.msg || '注册失败')
    }
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  } finally {
    registerPending.value = false
  }
}
</script>

<style scoped>
.register-container { display:flex; justify-content:center; align-items:center; min-height:100vh; background:#f0f2f5; padding:20px 0; }
.register-card { width:480px; }
.register-card h2 { text-align:center; margin-bottom:20px; }
.reg-tabs { margin-bottom:20px; }
.academy {box-sizing:border-box;padding:24px 16px;background:linear-gradient(#0d171952,#101816ac),url('../assets/game/backgrounds/generated/bg-rest-site-study-campfire.jpg') center/cover fixed #17201f;--el-color-primary:#176257}
.academy .register-card {width:min(100%,500px);border-color:#d3bd98;background:#fffaf0;border-radius:7px;box-shadow:0 18px 55px #0004}
.academy h2 {font:700 26px/1.4 'STZhongsong','SimSun',serif;color:#293f39;margin:4px 0 12px}
.academy .reg-tabs {margin-bottom:10px}
.academy :deep(.el-form-item__label){max-width:80px}
</style>
