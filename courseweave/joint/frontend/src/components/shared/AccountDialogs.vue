<script setup lang="ts">
const passwordVisible = defineModel<boolean>('passwordVisible', { required: true })
const emailVisible = defineModel<boolean>('emailVisible', { required: true })
defineProps<{
  passwordForm: { oldPassword: string; newPassword: string; confirmPassword: string }
  emailForm: { newEmail: string; code: string }
  email?: string
  passwordSaving: boolean
  emailSaving: boolean
  emailCodeSending: boolean
  emailCountdown: number
}>()
const emit = defineEmits<{ password: []; email: []; 'send-code': [] }>()
</script>

<template>
  <el-dialog class="editor-dialog" v-model="passwordVisible" title="修改密码" width="400px" :close-on-click-modal="false">
    <el-form class="editor-stack" label-position="top" @submit.prevent>
      <el-form-item label="旧密码">
        <el-input v-model="passwordForm.oldPassword" type="password" show-password placeholder="请输入当前密码" />
      </el-form-item>
      <el-form-item label="新密码">
        <el-input v-model="passwordForm.newPassword" type="password" show-password placeholder="请输入新密码（至少6位）" />
      </el-form-item>
      <el-form-item label="确认密码">
        <el-input v-model="passwordForm.confirmPassword" type="password" show-password placeholder="请再次输入新密码" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="passwordVisible = false">取消</el-button>
      <el-button type="primary" :loading="passwordSaving" @click="emit('password')">确认修改</el-button>
    </template>
  </el-dialog>

  <el-dialog class="editor-dialog" v-model="emailVisible" title="更换邮箱" width="420px" :close-on-click-modal="false">
    <el-form class="editor-stack" label-position="top" @submit.prevent>
      <el-form-item label="当前邮箱">
        <el-input :model-value="email || '未设置'" disabled />
      </el-form-item>
      <el-form-item label="新邮箱">
        <el-input v-model="emailForm.newEmail" placeholder="请输入新邮箱地址" />
      </el-form-item>
      <el-form-item label="验证码">
        <div class="verification">
          <el-input v-model="emailForm.code" placeholder="请输入验证码" />
          <el-button
            type="primary"
            :disabled="emailCountdown > 0 || emailCodeSending"
            :loading="emailCodeSending"
            @click="emit('send-code')"
          >
            {{ emailCountdown > 0 ? `${emailCountdown}s 后重发` : '发送验证码' }}
          </el-button>
        </div>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="emailVisible = false">取消</el-button>
      <el-button type="primary" :loading="emailSaving" @click="emit('email')">确认更换</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.verification { display: grid; grid-template-columns: minmax(0, 1fr) auto; align-items: center; gap: 10px; width: 100% }
.verification .el-button { height: 36px }
</style>
