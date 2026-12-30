<script setup lang="ts">
import WorkspaceHeading from '../../components/shared/WorkspaceHeading.vue'

import { Picture, Upload } from '@element-plus/icons-vue'
import { onBeforeUnmount, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { teaching } from '../../stores/teaching'
import { updateCourse, type CourseInfo } from '../../api/courses'
import { uploadFile } from '../../api/resources'

const router = useRouter()
const editing = ref(false)
const saving = ref(false)
const form = reactive<Partial<CourseInfo>>({})
const course = () => teaching.course!
const picker = ref<HTMLInputElement>()
const selected = ref<File>()
const preview = ref('')
function clearPreview() {
  if (preview.value) URL.revokeObjectURL(preview.value)
  preview.value = ''
  selected.value = undefined
}
onBeforeUnmount(clearPreview)
function edit() {
  clearPreview()
  Object.assign(form, course(), { coverUrl: course().coverUrl })
  editing.value = true
}
function cover(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  if (!['image/png', 'image/jpeg', 'image/webp'].includes(file.type) || file.size > 5 * 1024 * 1024) {
    ElMessage.warning('请选择不超过 5 MB 的 PNG、JPEG 或 WebP 图片')
    return
  }
  clearPreview()
  selected.value = file
  preview.value = URL.createObjectURL(file)
}
async function save() {
  if (saving.value) return
  saving.value=true
  try {
    if (selected.value) {
      form.coverUrl = (await uploadFile(selected.value)).data.fileUrl
      clearPreview()
    }
    const {revision,courseDescription,objectives,credit,hours,department,examType,textbook,prerequisite,coverUrl}=form
    teaching.course=(await updateCourse({revision,courseDescription,objectives,credit,hours,department,examType,textbook,prerequisite,coverUrl})).data
    editing.value=false
    ElMessage.success('课程信息已更新')
  } finally { saving.value=false }
}
</script>
<template>
  <section class="sc-page" v-if="teaching.course">
    <WorkspaceHeading title="课程建设">
      <div class="sc-tools">
        <el-button @click="router.push('/teacher/knowledge-graph')">知识图谱</el-button>
        <el-button type="primary" @click="router.push('/teacher/courses/'+course().id+'/catalog')">章节目录</el-button>
      </div>
    </WorkspaceHeading>
    <section class="sc-panel">
      <div class="sc-head"><h2>{{course().courseName}}</h2>
        <el-button v-if="course().canEdit" @click="edit">编辑课程信息</el-button><span v-else>仅课程维护教师可编辑</span></div>
      <div class="details"><div>
        <dl>
          <dt>课程编码</dt><dd>{{course().courseCode}}</dd>
          <dt>开课单位</dt><dd>{{course().department || '未设置'}}</dd>
          <dt>学时 / 学分</dt><dd>{{course().hours ?? '—'}} / {{course().credit ?? '—'}}</dd>
          <dt>考核方式</dt><dd>{{course().examType || '未设置'}}</dd>
          <dt>先修课程</dt><dd>{{course().prerequisite || '未设置'}}</dd>
          <dt>教材</dt><dd>{{course().textbook || '未设置'}}</dd>
        </dl>
      </div><img v-if="course().coverUrl" :src="course().coverUrl" alt="课程封面"/></div>
      <h3>课程简介</h3><p>{{course().courseDescription || '尚未填写课程简介'}}</p>
      <h3>教学目标</h3><p>{{course().objectives || '尚未填写教学目标'}}</p>
    </section>
    <el-dialog v-model="editing" title="编辑课程信息" class="editor-dialog" width="800px" destroy-on-close @closed="clearPreview" :close-on-click-modal="false" :show-close="!saving" :close-on-press-escape="!saving">
      <el-form class="editor-grid" :disabled="saving" label-position="top" @submit.prevent>
        <el-form-item label="开课单位"><el-input v-model="form.department" maxlength="120"/></el-form-item>
        <el-form-item label="教材"><el-input v-model="form.textbook"/></el-form-item>
        <el-form-item label="学时"><el-input-number v-model="form.hours" :min="0" :precision="0"/></el-form-item>
        <el-form-item label="学分"><el-input-number v-model="form.credit" :min="0" :precision="1"/></el-form-item>
        <el-form-item label="考核方式"><el-input v-model="form.examType"/></el-form-item>
        <el-form-item label="先修课程"><el-input v-model="form.prerequisite"/></el-form-item>
        <el-form-item label="课程简介"><el-input type="textarea" v-model="form.courseDescription" :rows="5" maxlength="2000"/></el-form-item>
        <el-form-item label="教学目标"><el-input type="textarea" v-model="form.objectives" :rows="5" maxlength="2000"/></el-form-item>
        <el-form-item class="editor-wide" label="课程封面">
          <input ref="picker" hidden type="file" accept="image/png,image/jpeg,image/webp" @change="cover" />
          <div class="cover-field">
            <button type="button" class="cover-pick" :disabled="saving" @click="picker?.click()">
              <img v-if="preview || form.coverUrl" :src="preview || form.coverUrl" alt="当前封面" />
              <el-icon v-else class="placeholder"><Picture /></el-icon>
              <span>
                <strong><el-icon><Upload /></el-icon>{{ preview || form.coverUrl ? '更换封面' : '选择封面' }}</strong>
                <small>{{ selected?.name || 'PNG、JPEG 或 WebP，最大 5 MB' }}</small>
              </span>
            </button>
            <el-button v-if="preview || form.coverUrl" link type="danger" @click="clearPreview(); form.coverUrl=''">移除封面</el-button>
          </div>
        </el-form-item>
      </el-form>
      <template #footer><el-button :disabled="saving" @click="editing=false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存</el-button></template>
    </el-dialog>
  </section>
</template>
<style scoped>
.cover-field { width:100%; margin-bottom:4px; display:flex; align-items:center; gap:12px; padding:10px 14px; background:#f5f8f9; border-radius:12px }
.cover-pick { flex:1; min-width:0; display:flex; align-items:center; gap:14px; border:0; padding:0; text-align:left; cursor:pointer; background:none; color:#106e64; font:inherit }
.cover-pick:hover strong { text-decoration:underline; text-underline-offset:4px }
.cover-pick img,.cover-pick .placeholder { object-fit:cover; width:90px; height:56px; border-radius:9px; flex:none; background:#e0f1ed; font-size:24px }
.cover-pick strong { display:flex; align-items:center; gap:6px; line-height:22px }
.cover-pick small { display:block; margin-top:3px; font-size:12px; line-height:18px; color:#5c7080; overflow-wrap:anywhere }
@container editor (max-width:440px){.cover-field{flex-wrap:wrap}.cover-pick{flex-basis:100%}}
.details{display:flex;gap:22px;justify-content:space-between}.details>div{flex:1}
dl{display:grid;grid-template-columns:100px 1fr 100px 1fr;gap:18px 12px;font-size:14px}dt{color:#5f7178}dd{margin:0;overflow-wrap:anywhere}
img{width:190px;height:120px;object-fit:cover;border-radius:6px}
h3{border-top:1px solid #e2e9e9;padding-top:21px;font-size:16px;margin:22px 0 9px}
p{white-space:pre-line;line-height:1.9;font-size:14px;color:#435659;overflow-wrap:anywhere}.field{margin:0 18px}

@media(max-width:950px){
 .details{flex-wrap:wrap}.details>div{flex-basis:100%;min-width:0}
 dl{grid-template-columns:84px minmax(0,1fr);gap:13px 9px;line-height:1.55}
 .sc-head h2{line-height:1.5}
}
</style>
