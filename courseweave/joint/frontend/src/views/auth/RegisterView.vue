<script setup lang="ts">
import AuthFrame from './AuthFrame.vue'
import { computed, onBeforeUnmount, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useRouter } from 'vue-router'
import { sendVerificationCode } from '../../api/auth'
import { useUserStore } from '../../stores/user'

type RegisterRole = 'student' | 'teacher'

const router = useRouter()
const userStore = useUserStore()

const role = ref<RegisterRole>('student')
const isSubmitting = ref(false)
const isSendingCode = ref(false)
const codeCountdown = ref(0)
const errorMessage = ref('')
let codeTimer: number | undefined

const form = reactive({
  school: '',
  identifier: '',
  email: '',
  code: '',
  password: '',
  confirmPassword: '',
  realName: '',
})

const universityOptions = [
  '东北大学',
  '清华大学',
  '北京大学',
  '浙江大学',
  '上海交通大学',
  '复旦大学',
  '哈尔滨工业大学',
]
const identifierLabel = computed(() => (role.value === 'student' ? '学号' : '工号'))

const codeButtonText = computed(() => {
  if (isSendingCode.value) return '发送中...'
  return codeCountdown.value > 0 ? `${codeCountdown.value}s` : '获取验证码'
})
const isCodeButtonDisabled = computed(() => isSendingCode.value || codeCountdown.value > 0)
const emailPattern = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
const setRole = (nextRole: RegisterRole) => {
  role.value = nextRole
}

const startCodeCountdown = () => {
  codeCountdown.value = 60
  if (codeTimer) window.clearInterval(codeTimer)
  codeTimer = window.setInterval(() => {
    codeCountdown.value -= 1
    if (codeCountdown.value <= 0 && codeTimer) {
      window.clearInterval(codeTimer)
      codeTimer = undefined
    }
  }, 1000)
}

const handleCodeClick = async () => {
  errorMessage.value = ''

  if (!form.email.trim()) {
    errorMessage.value = '邮箱不能为空'
    return
  }
  if (!emailPattern.test(form.email.trim())) {
    errorMessage.value = '邮箱格式不正确'
    return
  }

  isSendingCode.value = true
  try {
    await sendVerificationCode({
      email: form.email.trim(),
      purpose: 'REGISTER',
    })
    startCodeCountdown()
    ElMessage.success({ message: '验证码已发送，请查收邮箱', duration: 2200 })
  } catch (err: any) {
    errorMessage.value = err?.message || '验证码发送失败，请稍后重试'
  } finally {
    isSendingCode.value = false
  }
}

const validateForm = () => {
  if (!form.school) return '学校不能为空'
  if (!form.identifier.trim()) return `${identifierLabel.value}不能为空`
  if (!form.email.trim()) return '邮箱不能为空'
  if (!emailPattern.test(form.email.trim())) return '邮箱格式不正确'
  if (!form.code.trim()) return '验证码不能为空'
  if (!form.password) return '密码不能为空'
  if (form.password.length < 6) return '密码长度不能少于6位'
  if (!form.confirmPassword) return '确认密码不能为空'
  if (form.password !== form.confirmPassword) return '两次密码必须一致'

  return ''
}

const handleSubmit = async () => {
  errorMessage.value = ''

  const message = validateForm()
  if (message) {
    errorMessage.value = message
    return
  }

  isSubmitting.value = true

  try {
    await userStore.register({
      userType: role.value === 'student' ? 'STUDENT' : 'TEACHER',
      school: form.school,
      studentNo: role.value === 'student' ? form.identifier.trim() : undefined,
      teacherNo: role.value === 'teacher' ? form.identifier.trim() : undefined,
      email: form.email.trim(),
      code: form.code.trim(),
      password: form.password,
      confirmPassword: form.confirmPassword,
      realName: form.realName.trim() || undefined,
    })

    ElMessage.success({ message: '注册成功，请登录', duration: 2200 })
    router.push('/login')
  } catch (err: any) {
    errorMessage.value = err?.message || '注册失败，请重试'
  } finally {
    isSubmitting.value = false
  }
}

onBeforeUnmount(() => {
  if (codeTimer) window.clearInterval(codeTimer)
})
</script>

<template>
  <AuthFrame title="注册">
    <div class="role-switch" aria-label="选择注册身份">
      <button
        type="button"
        class="role-option"
        :aria-pressed="role === 'student'"
        :class="{ active: role === 'student' }"
        @click="setRole('student')"
      >
        学生
      </button>
      <button
        type="button"
        class="role-option"
        :aria-pressed="role === 'teacher'"
        :class="{ active: role === 'teacher' }"
        @click="setRole('teacher')"
      >
        教师
      </button>
    </div>

    <form class="register-form" @submit.prevent="handleSubmit">
      <div class="register-field" :class="{ placeholder: !form.school }">
        <label for="school">学校</label>
        <select id="school" v-model="form.school" name="school">
          <option value="" disabled>请选择学校</option>
          <option v-for="university in universityOptions" :key="university" :value="university">
            {{ university }}
          </option>
        </select>
      </div>

      <div class="register-field">
        <label for="identifier">{{ identifierLabel }}</label>
        <input
          id="identifier"
          v-model="form.identifier"
          type="text"
          name="identifier"
        />
      </div>

      <div class="register-field">
        <label for="email">邮箱</label>
        <input
          id="email"
          v-model="form.email"
          type="email"
          name="email"
          autocomplete="email"
        />
      </div>

      <div class="code-row">
        <div class="register-field">
          <label for="code">验证码</label>
          <input
            id="code"
            v-model="form.code"
            type="text"
            name="code"
          />
        </div>
        <button
          type="button"
          class="code-btn"
          :disabled="isCodeButtonDisabled"
          @click="handleCodeClick"
        >
          {{ codeButtonText }}
        </button>
      </div>

      <div class="register-field">
        <label for="password">密码</label>
        <input
          id="password"
          v-model="form.password"
          type="password"
          name="password"
          autocomplete="new-password"
        />
      </div>

      <div class="register-field">
        <label for="confirmPassword">确认密码</label>
        <input
          id="confirmPassword"
          v-model="form.confirmPassword"
          type="password"
          name="confirmPassword"
          autocomplete="new-password"
        />
      </div>

      <Transition name="fade">
        <div v-if="errorMessage" class="error-msg" role="alert">{{ errorMessage }}</div>
      </Transition>

      <button type="submit" class="submit-btn" :disabled="isSubmitting">
        {{ isSubmitting ? '正在提交...' : '立即注册' }}
      </button>

      <RouterLink class="login-link" to="/">返回登录</RouterLink>
    </form>
  </AuthFrame>
</template>
