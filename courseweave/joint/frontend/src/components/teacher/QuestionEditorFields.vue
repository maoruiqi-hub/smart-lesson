<script setup lang="ts">
import SegmentedControl from '../shared/SegmentedControl.vue'
import { Delete, Plus, Check } from '@element-plus/icons-vue'
import { computed, inject } from 'vue'
import { difficulties, diffLabels } from './questionData'
import KnowledgeTagInput from './KnowledgeTagInput.vue'
import { teaching } from '../../stores/teaching'

import type { QuestionType } from './questionData'
import type { Difficulty } from '../../api/paperRules'

const props = defineProps<{
  type: QuestionType
  existingChapter?: boolean
}>()

const chapter = defineModel<number | null | undefined>('chapter')
const knowledgeNodeIds = defineModel<number[]>('knowledgeNodeIds', { required: true })
const stem = defineModel<string>('stem', { required: true })
const difficulty = defineModel<Difficulty>('difficulty', { required: true })
const score = defineModel<number>('score', { required: true })
const options = defineModel<string[]>('options', { required: true })
const answerChoices = defineModel<string[]>('answerChoices', { required: true })
const fillAnswers = defineModel<string[][]>('fillAnswers', { required: true })
const judgeAnswer = defineModel<string>('judgeAnswer', { required: true })
const shortAnswer = defineModel<string>('shortAnswer', { required: true })
const analysis = defineModel<string>('analysis', { required: true })

const showTeacherToast = inject<(message: string) => void>('showTeacherToast')
const codingLanguage = defineModel<string>('codingLanguage')
const testCases = defineModel<string>('testCases')
const levels = difficulties.map(id => ({ id, label:diffLabels[id] }))
const choiceLetters = ['A', 'B', 'C', 'D', 'E', 'F']
const isChoiceQuestion = computed(() => props.type === 'single' || props.type === 'multiple')

const getOptionLetter = (index: number) => choiceLetters[index] ?? String.fromCharCode(65 + index)

const addChoiceOption = () => {
  if (options.value.length >= choiceLetters.length) {
    showTeacherToast?.('最多支持 6 个选项')
    return
  }
  options.value.push('')
}

const removeChoiceOption = (index: number) => {
  if (options.value.length <= 2) {
    showTeacherToast?.('选择题至少保留 2 个选项')
    return
  }
  options.value.splice(index, 1)
  answerChoices.value = answerChoices.value.flatMap(letter => {
    const old = letter.charCodeAt(0) - 65
    return old === index ? [] : [getOptionLetter(old > index ? old - 1 : old)]
  })
}

const setSingleAnswer = (letter: string) => {
  answerChoices.value = [letter]
}

const toggleMultipleAnswer = (letter: string) => {
  answerChoices.value = answerChoices.value.includes(letter)
    ? answerChoices.value.filter((item) => item !== letter)
    : [...answerChoices.value, letter].sort()
}

const addFillAnswer = () => {
  fillAnswers.value.push([''])
}

const removeFillAnswer = (index: number) => {
  if (fillAnswers.value.length <= 1) return
  fillAnswers.value.splice(index, 1)
}

const answerSummary = computed(() => {
  if (props.type === 'single') return answerChoices.value[0] || '待设置'
  if (props.type === 'multiple') return answerChoices.value.join('') || '待设置'
  return ''
})
</script>

<template>
  <div class="shared-question-editor">
    <div class="editor-stack writing">
      <slot />
      <el-form-item label="题目内容" required>
        <el-input v-model="stem" class="code-entry" type="textarea" :autosize="{ minRows: 3, maxRows: 8 }"
          placeholder="请输入题目内容。可直接粘贴多行 Python，使用 ~~~ 包围独立代码段。" />
      </el-form-item>

      <section v-if="isChoiceQuestion" class="choices" aria-label="选项与正确答案">
        <header>
          <strong>选项与正确答案</strong>
          <span class="answer-summary">点击字母{{ type === 'multiple' ? '多选' : '单选' }} · {{ answerSummary }}</span>
          <el-button v-if="options.length<choiceLetters.length" link type="primary" :icon="Plus" @click="addChoiceOption">添加选项</el-button>
        </header>
        <div class="choice-editor-list">
          <div v-for="(_, index) in options" :key="index" class="choice-editor-row">
            <button type="button" class="choice-letter" :aria-pressed="answerChoices.includes(getOptionLetter(index))"
              :aria-label="'设为正确答案 ' + getOptionLetter(index)"
              @click="type === 'single' ? setSingleAnswer(getOptionLetter(index)) : toggleMultipleAnswer(getOptionLetter(index))">
              {{ getOptionLetter(index) }}
            </button>
            <el-input v-model="options[index]" :aria-label="'选项 ' + getOptionLetter(index)" placeholder="输入选项内容" />
            <el-icon v-if="answerChoices.includes(getOptionLetter(index))" class="picked" aria-hidden="true"><Check /></el-icon>
            <el-button text circle :icon="Delete" :disabled="options.length<=2"
              :aria-label="'删除选项 ' + getOptionLetter(index)" @click="removeChoiceOption(index)" />
          </div>
        </div>
      </section>

      <el-form-item v-else-if="type === 'fill'" label="参考答案" required>
        <div class="fill-answer-list">
          <div v-for="(row, index) in fillAnswers" :key="index" class="fill-answer-row">
            <span>第 {{ index + 1 }} 空</span>
            <div class="alternatives">
              <div v-for="(_, j) in row" :key="j">
                <el-input v-model="row[j]" :placeholder="j ? '等价答案' : '标准答案'" />
                <el-button v-if="j" link type="danger" @click="row.splice(j, 1)">移除</el-button>
              </div>
              <el-button link type="primary" @click="row.push('')">+ 等价答案</el-button>
            </div>
            <el-button v-if="fillAnswers.length > 1" text type="danger" @click="removeFillAnswer(index)">删空</el-button>
          </div>
          <el-button link type="primary" @click="addFillAnswer">+ 添加一空</el-button>
          <small>共 {{ fillAnswers.length }} 空，按顺序判分，区分大小写和内部空格。</small>
        </div>
      </el-form-item>

      <el-form-item v-else-if="type === 'judge'" label="正确答案" required>
        <SegmentedControl v-model="judgeAnswer" variant="inline" label="正确答案" :options="[{id:'对',label:'正确'},{id:'错',label:'错误'}]" />
      </el-form-item>

      <el-form-item v-else label="参考答案" required>
        <el-input v-model="shortAnswer" type="textarea" :rows="3" placeholder="请输入参考答案或评分要点" />
      </el-form-item>

      <div v-if="type === 'coding'" class="editor-grid">
        <el-form-item label="编程语言"><el-input v-model="codingLanguage" /></el-form-item>
        <el-form-item label="测试用例（可选）"><el-input v-model="testCases" type="textarea" placeholder="JSON 格式，提交后由教师评分" /></el-form-item>
      </div>
      <el-form-item :label="type === 'short' ? '答案解析或评分要点' : '答案解析'" :required="type === 'short'">
        <el-input v-model="analysis" type="textarea" :autosize="{ minRows:2, maxRows:6 }" placeholder="说明解题过程或关键依据" />
      </el-form-item>
    </div>
    <aside class="editor-stack settings" aria-label="题目设置">
      <el-form-item label="所属章节">
        <el-select v-model="chapter" filterable :clearable="!existingChapter" placeholder="整门课程">
          <el-option v-for="node in teaching.course?.catalogNodes" :key="node.id" :label="node.title" :value="node.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="关联知识点" required>
        <KnowledgeTagInput v-model="knowledgeNodeIds" :chapter-id="chapter" follow-chapter />
      </el-form-item>
      <el-form-item label="题目难度">
        <SegmentedControl label="题目难度" variant="panel" v-model="difficulty" :options="levels" />
      </el-form-item>
      <el-form-item label="题目分值">
        <el-input-number v-model="score" aria-label="题目分值" :min=".01" :max="9999.99" :precision="2" :controls="false">
          <template #suffix>分</template>
        </el-input-number>
        <small class="editor-hint">组卷时可另设分值</small>
      </el-form-item>
    </aside>
  </div>
</template>

<style scoped>
.code-entry :deep(textarea) { font: 14px/1.65 Consolas, monospace; tab-size: 4; }
.shared-question-editor { display:grid; grid-template-columns:minmax(0,1fr) minmax(260px,30%); gap:24px; align-items:start }
.writing, .settings { min-width:0 }
.settings { padding:18px; border-radius:14px; background:#f6f8fa }
.settings :deep(.el-input-number .el-input__inner) { text-align:left }
.settings :deep(.el-input-number .el-input__wrapper) { padding-inline:12px }
.settings .editor-hint { margin:5px 0 0; line-height:1.5 }
@container editor (max-width:740px) {
  .shared-question-editor { grid-template-columns:minmax(0,1fr); gap:16px }
  .settings { grid-template-columns:repeat(2,minmax(0,1fr)); padding:14px }
}
@container editor (max-width:520px) {
  .settings { grid-template-columns:minmax(0,1fr) }
  .writing :deep(.panel) { display:grid; grid-template-columns:repeat(3,1fr) }
}

.alternatives { display: grid; gap: 6px; justify-items: start; }
.alternatives > div { width: 100%; display: flex; gap: 8px; }
.fill-answer-list {
  display: flex;
  width: 100%;
  flex-direction: column;
  gap: 12px;
}

.fill-answer-row {
  display: grid;
  grid-template-columns: 42px minmax(0, 1fr) 52px;
  align-items: center;
  gap: 10px;
}

.fill-answer-row {
  grid-template-columns: 74px minmax(0, 1fr) 52px;
}

.fill-answer-row > span {
  color: #42526e;
  font-weight: 700;
}

.choice-editor-list { display:grid; width:100%; grid-template-columns:minmax(0,1fr); gap:6px }
.choices header { display:flex; align-items:center; flex-wrap:wrap; line-height:20px; margin-bottom:6px }
.choices strong { color:#34474f; font-weight:600 }
.choices .el-button.is-link { margin-left:auto; font-size:13px }
.choice-editor-row { display:flex; align-items:center; gap:6px; padding:4px 6px; border-radius:10px; background:#f6f8fa }
.choice-editor-row:has(.picked) { background:#e6f5f1 }
.choice-editor-row:focus-within { box-shadow:inset 0 0 0 1px var(--el-color-primary) }
.choice-editor-row :deep(.el-input__wrapper) { background:transparent; box-shadow:none; padding-inline:4px; min-height:32px }
.choice-editor-row .el-input { min-width:0 }
.choice-editor-row .el-button { color:#748492 }
.choice-editor-row .el-button:hover { color:#b33535 }
.choice-letter { cursor:pointer; flex:none; height:30px; width:30px; border-radius:9px; border:none; background:white; color:#526979; font-weight:650 }
.choice-letter[aria-pressed=true] { background:var(--el-color-primary); color:white }
.choice-letter:hover { box-shadow:0 0 0 1px var(--el-color-primary) }
.picked { color:#087564; font-size:18px }
.answer-summary { margin-left:8px; font-size:12px; color:#536e76; font-weight:400 }
</style>
