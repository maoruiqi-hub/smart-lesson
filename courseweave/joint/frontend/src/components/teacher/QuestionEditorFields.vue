<script setup lang="ts">
import { computed, inject } from 'vue'
import QuestionStem from '../shared/QuestionStem.vue'
import KnowledgeTagInput from './KnowledgeTagInput.vue'
import ChapterSelect from './ChapterSelect.vue'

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

function toggleChoice(index:number, checked:boolean) {
  const letter = getOptionLetter(index)
  answerChoices.value = checked
    ? [...answerChoices.value, letter].sort()
    : answerChoices.value.filter(item => item !== letter)
}

const addFillAnswer = () => {
  fillAnswers.value.push([''])
}

const removeFillAnswer = (index: number) => {
  if (fillAnswers.value.length <= 1) return
  fillAnswers.value.splice(index, 1)
}

</script>

<template>
  <div class="shared-question-editor">
    <div class="question-scope">
      <el-form-item label="题目所属章节">
        <ChapterSelect v-model="chapter" :clearable="!existingChapter" placeholder="整门课程" aria-label="题目所属章节"/>
      </el-form-item>
      <el-form-item label="难度">
        <el-radio-group v-model="difficulty">
          <el-radio value="EASY">简单</el-radio>
          <el-radio value="MEDIUM">中等</el-radio>
          <el-radio value="HARD">困难</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="题目分值">
        <el-input-number v-model="score" :min=".01" :max="9999.99" :precision="2" controls-position="right" />
      </el-form-item>
    </div>

    <el-form-item label="关联知识点" required>
      <KnowledgeTagInput v-model="knowledgeNodeIds" :chapter-id="chapter" follow-chapter chapter-toggle />
    </el-form-item>
    <el-form-item label="题目内容" required>
      <el-input v-model="stem" class="code-entry" type="textarea" :autosize="{ minRows: 3, maxRows: 10 }"
        placeholder="独立代码段用 ~~~ 包围" />
      <details class="stem-preview"><summary>预览题干</summary><QuestionStem :stem="stem" /></details>
    </el-form-item>

    <el-form-item v-if="isChoiceQuestion" label="选项与正确答案" required>
      <div class="choice-editor-list">
        <div v-for="(_, index) in options" :key="index" class="choice-editor-row">
          <el-radio v-if="type==='single'" name="correct-choice" :value="getOptionLetter(index)"
            :model-value="answerChoices[0]" @update:model-value="answerChoices=[getOptionLetter(index)]">
            {{ getOptionLetter(index) }}
          </el-radio>
          <el-checkbox v-else :model-value="answerChoices.includes(getOptionLetter(index))"
            @change="toggleChoice(index,!!$event)">{{ getOptionLetter(index) }}</el-checkbox>
          <el-input v-model="options[index]" :aria-label="`选项 ${getOptionLetter(index)} 内容`" />
          <el-button text type="danger" :aria-label="'删除选项 '+getOptionLetter(index)" @click="removeChoiceOption(index)">删除</el-button>
        </div>
        <el-button v-if="options.length < choiceLetters.length" link type="primary" @click="addChoiceOption">添加选项</el-button>
      </div>
    </el-form-item>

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
        <small>按顺序判分，区分大小写和内部空格。</small>
      </div>
    </el-form-item>

    <el-form-item v-else-if="type === 'judge'" label="正确答案" required>
      <el-radio-group v-model="judgeAnswer">
        <el-radio-button value="对">正确</el-radio-button>
        <el-radio-button value="错">错误</el-radio-button>
      </el-radio-group>
    </el-form-item>

    <el-form-item v-else label="参考答案" required>
      <el-input v-model="shortAnswer" type="textarea" :rows="3" placeholder="参考答案或评分要点" />
    </el-form-item>

    <div v-if="type === 'coding'" class="question-meta-grid">
      <el-form-item label="编程语言"><el-input v-model="codingLanguage" /></el-form-item>
      <el-form-item label="测试用例（可选）"><el-input v-model="testCases" type="textarea" placeholder="JSON 格式，提交后由教师评分" /></el-form-item>
    </div>
    <el-form-item :label="type === 'short' ? '答案解析或评分要点' : '答案解析'" :required="type === 'short'">
      <el-input v-model="analysis" type="textarea" :rows="3" />
    </el-form-item>
  </div>
</template>

<style scoped>
.shared-question-editor {
  display: flex;
  flex-direction: column;
  gap: 15px;
}

.shared-question-editor :deep(.el-form-item) {
  margin-bottom: 0;
}

.question-scope { display:grid; grid-template-columns:minmax(0,1fr) 245px 154px; gap:24px; }
.question-scope .el-radio { margin-right:20px; }
.question-scope .el-radio:last-child { margin-right:0; }
.question-scope > * { min-width: 0; }
.question-meta-grid {
  display: grid;
  grid-template-columns: minmax(180px, 1fr) minmax(160px, 0.7fr);
  gap: 18px;
}

.question-meta-grid :deep(.el-select),
.question-meta-grid :deep(.el-input-number) {
  width: 100%;
}

.code-entry :deep(textarea) { font: 14px/1.65 Consolas, monospace; tab-size: 4; }
.stem-preview { width: 100%; min-width: 0; }
.stem-preview summary { cursor: pointer; font-size: 13px; color: #087a6b; }
.alternatives { display: grid; gap: 6px; justify-items: start; }
.alternatives > div { width: 100%; display: flex; gap: 8px; }
.choice-editor-list,
.fill-answer-list {
  display: flex;
  width: 100%;
  flex-direction: column;
  gap: 8px;
}

.choice-editor-row,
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

.choice-editor-row .el-radio { margin:0; }
.choice-editor-list > .el-button { align-self:flex-start; margin-left:52px; }
.question-scope .el-input-number { width:100%; }

@media (max-width: 755px) {
  .question-scope, .question-meta-grid { grid-template-columns: 1fr; }
}
</style>
