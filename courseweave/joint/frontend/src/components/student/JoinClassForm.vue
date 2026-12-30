<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { joinByInviteCode } from '../../api/classes'
import { refreshStudentClasses } from '../../stores/studentClass'

defineProps<{ dialog?: boolean }>()
const emit = defineEmits<{ joined: []; cancel: [] }>()
const router = useRouter()
const invite = ref('')
const joining = ref(false)

async function join() {
  if (!invite.value.trim() || joining.value) return
  joining.value = true
  try {
    const { data } = await joinByInviteCode(invite.value.trim())
    await refreshStudentClasses(data.id)
    emit('joined')
    invite.value = ''
    ElMessage.success('已加入教学班')
    await router.push('/student/courses')
  } finally {
    joining.value = false
  }
}
</script>

<template>
  <form :class="{ dialog }" @submit.prevent="join">
    <el-input v-model="invite" aria-label="班级邀请码" placeholder="请输入邀请码" maxlength="32" clearable />
    <el-button v-if="dialog" @click="emit('cancel')">取消</el-button>
    <el-button native-type="submit" type="primary" :disabled="!invite.trim()" :loading="joining">加入</el-button>
  </form>
</template>

<style scoped>
form { display: flex; align-items: center; gap: 8px }
.el-input { min-width: 0; flex: 1 }
.el-button { margin: 0 }
.dialog { flex-wrap: wrap; justify-content: flex-end; row-gap: 18px }
.dialog .el-input { flex-basis: 100% }
</style>
