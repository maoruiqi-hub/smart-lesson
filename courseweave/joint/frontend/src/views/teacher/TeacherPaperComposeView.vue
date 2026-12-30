<script setup lang="ts">
import { computed, inject, onMounted, onUnmounted, reactive, ref, watch, type Ref } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { ArrowDown } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import SegmentedControl from '../../components/shared/SegmentedControl.vue'
import PaperComposeNav from '../../components/teacher/PaperComposeNav.vue'
import PaperBasket from '../../components/teacher/PaperBasket.vue'
import PaperRulesForm from '../../components/teacher/PaperRulesForm.vue'
import GenerationSummaryPanel from '../../components/teacher/GenerationSummaryPanel.vue'
import QuestionEditorDialog from '../../components/teacher/QuestionEditorDialog.vue'
import QuestionList from '../../components/teacher/QuestionList.vue'
import ExamPreview from '../../components/teacher/ExamPreview.vue'
import ExamPublishDialog from '../../components/teacher/ExamPublishDialog.vue'
import { backendTypes, typeLabels, type QuestionType } from '../../components/teacher/questionData'
import { defaultRules, restoreRules, entries, paperRow, sumScore, validateRows, type PaperRow } from '../../components/teacher/paperEditor'
import { usePaperGeneration } from '../../components/teacher/usePaperGeneration'
import { getQuestion, getQuestionBank, type QuestionDto } from '../../api/questions'
import { createPaper, getPapers, updatePaper, type PaperItem, type PaperPayload } from '../../api/papers'
import { useCourseKnowledge } from '../../stores/knowledgeHub'
import { authState } from '../../stores/authStorage'

const props = defineProps<{ composeMode?: 'manual' | 'auto' }>()
const auto = props.composeMode === 'auto'
const route = useRoute()
const router = useRouter()
const notify = inject<(message: string) => void>('showTeacherToast', text => ElMessage.warning(text))
const { loadKnowledge, validKnowledge } = useCourseKnowledge()
const form = reactive({ title:'Python程序设计综合测验', minutes:90, instructions:'' })
const bank = ref<QuestionDto[]>([])
const byId = computed(() => new Map(bank.value.map(q => [q.id, q])))
const papers = ref<PaperItem[]>([])
const selected = ref<QuestionDto[]>([])
const rows = ref<PaperRow[]>([])
const toolbar = ref<HTMLElement>()
const reviewPanel = ref<'basket' | 'analysis'>('basket')
const manualPanel = ref<'basics' | 'bank' | 'basket'>('bank')
const loaded = ref(false)
const failure = ref('')
const loading = ref(false)
const selectedType = ref<QuestionType>()
const draftId = ref<number>()
const revision = ref<number>()
const saving = ref(false)
const completed = ref<PaperItem>()
const preview = ref(false)
const publish = ref(false)
const list = ref<InstanceType<typeof QuestionList>>()
const { rule, result, configuring, checking, busy, problem, generate, toggleLock, scheduleCheck } =
  usePaperGeneration(auto, loaded, byId, rows)
const disabled = computed(() => loading.value || saving.value || busy.value || !loaded.value)
const canFinish = computed(() => !disabled.value && (!auto || (!checking.value && result.value?.feasible)))
const display = computed(() => completed.value?.questions.map(q => paperRow(q, q.questionScore)) ?? rows.value)
const picked = computed(() => rows.value.map(q => q.id))
const source = Number(route.query.paperId)
const savedState = ref('')
// 从长规则页切回结果时回到第一题。原地换题、调分时保留当前位置。
watch(configuring, editing => {
  if (!auto) return
  if (!editing) reviewPanel.value = 'basket'
  toolbar.value?.scrollIntoView?.({ block:'nearest' })
}, { flush:'post' })
const currentState = computed(() => JSON.stringify([form, entries(rows.value), auto ? rule.value : null]))
const dirty = computed(() => loaded.value && !completed.value && currentState.value !== savedState.value)
const scopeGuard = inject<Ref<(() => Promise<boolean>) | null> | null>('teacherScopeGuard',null)
async function confirmLeave() {
  if (saving.value) { notify('正在保存试卷，请稍候。'); return false }
  if (!dirty.value) return true
  return ElMessageBox.confirm('离开后将丢失本次调整的试题、顺序和分值。可以先保存草稿。','试卷尚未保存',{
    customClass:'smart-confirm-dialog',type:'warning',confirmButtonType:'danger',
    confirmButtonText:'放弃修改',cancelButtonText:'继续组卷',closeOnClickModal:false,
  }).then(()=>true,()=>false)
}
function beforeUnload(e:BeforeUnloadEvent) {
  if (dirty.value) { e.preventDefault();e.returnValue='' }
}
onBeforeRouteLeave(confirmLeave)
onMounted(() => {
  if (scopeGuard) scopeGuard.value=confirmLeave
  window.addEventListener('beforeunload',beforeUnload)
})
onUnmounted(() => {
  if (scopeGuard?.value===confirmLeave) scopeGuard.value=null
  window.removeEventListener('beforeunload',beforeUnload)
})
function add(questions: QuestionDto[]) {
  const duplicate = questions.filter(q => picked.value.includes(q.id))
  if (duplicate.length) notify('已在试题篮中的题目不会重复加入。')
  for (const q of questions) {
    if (picked.value.includes(q.id)) continue
    if (q.status === 'DISABLED' || q.status === 'DRAFT' || !validKnowledge(q.knowledgeNodeIds ?? []).length) {
      notify('题目 #' + q.id + ' 已停用或缺少有效知识点。')
      continue
    }
    rows.value.push(paperRow(q))
  }
  list.value?.clear()
}

function restore(paper?: PaperItem) {
  if (!paper || paper.status !== 'DRAFT') throw new Error('未找到可编辑的草稿，请返回试卷管理。')
  if ((paper.generateType === 'AUTO') !== auto) throw new Error('组卷方式与草稿不一致，请从试卷管理进入。')
  draftId.value = paper.id
  revision.value = paper.revision
  form.title = paper.paperTitle
  form.minutes = paper.durationMinutes
  form.instructions = paper.instructions ?? ''
  rows.value = [...paper.questions].sort((a,b) => a.sortOrder - b.sortOrder)
    .map(item => paperRow(byId.value.get(item.id) ?? item, item.questionScore))
  if (auto) {
    if (!paper.ruleJson) throw new Error('自动组卷草稿缺少规则，请核对此试卷。')
    rule.value = restoreRules(paper.ruleJson)
    configuring.value = !rows.value.length
  }
}

async function load() {
  failure.value = ''
  loading.value = true
  try {
    const [questions, library] = await Promise.all([
      getQuestionBank(), auto || source ? getPapers() : Promise.resolve({data:[]}), loadKnowledge(),
    ])
    bank.value = questions
    papers.value = library.data
    if (source) restore(papers.value.find(row => row.id === source))
    savedState.value = currentState.value
    if (!source && route.query.ids && !auto) {
      const ids = String(route.query.ids).split(',').map(Number)
      const resolved = ids.flatMap(id => byId.value.get(id) ?? [])
      if (resolved.length !== ids.length) throw new Error('所选题目已变化，请返回题库重新选择。')
      add(resolved)
    }
    loaded.value = true
  } catch (e) { failure.value = e instanceof Error ? e.message : '试卷或题库加载失败。' }
  finally { loading.value = false }
}
onMounted(load)
async function created(question: QuestionDto) {
  selectedType.value = undefined
  // Use the database timestamp (the original creation response can have finer precision).
  loading.value = true
  try {
    const { data } = await getQuestion(question.id)
    bank.value.unshift(data)
    add([data])
  } catch {
    notify('题目已入库，读取失败，请刷新后再加入试卷。')
  } finally { loading.value = false }
}

async function persist(status: 'DRAFT' | 'READY', openPublish=false) {
  if (disabled.value || !authState.user || (status === 'READY' && !canFinish.value)) return
  if (!form.title.trim() || !form.minutes || form.minutes < 1) { notify('请填写试卷名称及考试时长。'); return }
  const issue = validateRows(rows.value)
  if (issue) { notify(issue); return }
  const payload: PaperPayload = {
    paperTitle:form.title.trim(), durationMinutes:form.minutes, instructions:form.instructions, status,
    createdBy:authState.user.id, totalScore:sumScore(rows.value), generateType:auto ? 'AUTO' : 'MANUAL',
    questions: entries(rows.value), revision:revision.value,
    rule: auto ? { ...rule.value, action:'VALIDATE', questions:undefined, replaceId:undefined } : undefined,
  }
  const submitting = currentState.value
  saving.value = true
  try {
    const { data } = draftId.value ? await updatePaper(draftId.value, payload) : await createPaper(payload)
    if (!data?.id) { notify('无法确认保存结果，请到试卷管理核对。'); return }
    draftId.value = data.id
    revision.value = data.revision
    savedState.value = submitting
    if (status === 'DRAFT') {
      ElMessage.success('草稿已保存')
      await router.replace?.({ query:{ paperId:data.id } })
      return
    }
    const saved = (await getPapers()).data.find(item => item.id === data.id)
    if (!saved || saved.status !== 'READY') throw new Error('试卷已保存，请从列表重新查看。')
    completed.value = saved
    preview.value = !openPublish
    publish.value = openPublish
  } catch (e) {
    if (status === 'READY' && revision.value !== payload.revision && draftId.value) {
      failure.value = e instanceof Error ? e.message : '请到试卷列表核对保存结果。'
      loaded.value = false
    }
  } finally { saving.value = false }
}
</script>

<template>
  <div v-loading="loading" class="sc-page compose" :data-panel="auto ? undefined : manualPanel" :class="{ 'list-page': !completed && (!auto || !configuring) }">
    <header ref="toolbar" class="sc-head">
      <PaperComposeNav :active="auto ? 'auto' : 'manual'" />
      <div v-if="completed" class="sc-tools">
        <span class="saved">试卷已保存</span>
        <el-button @click="preview = true">预览试卷</el-button>
        <el-button type="primary" @click="publish = true">发布考试</el-button>
      </div>
      <div v-else-if="!configuring" class="sc-tools actions">
        <span v-if="draftId" class="sc-secondary">草稿 #{{ draftId }}</span>
        <el-button v-if="auto" :disabled="disabled" @click="configuring = true">修改规则</el-button>
        <el-button v-if="auto" :disabled="disabled" :loading="busy" @click="generate()">重新组卷</el-button>
        <el-button :disabled="disabled || !rows.length" @click="persist('DRAFT')">保存草稿</el-button>
        <el-button :disabled="disabled || !rows.length" @click="preview = true">预览试卷</el-button>
        <el-button plain type="primary" :disabled="!canFinish || !rows.length" @click="persist('READY')">完成组卷</el-button>
        <el-button type="primary" :disabled="!canFinish || !rows.length" @click="persist('READY',true)">发布考试</el-button>
      </div>
    </header>
    <el-alert v-if="failure" type="error" :closable="false" :title="failure">
      <el-button link @click="load">重新加载</el-button>
    </el-alert>
    <section v-if="completed" class="sc-panel done">
      <h2>{{ completed.paperTitle }}</h2>
      <p>共 {{ display.length }} 题　{{ completed.totalScore }} 分　{{ completed.durationMinutes }} 分钟</p>
      <p>试卷已保存，可按班发布。</p>
      <el-button @click="router.push('/teacher/exams?tab=papers')">查看试卷管理</el-button>
    </section>
    <template v-else-if="loaded">
      <SegmentedControl v-if="!auto" v-model="manualPanel" class="manual-panels" label="组卷工作区"
        :options="[{ id:'basics', label:'试卷信息', short:'信息' }, { id:'bank', label:'从题库选题', short:'选题' },
        { id:'basket', label:'试题篮', short:'题篮', count:rows.length }]" />
      <div class="sc-panel basics" :class="{auto}" :inert="disabled">
        <label>试卷名称<el-input v-model="form.title" maxlength="160" aria-label="试卷名称" /></label>
        <label>考试时长<el-input-number v-model="form.minutes" :precision="0" :min="1" :max="1440" :controls="false" aria-label="考试时长" /> 分钟</label>
        <label v-if="auto">目标总分<el-input-number v-model="rule.totalScore" :precision="2" :min=".01" :controls="false" aria-label="目标总分" /> 分</label>
        <label>试卷说明<el-input v-model="form.instructions" placeholder="选填" maxlength="8000" aria-label="试卷说明" /></label>
      </div>
      <PaperRulesForm v-if="auto && configuring" v-model="rule" :result="result" :busy="busy" :checking="checking"
        :problem="problem" :papers="papers" :questions="bank" :existing="rows.length > 0" @generate="generate()"
        @back="configuring = false" @reset="rule = defaultRules()" @retry="scheduleCheck" />
      <template v-else>
        <el-alert v-if="problem" :title="problem" type="error" :closable="false">
          <el-button link @click="scheduleCheck">重新校验</el-button>
        </el-alert>
        <SegmentedControl v-if="auto" v-model="reviewPanel" class="review-panels" label="组卷结果视图"
          :options="[{ id:'basket', label:'组卷结果', count:rows.length }, { id:'analysis', label:'试卷分析' }]" />
        <div v-if="auto" class="auto-result" :data-panel="reviewPanel">
          <PaperBasket v-model="rows" auto :locked="rule.lockedQuestionIds" :busy="disabled"
            @lock="toggleLock" @replace="generate" />
          <GenerationSummaryPanel :rows="rows" :result="result" :checking="checking" :rule="rule" />
        </div>
        <div v-else class="manual" :inert="disabled">
          <section class="sc-panel list-stack">
            <QuestionList ref="list" :questions="bank" compose :picked="picked" @selected="selected = $event" @picked="q => add([q])">
              <template #heading>
                <div class="sc-head">
                  <h2>从题库选题</h2>
                  <el-dropdown trigger="click">
                    <el-button>新增题目<el-icon class="el-icon--right"><ArrowDown /></el-icon></el-button>
                    <template #dropdown>
                      <el-dropdown-menu>
                        <el-dropdown-item v-for="(type,key) in backendTypes" :key="key" @click="selectedType = key">
                          {{ typeLabels[type] }}
                        </el-dropdown-item>
                      </el-dropdown-menu>
                    </template>
                  </el-dropdown>
                </div>
              </template>
              <el-button size="small" type="primary" @click="add(selected)">加入试题篮</el-button>
            </QuestionList>
          </section>
          <PaperBasket v-model="rows" :busy="disabled" />
        </div>
      </template>
    </template>
    <QuestionEditorDialog v-if="selectedType" compose :initial="selectedType" @close="selectedType = undefined" @saved="created" />
    <ExamPreview v-if="preview" :rows="display" :title="form.title" :instructions="form.instructions"
      :minutes="form.minutes" :paper-id="completed?.id" :publishable="!!completed"
      @close="preview = false" @publish="preview = false; publish = true" />
    <ExamPublishDialog v-model="publish" :paper-id="completed?.id" :revision="completed?.revision" />
  </div>
</template>

<style scoped>
.compose { gap:14px; }
.compose > header { padding:5px 0; }
.saved { color:#126657; }
.basics { display:grid; grid-template-columns:minmax(220px,1.1fr) auto minmax(190px,1fr); padding:14px 20px; gap:18px; }
.basics.auto { grid-template-columns:minmax(250px,1.3fr) auto auto minmax(180px,1fr); }
.basics label { min-width:0; display:flex; align-items:center; gap:9px; font-size:14px; white-space:nowrap; }
.basics .el-input-number { width:76px; }
.basics :deep(.el-input-number .el-input__wrapper) { padding-inline:6px; }
.auto-result,.manual { display:grid; gap:16px; grid-template-columns:minmax(0,1fr) clamp(310px,26vw,380px); align-items:start; }
.manual {
  flex: 1 0 auto;
  grid-template-columns:minmax(0,1fr) clamp(350px,30vw,470px);
  align-items:stretch;
}
@media (min-width: 1141px) {
  .manual > :deep(.basket) { position:static; min-height:0; max-height:none; }
  .manual > :deep(.basket .basket-rows) { flex:1; contain:size; }
}
.manual-panels,.review-panels { display:none }
.auto-result { flex:1 1 0; min-height:260px; align-items:stretch }
.auto-result > :deep(.basket), .auto-result > :deep(.summary) { min-height:0; min-width:0 }
.auto-result > :deep(.summary) { overflow-y:auto; overscroll-behavior:contain; scrollbar-width:thin }
@media(max-width:1000px), (max-height:600px) {
  .compose .review-panels { display:flex }
  .compose.list-page:has(.auto-result) { height:auto; flex:none }
  .compose .auto-result { grid-template-columns:minmax(0,1fr); flex:none }
  .auto-result > :deep(.basket) { display:block }
  .auto-result[data-panel="basket"] > :deep(.summary),
  .auto-result[data-panel="analysis"] > :deep(.basket) { display:none }
  .auto-result > :deep(.summary), .auto-result :deep(.basket-rows) { overflow:visible }
}
@media (max-width:1140px), (max-height:600px) {
  .compose .manual-panels { display:flex }
  .compose[data-panel="basics"] .manual,
  .compose[data-panel="basket"] .manual > .list-stack,
  .compose[data-panel="bank"] .manual > :deep(.basket),
  .compose[data-panel]:not([data-panel="basics"]) .basics { display:none }
  .compose .manual { grid-template-columns:minmax(0,1fr); min-height:0 }
  .manual > .list-stack { min-height: 0 }
  .manual > :deep(.basket) { position:static; min-height: 280px; max-height:none }
  .manual > :deep(.basket .basket-rows) { contain:none }
}
@media (max-height:600px) {
  .compose .manual-panels :deep(.segment-btn) { padding-block:5px }
  .compose .manual .sc-head { margin:0 }
  .compose .manual .sc-head h2 { display:none }
  .compose .manual .sc-head .el-button { height:28px }
  .compose.list-page { gap:6px }

}
.manual > section { padding-inline:17px; }
.done { text-align:center; padding-block:52px; }
.done p { color:#5a737d; margin-block:20px; }
@media (max-height:800px) {
  .compose.list-page > header { padding:0; }
  .compose.list-page .basics { padding-block:8px; }
  .manual > .list-stack { padding-block:10px; }
  .manual .sc-head { margin-bottom:5px; }
}
@media (min-width:761px) and (max-height:600px) {
  .manual > .list-stack { padding-block:6px }
}
@media (max-width:1440px) {
  .actions { gap:7px; }
  .actions .el-button { padding-inline:11px; }
  .manual { grid-template-columns:minmax(0,1fr) 340px; }
}
@media (max-width:1140px) {
  .basics,.basics.auto { grid-template-columns:1fr 1fr; }
  .manual { grid-template-columns:1fr; }
}

@media(max-width:760px){
 .sc-page.compose{width:100%;min-width:0;grid-template-columns:minmax(0,1fr)}
 .compose>.sc-head{align-items:stretch}
 .compose .basics,.compose .basics.auto{grid-template-columns:minmax(0,1fr);padding:14px;gap:10px}
 .compose .basics label{min-width:0;display:grid;grid-template-columns:65px minmax(0,1fr) auto}
 .basics .el-input-number{width:100%}
 .compose .actions{gap:4px;justify-content:flex-start}
 .compose .actions :deep(.el-button){margin:0;padding:8px}
}
</style>
