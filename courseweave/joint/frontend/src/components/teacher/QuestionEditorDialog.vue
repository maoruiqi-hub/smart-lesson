<script setup lang="ts">
import { computed, inject, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import SegmentedControl from '../shared/SegmentedControl.vue'
import QuestionRead from './QuestionRead.vue'
import { EditPen, View } from '@element-plus/icons-vue'
import QuestionEditorFields from './QuestionEditorFields.vue'
import { authState } from '../../stores/authStorage'
import { changedKnowledgeIds, useCourseKnowledge } from '../../stores/knowledgeHub'
import { createQuestion, updateQuestion, type QuestionDto } from '../../api/questions'
import { backendTypes, formError, questionForm, questionPayload, typeLabels, type QuestionType } from './questionData'

const props = defineProps<{ question?: QuestionDto; initial?: QuestionType; compose?: boolean }>()
const emit = defineEmits<{ close: []; saved: [value: QuestionDto] }>()
const notify = inject<(message: string) => void>('showTeacherToast', text => ElMessage.warning(text))
const { validKnowledge } = useCourseKnowledge()
const types = (Object.keys(backendTypes) as QuestionType[]).map(id => ({ id, label: typeLabels[backendTypes[id]] }))
const form = ref(questionForm(props.question, props.initial))
const mode = ref<'write' | 'preview'>('write')
const draft = ref<HTMLElement>()
watch(mode, () => draft.value?.parentElement?.scrollTo?.(0, 0), { flush:'post' })
const modes = [{id:'write',label:'编辑',icon:EditPen}, {id:'preview',label:'预览',icon:View}] as const
const preview = computed(() => {
  const data = questionPayload(form.value)
  return { ...data, stem: data.stem || '尚未填写题干', knowledgeNodeIds: form.value.knowledgeNodeIds,
    optionsJson:JSON.stringify(data.options), answerJson:JSON.stringify(data.answer) }
})
const busy = ref(false)
const problem = ref('')
function changeType(type: QuestionType) {
  if (type === 'single') form.value.answerChoices = form.value.answerChoices.slice(0, 1)
  form.value.type = type
  problem.value = ''
}
async function save() {
  if (busy.value || !authState.user) return
  const f = form.value
  problem.value = validKnowledge(f.knowledgeNodeIds).length ? formError(f) : '请至少关联一个知识点。'
  if (problem.value) { notify(problem.value); return }
  busy.value = true
  const fields = {
    ...questionPayload(f),
    knowledgeNodeIds: changedKnowledgeIds(props.question?.knowledgeNodeIds, f.knowledgeNodeIds),
  }
  try {
    const result = props.question
      ? await updateQuestion(props.question.id, fields)
      : await createQuestion({ ...fields, createdBy: authState.user.id })
    if (!result?.data?.id) { problem.value = '保存结果缺少题目编号，请刷新核对。'; return }
    emit('saved', result.data)
  } catch (err) {
    problem.value = err instanceof Error ? err.message : '保存失败，请重试。'
  } finally { busy.value = false }
}
</script>

<template>
  <el-dialog append-to-body :model-value="true" :title="question ? '编辑题目' : '新增题目'" width="1000px" style="height:min(730px, 92dvh)" :close-on-click-modal="false"
    align-center class="editor-dialog question-dialog" :close-on-press-escape="!busy" :show-close="!busy" @close="emit('close')">
    <template #header="{ titleId, titleClass }">
      <span :id="titleId" :class="titleClass">{{ question ? '编辑题目' : '新增题目' }}</span>
      <SegmentedControl v-model="mode" :disabled="busy" variant="inline" label="编辑模式" :options="modes" />
    </template>
    <section v-show="mode==='preview'" ref="draft" class="draft-preview">
      <QuestionRead v-if="mode==='preview'" :question="preview" :points="form.score" answers tags />
    </section>
    <el-form v-show="mode==='write'" label-position="top" :disabled="busy" :inert="busy" @submit.prevent>
      <QuestionEditorFields :type="form.type" :existing-chapter="!!question?.catalogNodeId" v-model:chapter="form.catalogNodeId" v-model:knowledge-node-ids="form.knowledgeNodeIds"
        v-model:stem="form.stem" v-model:difficulty="form.difficulty" v-model:score="form.score"
        v-model:options="form.options" v-model:answer-choices="form.answerChoices" v-model:fill-answers="form.fillAnswers"
        v-model:judge-answer="form.judgeAnswer" v-model:short-answer="form.shortAnswer" v-model:analysis="form.analysis"
        v-model:coding-language="form.codingLanguage" v-model:test-cases="form.testCases">
        <SegmentedControl label="题目类型" variant="panel" :options="types" :model-value="form.type" @update:model-value="changeType" />
      </QuestionEditorFields>
    </el-form>
    <template #footer>
      <div class="sc-head question-actions">
        <span v-if="problem" role="alert">{{ problem }}</span>
        <span v-else-if="compose" class="sc-secondary">保存到个人题库并加入本卷</span>
        <div class="sc-tools">
          <el-button :disabled="busy" @click="emit('close')">取消</el-button>
          <el-button type="primary" :loading="busy" @click="save">{{ compose ? '保存题目' : question ? '保存' : '创建' }}</el-button>
        </div>
      </div>
    </template>
  </el-dialog>
</template>

<style scoped>
.draft-preview { max-width:840px; margin:6px auto }
.el-dialog__title { margin-right:auto }
@media(max-width:480px) {
  .question-actions .sc-secondary { display:none }
  .segmented-control.inline :deep(.segment-btn) { padding-inline:7px }
}
.question-actions { width: 100%; text-align: left; font-size: 13px }
.question-actions .sc-tools { margin-left: auto }
[role="alert"] { color: #af382f; }
</style>
