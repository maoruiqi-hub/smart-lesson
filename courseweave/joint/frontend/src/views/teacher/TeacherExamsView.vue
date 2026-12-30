<script setup lang="ts">
import ContextNote from '../../components/shared/ContextNote.vue'
import WorkspaceHeading from '../../components/shared/WorkspaceHeading.vue'
import SegmentedControl from '../../components/shared/SegmentedControl.vue'
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus, ArrowDown } from '@element-plus/icons-vue'
import { useRoute, useRouter } from 'vue-router'
import { confirmDanger, confirmPrimary } from '../../utils/confirm'
import { appendQuestionKnowledge, batchQuestions, copyQuestion, deleteQuestion, getQuestionBank,
  initializeQuestions, questionWorkbook, type QuestionDto } from '../../api/questions'
import ReviewDesk from '../../components/teaching/ReviewDesk.vue'
import { sceneStatus } from '../../stores/portable'
import { scopedClasses, teaching } from '../../stores/teaching'
import { useCourseKnowledge } from '../../stores/knowledgeHub'
import { diffLabels } from '../../components/teacher/questionData'
import QuestionList from '../../components/teacher/QuestionList.vue'
import QuestionEditorDialog from '../../components/teacher/QuestionEditorDialog.vue'
import QuestionImportDialog from '../../components/teacher/QuestionImportDialog.vue'
import KnowledgeTagInput from '../../components/teacher/KnowledgeTagInput.vue'
import AiPaperDialog from '../../components/teacher/AiPaperDialog.vue'
import PaperLibrary from '../../components/teacher/PaperLibrary.vue'

const router = useRouter()
const route = useRoute()
const { loadKnowledge, validKnowledge } = useCourseKnowledge()
const classTab = computed(() => route.query.tab === 'classes')
const room = computed(() => scopedClasses.value.find(c => c.status === 'OPEN')?.id)
const paperTab = computed(() => route.query.tab === 'papers')
const loading = ref(false)
const failure = ref(false)
const working = ref(false)
const questions = ref<QuestionDto[]>([])
const selection = ref<QuestionDto[]>([])
const filtered = ref<QuestionDto[]>([])
const ids = computed(() => selection.value.map(q => q.id))
const publicSelected = computed(() => selection.value.some(q => q.bankCode))
const editor = ref<{ question?: QuestionDto }>()
const showImport = ref(false)
const showAi = ref(route.query.action==='ai')
const batch = ref(false)
const tags = ref<number[]>([])
const library = ref<InstanceType<typeof PaperLibrary>>()

async function reload() {
  if (loading.value) return
  failure.value = false
  loading.value = true
  try {
    await loadKnowledge()
    if (!paperTab.value && !classTab.value) questions.value = await getQuestionBank()
  } catch { failure.value = true }
  finally { loading.value = false }
}
onMounted(reload)
watch([paperTab, classTab], () => { selection.value = []; void reload() })
function navigate(tab: 'questions' | 'papers' | 'classes') {
  return router.push({ path: '/teacher/exams', query: tab !== 'questions' ? { tab } : {} })
}
async function generated() {
  showAi.value = false
  if (paperTab.value) await library.value?.load()
  else await navigate('papers')
}
async function mutate(action: () => Promise<unknown>, notice: string) {
  if (working.value) return
  working.value = true
  try {
    await action()
    batch.value = false
    ElMessage.success(notice)
    await reload()
  } catch { /* The request interceptor reports the business error. */ }
  finally { working.value = false }
}
function initialize() {
  confirmPrimary('按课程知识点编码导入公共 Python 题目。已初始化的题目会跳过，个人题目保留。', async () => {
    working.value = true
    try {
      const { data } = await initializeQuestions()
      ElMessage.success('新增 ' + data.added + ' 题，跳过 ' + data.skipped + ' 题。')
      await reload()
    } finally { working.value = false }
  }, '确认初始化', '初始化公共题库')
}
function addToBasket() {
  if (selection.value.some(q => q.status !== 'PUBLISHED' || !validKnowledge(q.knowledgeNodeIds ?? []).length)) {
    ElMessage.warning('请先移除停用或待补充知识点的题目。')
    return
  }
  router.push({ path: '/teacher/exams/compose', query: { ids: ids.value.join(',') } })
}
function remove(rows: QuestionDto[]) {
  const used = rows.filter(q => q.paperCount || q.usageCount).length
  confirmDanger('确认删除 ' + rows.length + ' 道个人题目？' + (used ? '其中 ' + used + ' 道已被引用，历史试卷仍保留，草稿可能需要换题。' : ''), async () => {
    let n = 0
    try {
      for (const row of rows) { await deleteQuestion(row.id); n++ }
      ElMessage.success('已删除 ' + n + ' 道题目。')
    } catch { ElMessage.warning('删除中断，已删除 ' + n + ' 道题目，请核对列表。') }
    finally { await reload() }
  })
}
function change(command: string) {
  if (publicSelected.value) return
  if (command === 'delete') return remove(selection.value)
  const target = [...ids.value]
  const status = command === 'DISABLED' || command === 'PUBLISHED' ? command : undefined
  const verb = status === 'DISABLED' ? '停用' : status ? '启用' : '修改难度为“' + diffLabels[command as keyof typeof diffLabels] + '”'
  confirmPrimary('已选 ' + target.length + ' 道个人题目，确认' + verb + '？',
    () => mutate(() => batchQuestions(target, status ? { status } : { difficulty:command }), '已更新 ' + target.length + ' 道题目。'))
}
async function download(scope: string) {
  const target = scope === 'selection' ? ids.value : scope === 'filter' ? filtered.value.map(q => q.id) : []
  if (scope !== 'all' && !target.length) return
  try { await questionWorkbook(target) }
  catch (e) { ElMessage.error(e instanceof Error ? e.message : '导出失败') }
}
</script>

<template>
  <div class="sc-page list-page">
    <WorkspaceHeading title="题库组卷" class="bank-heading">
      <SegmentedControl label="管理内容" :model-value="classTab ? 'classes' : paperTab ? 'papers' : 'questions'"
        :options="[{id:'questions', label:'题库管理'}, {id:'papers', label:'试卷管理'}, {id:'classes', label:'分班组卷'}]"
        @update:model-value="navigate" />
      <div class="sc-tools">
        <el-button @click="router.push('/teacher/exams/compose')">手动组卷</el-button>
        <el-button @click="router.push('/teacher/exams/compose/auto')">自动组卷</el-button>
        <el-button v-if="sceneStatus && !sceneStatus.PAPER" disabled>AI 组卷暂不可用</el-button>
        <el-button v-else @click="showAi = true">AI 组卷</el-button>
      </div>
    </WorkspaceHeading>
    <el-alert v-if="failure" title="加载失败，请重新获取题库及知识点。" type="error" :closable="false">
      <el-button link @click="reload">重试</el-button>
    </el-alert>
    <div v-if="classTab" class="class-papers">
      <ReviewDesk v-if="room && !loading && !failure" :key="room" :room="room" />
      <el-empty v-else-if="!room" description="请先选择开放的教学班" />
    </div>
    <PaperLibrary v-else-if="paperTab"  ref="library" />
    <section v-else v-loading="loading || working" class="sc-panel list-stack">
      <div class="sc-head">
        <div class="sc-tools">
          <el-button type="primary" :icon="Plus" @click="editor = {}">新增题目</el-button>
          <el-button @click="showImport = true">导入题目</el-button>
          <el-dropdown trigger="click" @command="download">
            <el-button>导出<el-icon class="el-icon--right"><ArrowDown /></el-icon></el-button>
            <template #dropdown><el-dropdown-menu>
              <el-dropdown-item command="selection" :disabled="!selection.length">已选题目（{{ selection.length }}）</el-dropdown-item>
              <el-dropdown-item command="filter" :disabled="!filtered.length">筛选结果（{{ filtered.length }}）</el-dropdown-item>
              <el-dropdown-item command="all">全部可见题目</el-dropdown-item>
            </el-dropdown-menu></template>
          </el-dropdown>
        </div>
        <el-button v-if="teaching.course?.canEdit" link type="primary" @click="initialize">初始化公共题库</el-button>
      </div>
      <QuestionList :questions="questions" @selected="selection = $event" @filter="filtered = $event"
        @edit="editor = { question: $event }" @delete="remove([$event])"
        @copy="q => mutate(() => copyQuestion(q.id), '已复制到个人题库。')">
        <el-button size="small" type="primary" @click="addToBasket">加入试题篮</el-button>
        <el-button size="small" :disabled="publicSelected" @click="tags = []; batch = true">补充知识点</el-button>
        <el-dropdown :disabled="publicSelected" trigger="click" @command="change">
          <el-button size="small" :disabled="publicSelected" :title="publicSelected ? '公共题目请先复制' : ''">批量管理</el-button>
          <template #dropdown><el-dropdown-menu>
            <el-dropdown-item v-for="(label, code) in diffLabels" :key="code" :command="code">改为{{ label }}</el-dropdown-item>
            <el-dropdown-item command="PUBLISHED" divided>启用</el-dropdown-item>
            <el-dropdown-item command="DISABLED">停用</el-dropdown-item>
            <el-dropdown-item command="delete" divided>删除</el-dropdown-item>
          </el-dropdown-menu></template>
        </el-dropdown>
      </QuestionList>
    </section>
    <el-dialog class="editor-dialog" v-model="batch" title="批量补充知识点" width="610px" align-center style="margin-block:auto">
      <ContextNote style="margin-block:12px">已选择 {{ selection.length }} 道个人题目，原有知识点将保留。</ContextNote>
      <KnowledgeTagInput v-model="tags" />
      <template #footer>
        <el-button @click="batch = false">取消</el-button>
        <el-button type="primary" :disabled="!tags.length" :loading="working" @click="mutate(() => appendQuestionKnowledge(ids,tags), '已补充知识点。')">确认补充</el-button>
      </template>
    </el-dialog>
    <QuestionEditorDialog v-if="editor" :question="editor.question" @close="editor = undefined"
      @saved="editor = undefined; ElMessage.success('题目已保存'); reload()" />
    <QuestionImportDialog v-if="showImport" @close="showImport = false" @imported="reload" />
    <AiPaperDialog v-if="showAi" @close="showAi = false" @done="generated" />
  </div>
</template>

<style scoped>
.class-papers { min-height:0; overflow:auto }
.bank-heading .sc-tools { margin-left:auto }
@media (max-width:1320px) {
  .bank-heading :deep(.segment-btn) { padding-inline:12px }
  .bank-heading .sc-tools { gap:6px }
  .bank-heading .el-button { padding-inline:9px }
}
.bank-heading .el-button { margin:0 }
@media (max-width: 900px), (max-height: 600px) {
  .bank-heading { padding:10px 14px; gap:8px }
  .bank-heading :deep(.segment-btn) { padding:7px 12px }
  .bank-heading .el-button { padding-inline:9px }
}
@media (max-width:760px) {
  .sc-panel > .sc-head .sc-tools{gap:6px}
  .sc-panel > .sc-head .el-button{padding-inline:8px;margin:0}
  .bank-heading .sc-tools { margin-left:0; gap:6px }
  .bank-heading :deep(.segment-btn) { flex:1 }
}
@media (max-height:600px) and (min-width:761px) {
  .bank-heading { padding-block:6px }
  .sc-page.list-page { gap:6px }
  .sc-page.list-page > .sc-panel.list-stack { padding-block:6px }
  .list-page .list-stack > .sc-head { margin-bottom:4px }
}
</style>
