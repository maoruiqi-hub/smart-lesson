<script setup lang="ts">
import AuthFrame from './AuthFrame.vue'
import { computed, onBeforeUnmount, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useRouter } from 'vue-router'
import { resetPassword, sendVerificationCode } from '../../api/auth'

const router = useRouter()

const isSubmitting = ref(false)
const isSendingCode = ref(false)
const codeCountdown = ref(0)
const errorMessage = ref('')
const showPassword = ref(false)
const showConfirmPassword = ref(false)
let codeTimer: number | undefined

const form = reactive({
  email: '',
  code: '',
  password: '',
  confirmPassword: '',
})

const emailPattern = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
const passwordPattern = /^(?=.*[A-Za-z])(?=.*\d)[A-Za-z\d]{6,20}$/
const codeButtonText = computed(() => {
  if (isSendingCode.value) return '发送中...'
  return codeCountdown.value > 0 ? `${codeCountdown.value}s` : '获取验证码'
})
const isCodeButtonDisabled = computed(() => isSendingCode.value || codeCountdown.value > 0)

const validateEmail = () => {
  if (!form.email.trim()) return '邮箱不能为空'
  if (!emailPattern.test(form.email.trim())) return '邮箱格式不正确'
  return ''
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

  const message = validateEmail()
  if (message) {
    errorMessage.value = message
    return
  }

  isSendingCode.value = true
  try {
    await sendVerificationCode({
      email: form.email.trim(),
      purpose: 'RESET_PASSWORD',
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
  const emailMessage = validateEmail()
  if (emailMessage) return emailMessage
  if (!form.code.trim()) return '验证码不能为空'
  if (!form.password) return '新密码不能为空'
  if (!passwordPattern.test(form.password)) return '密码需为6-20位，且包含字母和数字'
  if (!form.confirmPassword) return '确认新密码不能为空'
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
    await resetPassword({
      email: form.email.trim(),
      code: form.code.trim(),
      password: form.password,
      confirmPassword: form.confirmPassword,
    })
    ElMessage.success({ message: '密码重置成功，请返回登录', duration: 2200 })
    router.push('/login')
  } catch (err: any) {
    errorMessage.value = err?.message || '密码重置失败，请重试'
  } finally {
    isSubmitting.value = false
  }
}

onBeforeUnmount(() => {
  if (codeTimer) window.clearInterval(codeTimer)
})
</script>

<template>
  <AuthFrame title="重置密码">
    <form class="forgot-form" @submit.prevent="handleSubmit">
      <div class="forgot-field">
        <input
          v-model="form.email"
          type="email"
          name="email"
          autocomplete="email"
          aria-label="邮箱地址" placeholder="邮箱地址"
        />
      </div>

      <div class="code-row">
        <div class="forgot-field">
          <input
            v-model="form.code"
            type="text"
            name="code"
            aria-label="验证码" placeholder="验证码"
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

      <div class="forgot-field">
        <input
          v-model="form.password"
          :type="showPassword ? 'text' : 'password'"
          name="password"
          autocomplete="new-password"
          aria-label="新密码" placeholder="新密码"
        />
        <button
          type="button"
          class="visibility-btn"
          :aria-label="showPassword ? '隐藏新密码' : '显示新密码'"
          @click="showPassword = !showPassword"
        >
          <svg viewBox="0 0 24 24">
            <path d="M2 12s3.5-6 10-6 10 6 10 6-3.5 6-10 6S2 12 2 12Z" />
            <circle cx="12" cy="12" r="3" />
            <path v-if="!showPassword" d="M4 20 20 4" />
          </svg>
        </button>
      </div>

      <div class="forgot-field">
        <input
          v-model="form.confirmPassword"
          :type="showConfirmPassword ? 'text' : 'password'"
          name="confirmPassword"
          autocomplete="new-password"
          aria-label="确认新密码" placeholder="确认新密码"
        />
        <button
          type="button"
          class="visibility-btn"
          :aria-label="showConfirmPassword ? '隐藏确认新密码' : '显示确认新密码'"
          @click="showConfirmPassword = !showConfirmPassword"
        >
          <svg viewBox="0 0 24 24">
            <path d="M2 12s3.5-6 10-6 10 6 10 6-3.5 6-10 6S2 12 2 12Z" />
            <circle cx="12" cy="12" r="3" />
            <path v-if="!showConfirmPassword" d="M4 20 20 4" />
          </svg>
        </button>
      </div>

      <Transition name="fade">
        <div v-if="errorMessage" class="error-msg" role="alert">{{ errorMessage }}</div>
      </Transition>

      <button type="submit" class="submit-btn" :disabled="isSubmitting">
        {{ isSubmitting ? '正在重置...' : '重置密码' }}
      </button>

      <RouterLink class="login-link" to="/">返回登录</RouterLink>
    </form>
  </AuthFrame>
</template>
