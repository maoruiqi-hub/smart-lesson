<script setup lang="ts">
import SegmentedControl from '../../components/shared/SegmentedControl.vue'
import { computed, inject, reactive, ref, watch } from 'vue'
import { Download, Search } from '@element-plus/icons-vue'
import type { UploadUserFile } from 'element-plus'
import {
  getImportedClasses, joinFoundationClassStudents, joinFoundationStudent, searchAllStudents,
  type FoundationClass, type StudentSearchResult, type TeachingClass,
} from '../../api/classes'
import { createTeacherStudent, downloadTeacherStudentImportTemplate, importTeacherStudents } from '../../api/teacherStudents'

const props = defineProps<{ target: TeachingClass }>()
const emit = defineEmits<{ close: []; changed: [] }>()
const toast = inject<(text: string) => void>('showTeacherToast')
const tab = ref('classes')
const saving = ref(false)
const loading = ref(false)
const failed = ref(false)
const classes = ref<FoundationClass[]>([])
const students = ref<StudentSearchResult[]>([])
const chosenClasses = ref<FoundationClass[]>([])
const chosenStudents = ref<StudentSearchResult[]>([])
const files = ref<UploadUserFile[]>([])
const form = reactive({ name: '', studentNo: '', email: '', school: '', college: '', major: '' })
const keyword = ref('')
const college = ref('')
const major = ref('')
const page = ref(1)
const size = 6
const isClassTab = computed(() => tab.value === 'classes')
const data = computed(() => isClassTab.value ? classes.value : students.value)
const colleges = computed(() => [...new Set(data.value.map(item => item.college).filter(Boolean))])
const majors = computed(() => [...new Set(data.value.filter(item => !college.value || item.college === college.value)
  .map(item => item.major).filter(Boolean))])
const matched = computed(() => data.value.filter(item =>
  (!college.value || item.college === college.value)
  && (!major.value || item.major === major.value)
  && [item.className, ...('name' in item ? [item.name, item.studentNo] : [item.school, item.grade])]
    .some(value => value?.toLowerCase().includes(keyword.value.trim().toLowerCase()))))
const selectedCount = computed(() => isClassTab.value ? chosenClasses.value.length : chosenStudents.value.length)
watch(college, () => { major.value = '' })
watch([keyword, college, major], () => { page.value = 1 })
let request = 0
async function loadLibrary() {
  const current = ++request
  keyword.value = ''
  college.value = ''
  major.value = ''
  page.value = 1
  chosenClasses.value = []
  chosenStudents.value = []
  if (!['classes', 'students'].includes(tab.value)) return
  failed.value = false
  loading.value = true
  try {
    if (isClassTab.value) {
      const result = await getImportedClasses()
      if (current === request) classes.value = result.data
    } else {
      const result = await searchAllStudents()
      if (current === request) students.value = result.data
    }
  } catch {
    if (current === request) failed.value = true
  } finally {
    if (current === request) loading.value = false
  }
}
watch(tab, loadLibrary, { immediate: true })
function onSelect(items: FoundationClass[] | StudentSearchResult[]) {
  if (isClassTab.value) chosenClasses.value = items as FoundationClass[]
  else chosenStudents.value = items as StudentSearchResult[]
}
async function template() {
  const result = await downloadTeacherStudentImportTemplate()
  const link = document.createElement('a')
  link.href = URL.createObjectURL(result.data)
  link.download = '学生导入模板.csv'
  link.click()
  URL.revokeObjectURL(link.href)
}
async function submit() {
  if (saving.value) return
  const classId = props.target.id
  saving.value = true
  try {
    let added = 0
    let skipped = 0
    let errors = 0
    if (tab.value === 'manual') {
      if (!form.name.trim() || !form.studentNo.trim()) return toast?.('请填写姓名和学号')
      await createTeacherStudent({ ...form, classId })
      added = 1
    } else if (tab.value === 'file') {
      const file = files.value[0]?.raw
      if (!file) return toast?.('请选择 CSV 文件')
      const { data } = await importTeacherStudents(file, classId)
      added = data.successCount
      skipped = data.skippedCount
      if (data.errors?.length) {
        toast?.(`新增 ${added} 人，跳过 ${skipped} 人。${data.errors[0]}`)
        if (added) emit('changed')
        return
      }
    } else {
      const selected = isClassTab.value ? chosenClasses.value : chosenStudents.value
      if (!selected.length) return toast?.(isClassTab.value ? '请先选择行政班' : '请先选择学生')
      for (const item of selected) {
        try {
          if ('foundationClassId' in item) {
            const { data } = await joinFoundationClassStudents(classId, item.foundationClassId)
            added += data.addedCount
            skipped += data.skippedCount
          } else {
            await joinFoundationStudent(classId, item.foundationStudentId)
            added++
          }
        } catch {
          errors++
        }
      }
    }
    toast?.(`新增 ${added} 人，跳过 ${skipped} 人${errors ? `，${errors} 项失败` : ''}`)
    if (added) emit('changed')
    if (added || skipped) emit('close')
  } catch {
    toast?.('未能添加学生，请核对信息后重试')
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <el-dialog :model-value="true" append-to-body width="860px" class="editor-dialog member-editor" title="添加学生" :show-close="!saving"
    :close-on-click-modal="false" :close-on-press-escape="!saving" @close="emit('close')">
    <div class="target">目标教学班　<strong>{{ target.className }} · {{ target.semester }}</strong></div>
    <SegmentedControl label="添加方式" variant="panel" v-model="tab" :disabled="saving"
      :options="[{id:'classes', label:'从行政班导入'}, {id:'students',label:'从学生库选择'}, {id:'manual',label:'新增学生'}, {id:'file',label:'CSV 导入'}]" />
    <template v-if="tab === 'classes' || tab === 'students'">
      <div class="sc-tools library-tools">
        <el-input v-model="keyword" clearable :prefix-icon="Search" :placeholder="isClassTab ? '搜索行政班、学校或年级' : '搜索姓名、学号或行政班'" style="width:240px"/>
        <el-select v-model="college" clearable placeholder="全部院系" style="width:180px">
          <el-option v-for="item in colleges" :key="item" :value="item" :label="item"/>
        </el-select>
        <el-select v-model="major" clearable placeholder="全部专业" style="width:170px">
          <el-option v-for="item in majors" :key="item" :value="item" :label="item"/>
        </el-select>
      </div>
      <el-button v-if="failed" @click="loadLibrary">数据加载失败，点击重试</el-button>
      <el-table v-else :key="tab" v-loading="loading || saving" :data="matched.slice((page - 1) * size, page * size)"
        row-key="id" max-height="306" empty-text="没有符合条件的记录" @selection-change="onSelect">
        <el-table-column type="selection" reserve-selection width="46" />
        <el-table-column v-if="!isClassTab" label="姓名" prop="name" min-width="100"/>
        <el-table-column v-if="!isClassTab" label="学号" prop="studentNo" min-width="125"/>
        <el-table-column label="行政班" prop="className" min-width="145" show-overflow-tooltip />
        <el-table-column label="院系" prop="college" min-width="135" show-overflow-tooltip />
        <el-table-column label="专业" prop="major" min-width="125" show-overflow-tooltip />
        <el-table-column v-if="isClassTab" label="年级" prop="grade" width="90"/>
        <el-table-column v-if="isClassTab" label="人数" prop="studentCount" width="70"/>
      </el-table>
      <div class="sc-head library-foot">
        <span>已选 {{ selectedCount }} {{ isClassTab ? '个行政班' : '名学生' }}</span>
        <el-pagination v-model:current-page="page" :page-size="size" :total="matched.length" layout="prev, pager, next"/>
      </div>
    </template>
    <el-form v-else-if="tab === 'manual'" label-position="top" class="editor-grid" @submit.prevent="submit">
      <el-form-item label="姓名" required><el-input v-model="form.name" /></el-form-item>
      <el-form-item label="学号" required><el-input v-model="form.studentNo" /></el-form-item>
      <el-form-item label="学校"><el-input v-model="form.school" /></el-form-item>
      <el-form-item label="院系"><el-input v-model="form.college" /></el-form-item>
      <el-form-item label="专业"><el-input v-model="form.major" /></el-form-item>
      <el-form-item label="邮箱"><el-input v-model="form.email" /></el-form-item>
    </el-form>
    <template v-else>
      <div class="sc-head library-tools">
        <span>上传 UTF-8 CSV。班级列可留空或填本班名称。</span>
        <el-button type="primary" link :icon="Download" @click="template">下载模板</el-button>
      </div>
      <el-upload v-model:file-list="files" :auto-upload="false" :limit="1" accept=".csv" drag :disabled="saving">
        拖拽或选择学生 CSV 文件
      </el-upload>
    </template>
    <template #footer>
      <el-button :disabled="saving" @click="emit('close')">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">确认添加</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.target { padding: 12px 14px; background: #eff8f6; color: #255d59; border-radius: 6px; }
.library-tools { margin-bottom: 14px; }
.library-foot { margin-top: 12px; }
.segmented-control { margin-block:12px }
@container editor (max-width:500px) {
  .segmented-control.panel { display:grid; grid-template-columns:1fr 1fr }
  .library-tools :is(.el-input,.el-select) { flex:auto; min-width:0 }
}
</style>
