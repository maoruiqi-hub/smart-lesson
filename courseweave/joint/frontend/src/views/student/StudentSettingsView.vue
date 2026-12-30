<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import AccountDialogs from '../../components/shared/AccountDialogs.vue'
import AccountSettings from '../../components/shared/AccountSettings.vue'
import { ElMessage } from 'element-plus'
import { useUserStore } from '../../stores/user'
import { updateProfile, changePassword, sendVerificationCode } from '../../api/auth'
import { getStudentClasses } from '../../api/classes'
import { uploadFile } from '../../api/resources'
import type { TeachingClass } from '../../api/classes'

const userStore = useUserStore()
const saving = ref(false)
const classes = ref<TeachingClass[]>([])
const classesLoading = ref(false)
const avatarUploading = ref(false)

const profile = reactive({
  realName: '',
  email: '',
  school: '',
  department: '',
  title: '',
})

const passwordForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: '',
})
const passwordDialogVisible = ref(false)
const passwordSaving = ref(false)

const emailDialogVisible = ref(false)
const emailSaving = ref(false)
const emailCodeSending = ref(false)
const emailCountdown = ref(0)
let emailTimer: ReturnType<typeof setInterval> | null = null
const emailForm = reactive({
  newEmail: '',
  code: '',
})

const user = computed(() => userStore.state.user)

function initProfile() {
  if (user.value) {
    profile.realName = user.value.realName || ''
    profile.email = user.value.email || ''
    const p = user.value.profile as Record<string, unknown> || {}
    profile.school = (p.school as string) || ''
    profile.department = (p.department as string) || ''
    profile.title = (p.grade as string) || (p.title as string) || ''
  }
}

async function handleSaveProfile() {
  saving.value = true
  try {
    await updateProfile({
      realName: profile.realName || undefined,
      email: profile.email || undefined,
      school: profile.school || undefined,
      department: profile.department || undefined,
      title: profile.title || undefined,
    })
    await userStore.fetchUser()
    initProfile()
    ElMessage.success('资料已保存')
  } catch {
    // handled by interceptor
  } finally {
    saving.value = false
  }
}

async function handleChangePassword() {
  if (!passwordForm.oldPassword || !passwordForm.newPassword) {
    ElMessage.warning('请填写完整')
    return
  }
  if (passwordForm.newPassword !== passwordForm.confirmPassword) {
    ElMessage.warning('两次输入的新密码不一致')
    return
  }
  if (passwordForm.newPassword.length < 6) {
    ElMessage.warning('新密码长度不能少于6位')
    return
  }

  passwordSaving.value = true
  try {
    await changePassword({
      oldPassword: passwordForm.oldPassword,
      newPassword: passwordForm.newPassword,
      confirmPassword: passwordForm.confirmPassword,
    })
    ElMessage.success('密码修改成功')
    passwordDialogVisible.value = false
    passwordForm.oldPassword = ''
    passwordForm.newPassword = ''
    passwordForm.confirmPassword = ''
  } catch {
    // handled by interceptor
  } finally {
    passwordSaving.value = false
  }
}

async function fetchClasses() {
  classesLoading.value = true
  try {
    const res = await getStudentClasses()
    classes.value = res.data
  } catch {
    // handled by interceptor
  } finally {
    classesLoading.value = false
  }
}

function openEmailDialog() {
  emailForm.newEmail = ''
  emailForm.code = ''
  emailCountdown.value = 0
  if (emailTimer) { clearInterval(emailTimer); emailTimer = null }
  emailDialogVisible.value = true
}

async function handleSendEmailCode() {
  if (!emailForm.newEmail.trim()) {
    ElMessage.warning('请输入新邮箱')
    return
  }
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(emailForm.newEmail.trim())) {
    ElMessage.warning('请输入正确的邮箱格式')
    return
  }
  emailCodeSending.value = true
  try {
    await sendVerificationCode({ email: emailForm.newEmail.trim(), purpose: 'REGISTER' })
    ElMessage.success('验证码已发送，请查收邮箱')
    emailCountdown.value = 60
    emailTimer = setInterval(() => {
      emailCountdown.value--
      if (emailCountdown.value <= 0) {
        if (emailTimer) { clearInterval(emailTimer); emailTimer = null }
      }
    }, 1000)
  } catch {
    // handled by interceptor
  } finally {
    emailCodeSending.value = false
  }
}

async function handleChangeEmail() {
  if (!emailForm.newEmail.trim()) {
    ElMessage.warning('请输入新邮箱')
    return
  }
  if (!emailForm.code.trim()) {
    ElMessage.warning('请输入验证码')
    return
  }
  emailSaving.value = true
  try {
    await updateProfile({ email: emailForm.newEmail.trim() })
    await userStore.fetchUser()
    ElMessage.success('邮箱更换成功')
    emailDialogVisible.value = false
  } catch {
    // handled by interceptor
  } finally {
    emailSaving.value = false
  }
}

async function handleAvatarChange(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return

  if (!file.type.startsWith('image/')) {
    ElMessage.warning('请选择图片文件')
    return
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.warning('图片大小不能超过 5MB')
    return
  }

  avatarUploading.value = true
  try {
    const uploadRes = await uploadFile(file)
    await updateProfile({ avatarUrl: uploadRes.data.fileUrl })
    await userStore.fetchUser()
    ElMessage.success('头像更新成功')
  } catch {
    // handled by interceptor
  } finally {
    avatarUploading.value = false
    input.value = ''
  }
}

onMounted(() => {
  initProfile()
  fetchClasses()
})
</script>

<template>
  <AccountSettings :classes-loading="classesLoading"
    :user="user" :profile="profile" :classes="classes" :saving="saving" :avatar-uploading="avatarUploading"
    @save="handleSaveProfile" @avatar="handleAvatarChange"
    @password="passwordDialogVisible = true" @email="openEmailDialog">
    <AccountDialogs v-model:password-visible="passwordDialogVisible" v-model:email-visible="emailDialogVisible"
      :password-form="passwordForm" :email-form="emailForm" :email="user?.email"
      :password-saving="passwordSaving" :email-saving="emailSaving" :email-code-sending="emailCodeSending" :email-countdown="emailCountdown"
      @password="handleChangePassword" @email="handleChangeEmail" @send-code="handleSendEmailCode" />
  </AccountSettings>
</template>
