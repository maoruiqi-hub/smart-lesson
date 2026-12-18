<template>
  <div>
    <h3>教师管理</h3>
    <div class="toolbar">
      <el-input v-model="keyword" placeholder="搜索教师姓名" style="width:260px" @keyup.enter="doSearch" />
      <el-button type="primary" @click="doSearch">搜索</el-button>
      <el-button type="success" @click="openAdd">新增教师</el-button>
    </div>
    <el-table :data="teachers" style="width:100%" v-loading="loading" element-loading-text="正在加载教师..." empty-text="暂无教师">
      <el-table-column prop="teacherNo" label="工号" width="80" />
      <el-table-column prop="name" label="姓名" width="100" />
      <el-table-column prop="college" label="学院" />
      <el-table-column prop="major" label="专业" />
      <el-table-column prop="phone" label="电话" width="130" />
      <el-table-column prop="role" label="角色" width="80" />
      <el-table-column label="操作" width="200">
        <template #default="{ row }">
          <el-button size="small" @click="openEdit(row)">编辑</el-button>
          <el-popconfirm title="确定删除？" @confirm="del(row.teacherNo)">
            <template #reference><el-button size="small" type="danger">删除</el-button></template>
          </el-popconfirm>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialogVisible" :title="isEdit ? '编辑教师' : '新增教师'">
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="80px">
        <el-form-item v-if="!isEdit" label="用户名" prop="username"><el-input v-model="form.username" /></el-form-item>
        <el-form-item v-if="!isEdit" label="密码" prop="password"><el-input v-model="form.password" show-password /></el-form-item>
        <el-form-item label="姓名" prop="name"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="学院"><el-input v-model="form.college" /></el-form-item>
        <el-form-item label="专业"><el-input v-model="form.major" /></el-form-item>
        <el-form-item label="电话"><el-input v-model="form.phone" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible=false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { getTeacherList, searchTeacher, updateTeacher, deleteTeacher, teacherRegister } from '../api'

const teachers = ref([])
const loading = ref(true)
const keyword = ref('')
const dialogVisible = ref(false)
const isEdit = ref(false)
const formRef = ref(null)
const form = reactive({ teacherNo: '', username: '', password: '', name: '', college: '', major: '', phone: '' })
const formRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }]
}

const doSearch = async () => {
  loading.value = true
  try {
    const res = keyword.value ? await searchTeacher(keyword.value) : await getTeacherList()
    if (res.data.code === 200) teachers.value = res.data.data
    else ElMessage.error(res.data.msg)
  } catch {
    ElMessage.error('教师加载失败')
  } finally { loading.value = false }
}

onMounted(doSearch)

const openAdd = () => {
  isEdit.value = false
  Object.assign(form, { teacherNo: '', username: '', password: '', name: '', college: '', major: '', phone: '' })
  dialogVisible.value = true
}
const openEdit = (row) => { isEdit.value = true; Object.assign(form, row); form.password = ''; dialogVisible.value = true }
const save = async () => {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  try {
    const updatePayload = {
      name: form.name,
      college: form.college,
      major: form.major,
      phone: form.phone
    }
    const res = isEdit.value ? await updateTeacher(form.teacherNo, updatePayload) : await teacherRegister(form)
    if (res.data.code !== 200) {
      ElMessage.error(res.data.msg || (isEdit.value ? '更新失败' : '新增失败'))
      return
    }
    ElMessage.success(isEdit.value ? '已更新' : '已新增')
    dialogVisible.value = false
    await doSearch()
  } catch {
    ElMessage.error(isEdit.value ? '更新失败' : '新增失败')
  }
}
const del = async (no) => { await deleteTeacher(no); ElMessage.success('已删除'); doSearch() }
</script>

<style scoped>
.toolbar { margin-bottom:16px; display:flex; gap:10px; }
</style>
