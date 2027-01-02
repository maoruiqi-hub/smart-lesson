<script setup lang="ts">
import { invalidateClassEvidence } from '../teaching/classEvidence'
import TablePagination from '../TablePagination.vue'
import { useTablePage } from '../../composables/useTablePage'
import { useListTable } from '../../composables/useListTable'
import { computed, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { getPapers, type PaperItem } from '../../api/papers'
import { publicationHistory, publishExam, type PublishRecord, type PublicationTarget } from '../../api/examSessions'
import { teaching } from '../../stores/teaching'
import { examError as getErrorMessage, publicationId } from '../../utils/examSession'

const visible = defineModel<boolean>({ required: true })
const props = defineProps<{ paperId?: number | null; revision?: number | null; records?: boolean }>()
const emit = defineEmits<{ published: [number[]] }>()
const router = useRouter()
const paper = ref<PaperItem>()
const records = ref<PublishRecord[]>([])
const stateTypes: Record<string,'primary'|'success'|'warning'|'info'> = {
  '进行中':'primary', '待批改':'warning', '已完成':'success', '成绩已发布':'success',
}
const {page,pageSize,visibleRows}=useTablePage(()=>records.value)
useListTable(page,pageSize,records)
const mode = ref<'form' | 'history' | 'success'>('form')
const busy = ref(false)
const loading = ref(false)
const error = ref('')
const ids = ref<number[]>([])
const classChoices = computed(() => teaching.classes.filter(c => c.status === 'OPEN'))
const className = (id: number) => teaching.classes.find(c => c.id === id)?.className || '教学班 #' + id
const classLabel = (id: number) => teaching.classes.find(c => c.id === id)?.semester || ''
const form = reactive({ taskTitle: '', classIds: [] as number[], description: '', durationMinutes: 90,
  counted: true, scoreComponent: '', startAt: '', deadlineAt: '', individual: false })
const slots = reactive<Record<number, PublicationTarget>>({})
const requestId = ref('')
const chapters = computed(() => new Set(paper.value?.questions.map(q => q.catalogNodeId).filter(Boolean)).size)
const tags = computed(() => new Set(paper.value?.questions.flatMap(q => q.knowledgeNodeIds ?? [])).size)
const components = computed(() => {
  const labels = classChoices.value.filter(c => form.classIds.includes(c.id)).flatMap(c => {
    let details = c.courseInfo
    try { details ??= JSON.parse(c.courseInfoJson || '{}') } catch { return [] }
    return Array.isArray(details?.gradeWeights) ? details.gradeWeights.map(w => String(w.label || '')).filter(Boolean) : []
  })
  return labels.length ? [...new Set(labels)] : ['课程考核', '平时成绩']
})
const dateText = (v?: string) => v?.replace('T',' ').slice(0,16) || '—'
const nowInChina = (offset: number) => new Date(Date.now() + 8 * 3600000 + offset * 60000).toISOString().slice(0,16) + ':00'
watch(() => [...form.classIds], () => {
  for (const id of form.classIds) slots[id] ??= {classId:id, startAt:form.startAt, deadlineAt:form.deadlineAt}
  if (!components.value.includes(form.scoreComponent)) form.scoreComponent = components.value.find(label => /考试|考核|测验/.test(label)) || components.value[0] || ''
})
watch(() => form.individual, v => {
  if (v) for (const id of form.classIds) slots[id] = {classId:id, startAt:form.startAt, deadlineAt:form.deadlineAt}
})
let loadId = 0
async function load() {
  const ticket = ++loadId
  if (!visible.value || !props.paperId) return
  mode.value = props.records ? 'history' : 'form'
  paper.value = undefined
  records.value = []
  error.value = ''
  loading.value = true
  try {
    if (props.records) {
      const data = (await publicationHistory(props.paperId)).data
      if (loadId === ticket) records.value = data
    } else {
      const data = (await getPapers()).data.find(p => p.id === props.paperId)
      if (ticket !== loadId) return
      if (!data || data.status !== 'READY' || !data.hasContentSnapshot || (props.revision != null && props.revision !== data.revision)) throw new Error('试卷状态已变化，请刷新列表。')
      paper.value = data
      Object.keys(slots).forEach(key => delete slots[Number(key)])
      const duration = data.durationMinutes || 90
      Object.assign(form, { taskTitle:data.paperTitle, description:data.instructions || '', durationMinutes:duration,
        counted:true, scoreComponent:'', startAt:nowInChina(0),deadlineAt:nowInChina(duration + 30),
        classIds:classChoices.value.length === 1 ? [classChoices.value[0]!.id] : [], individual:false })
      requestId.value = publicationId()
    }
  } catch (reason) {
    error.value = getErrorMessage(reason, '未能加载试卷，请重新打开。')
  } finally { if (ticket === loadId) loading.value = false }
}
watch(() => [visible.value, props.paperId, props.records], load, { immediate:true })
async function submit() {
  if (!paper.value || busy.value) return
  if (!form.taskTitle.trim()) { error.value = '请填写考试名称'; return }
  if (!form.classIds.length) { error.value = '请选择目标教学班'; return }
  const targets = form.classIds.map(classId => form.individual ? slots[classId]!
    : {classId,startAt:form.startAt,deadlineAt:form.deadlineAt})
  if (targets.some(t => !t.startAt || !t.deadlineAt || t.startAt >= t.deadlineAt)) { error.value = '请检查各班开始和截止时间'; return }
  if (!Number.isInteger(form.durationMinutes) || form.durationMinutes < 1 || form.durationMinutes > 1440) { error.value = '考试时长应为 1 到 1440 分钟'; return }
  if (form.counted && !form.scoreComponent) { error.value = '请指定成绩构成'; return }
  error.value = ''
  busy.value = true
  try {
    ids.value = (await publishExam(paper.value.id, { revision:paper.value.revision, requestId:requestId.value, targets,
      taskTitle:form.taskTitle.trim(), durationMinutes:form.durationMinutes, description:form.description,
      counted:form.counted, scoreComponent:form.scoreComponent })).data
    mode.value = 'success'
    form.classIds.forEach(id => invalidateClassEvidence(id))
    emit('published', ids.value)
  } catch (reason) { error.value = getErrorMessage(reason, '发布未确认，请检查发布记录后重试。') }
  finally { busy.value = false }
}
function view(taskId: number) {
  visible.value = false
  router.push({ name:'teacher-task-submissions', params:{ taskId } })
}
</script>

<template>
  <el-dialog v-model="visible" class="exam-publish-dialog assessment-scope" :title="mode === 'history' ? '考试发布记录' : mode === 'success' ? '考试已发布' : '发布考试'"
    :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy" width="min(760px,94vw)" align-center destroy-on-close append-to-body>
    <div v-if="loading" v-loading="true" style="min-height:140px"></div>
    <section v-else-if="mode === 'history'">
      <el-table class="teacher-table" ref="listTable" :data="visibleRows" empty-text="尚未发布考试" max-height="460">
        <el-table-column label="教学班 / 考试" min-width="156"><template #default="{ row }"><strong>{{ className(row.classId) }}</strong><br>{{ row.taskTitle }}</template></el-table-column>
        <el-table-column label="起止时间" width="156"><template #default="{ row }">{{ dateText(row.startAt) }}<br>{{ dateText(row.deadlineAt) }}</template></el-table-column>
        <el-table-column label="状态" width="108" align="center">
          <template #default="{row}"><el-tag size="small" :type="stateTypes[row.state] || 'info'">{{ row.state }}</el-tag></template>
        </el-table-column>
        <el-table-column label="已交 / 待批" width="100" align="center"><template #default="{row}">{{ row.submitted }} / {{ row.pending }}</template></el-table-column>
        <el-table-column label="操作" width="106" align="center"><template #default="{row}"><el-button plain size="small" type="primary" @click="view(row.taskId)">查看答卷</el-button></template></el-table-column>
      </el-table>
      <TablePagination v-model:current-page="page" v-model:page-size="pageSize" :total="records.length"/>
    </section>
    <section v-else-if="mode === 'success'" class="success">
      <p>{{ form.taskTitle }} 已发布至 {{ ids.length }} 个教学班。</p>
      <p v-for="(id, index) in ids" :key="id">{{ className(form.classIds[index]!) }} <el-button type="primary" link @click="view(id)">查看考试任务</el-button></p>
    </section>
    <template v-else-if="paper">
      <div class="paper-summary"><strong>{{ paper.paperTitle }}</strong><span>第 {{ paper.revision }} 版 · {{ paper.questions.length }} 题 · {{ paper.totalScore }} 分 · {{ chapters }} 个章节 · {{ tags }} 个知识点</span></div>
      <el-form label-position="top" class="publish-fields">
        <el-form-item label="考试名称" required><el-input v-model="form.taskTitle" maxlength="160" /></el-form-item>
        <el-form-item label="考试时长（分钟）" required><el-input-number v-model="form.durationMinutes" :min="1" :max="1440" :precision="0" /></el-form-item>
        <el-form-item label="目标教学班" required class="wide">
          <el-select v-model="form.classIds" multiple clearable filterable placeholder="开放教学班（可多选）">
            <el-option v-for="c in classChoices" :key="c.id" :label="className(c.id)" :value="c.id">{{ className(c.id) }} · {{ classLabel(c.id) }}</el-option>
          </el-select>
        </el-form-item>
        <div class="wide schedule"><span>考试时间（北京时间）</span><el-checkbox v-if="form.classIds.length > 1" v-model="form.individual">分班设置时间</el-checkbox></div>
        <div v-if="!form.individual || !form.classIds.length" class="wide times">
          <el-date-picker v-model="form.startAt" type="datetime" placeholder="开始时间" format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DDTHH:mm:ss" />
          至
          <el-date-picker v-model="form.deadlineAt" type="datetime" placeholder="截止时间" format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DDTHH:mm:ss" />
        </div>
        <template v-else>
          <div v-for="id in form.classIds" :key="id" class="wide times">
            <span>{{ className(id) }}</span>
            <el-date-picker v-model="slots[id]!.startAt" type="datetime" format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DDTHH:mm:ss" />
            至
            <el-date-picker v-model="slots[id]!.deadlineAt" type="datetime" format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DDTHH:mm:ss" />
          </div>
        </template>
        <el-form-item label="成绩设置"><el-switch v-model="form.counted" active-text="计入课程成绩" /></el-form-item>
        <el-form-item v-if="form.counted" label="成绩构成"><el-select v-model="form.scoreComponent"><el-option v-for="c in components" :key="c" :value="c" /></el-select></el-form-item>
        <el-form-item label="考试说明" class="wide"><el-input v-model="form.description" type="textarea" :rows="2" maxlength="2000" placeholder="填写作答要求（可选）" /></el-form-item>
      </el-form>
      <div class="notice">个人限时或考试截止时间先到即交卷。</div>
    </template>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <template #footer>
      <el-button :disabled="busy" @click="visible = false">{{ mode === 'form' ? '取消' : '关闭' }}</el-button>
      <el-button v-if="mode === 'form'" type="primary" :disabled="loading || !paper" :loading="busy" @click="submit">确认发布</el-button>
      <el-button v-if="mode === 'success'" type="primary" @click="visible = false; router.push('/teacher/tasks')">进入任务中心</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
:global(.exam-publish-dialog.el-dialog) { margin-block:auto !important; max-height:calc(100dvh - 48px); display:flex; flex-direction:column; }
:global(.exam-publish-dialog .el-dialog__body) { overflow:auto; min-height:0; }
.paper-summary { display:flex; flex-direction:column; gap:6px; padding:14px 16px; color:#175e59; background:#eef7f5; border-left:3px solid #157d71; }
.paper-summary strong { font-size:16px; }
.publish-fields { display:grid; grid-template-columns:1.7fr 1fr; gap:16px 20px; margin-top:18px; }
.publish-fields :deep(.el-form-item) { min-width:0; margin:0; }
.publish-fields :deep(.el-input-number) { width:100%; }
.wide { grid-column:1/-1; }
.schedule, .times, .success p { display:flex; align-items:center; justify-content:space-between; gap:12px; }
.times { flex-wrap:wrap; }
.times :deep(.el-date-editor) { flex:1; min-width:170px; }
.notice, .error { margin:12px 0 0; line-height:1.7; color:#4c616f; }
.error { color:#b12a30; }
@media(max-width:600px){.publish-fields{grid-template-columns:1fr}.times { flex-direction:column; }}
</style>
