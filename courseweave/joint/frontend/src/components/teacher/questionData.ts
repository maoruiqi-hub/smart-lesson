import type { QuestionDto } from '../../api/questions'
export { stripOption } from '../shared/statement'
import { stemText, stripOption } from '../shared/statement'
import type { RuleType, Difficulty } from '../../api/paperRules'

export const backendTypes = {
  single: 'SINGLE', multiple: 'MULTIPLE', judge: 'JUDGE', fill: 'FILL', short: 'SHORT', coding: 'CODING',
} as const
export type QuestionType = keyof typeof backendTypes
export const writingLines: Record<string, number> = { SHORT: 4, CODING: 7 }
export const typeLabels: Record<RuleType, string> = {
  SINGLE: '单选题', MULTIPLE: '多选题', JUDGE: '判断题', FILL: '填空题', SHORT: '简答题', CODING: '编程题',
}
export const typeKeys = Object.keys(typeLabels) as RuleType[]
export const diffLabels: Record<Difficulty, string> = { EASY: '简单', MEDIUM: '中等', HARD: '困难' }
export const difficulties = Object.keys(diffLabels) as Difficulty[]
export function typeName(type: string) { return typeLabels[type as RuleType] ?? type }
export function difficultyName(type: string) { return diffLabels[type as Difficulty] ?? type }
export function formatClock(stamp?: string) { return stamp?.slice(0, 16).replace('T', ' ') || '—' }
function parse(source?: string) {
  if (!source) return null
  try { return JSON.parse(source) as unknown } catch { return source }
}
export function blanks(value: string): string[][] {
  const parts = parse(value)
  if (Array.isArray(parts) && parts.length) return parts.map(part => Array.isArray(part) ? part.map(String) : [String(part)])
  return value.split(/[;；]/).map(blank => [blank])
}
export function judgeMeaning(answer: string) {
  if (/^(true|正确|对|是|1)$/i.test(answer.trim())) return '对'
  if (/^(false|错误|错|否|0)$/i.test(answer.trim())) return '错'
  return ''
}

export type QuestionSource = { optionsJson?: string; answerJson?: string; questionType: string }
export function readQuestionFields(source: QuestionSource) {
  const values = parse(source.optionsJson)
  const options = Array.isArray(values) ? values.map(String) : []
  const raw = parse(source.answerJson)
  let answer = Array.isArray(raw) ? (source.questionType === 'FILL' ? JSON.stringify(raw) : raw.join('')) : String(raw ?? '')
  let type = Object.keys(backendTypes).find(k => backendTypes[k as QuestionType] === source.questionType) as QuestionType | undefined
  if (type === 'single' && (!options.length || (options.length === 2 &&
      options.every((o, i) => /^(对|错|正确|错误)$/.test(stripOption(o, i).trim())) &&
      new Set(options.map((o, i) => judgeMeaning(stripOption(o, i)))).size === 2))) {
    const idx = answer.length === 1 ? answer.charCodeAt(0) - 65 : -1
    const semantic = judgeMeaning(answer) || judgeMeaning(stripOption(options[idx] || '', idx))
    if (semantic) { type = 'judge'; answer = semantic }
  }
  if (type === 'judge') answer = judgeMeaning(answer) || answer
  return { type: type ?? 'single', answer, options }
}

export function displayType(q: QuestionSource) {
  return backendTypes[readQuestionFields(q).type]
}

export function displayAnswer(q: QuestionSource) {
  const { answer, type } = readQuestionFields(q)
  if (type === 'fill') return blanks(answer).map((row, i) => '第 ' + (i + 1) + ' 空　' + row.join(' 或 ')).join('\n')
  if (type === 'judge') return answer === '对' ? '正确' : answer === '错' ? '错误' : answer
  return answer
}

export function hasPublishableKnowledge(paper: {
  hasSnapshot?: boolean
  questions: { deleted?: boolean; knowledgeNodeIds?: number[]; validKnowledgeNodeIds?: number[] }[]
}) {
  return !!paper.hasSnapshot && paper.questions?.length > 0 && paper.questions.every(question =>
    !question.deleted && !!question.validKnowledgeNodeIds?.length &&
    question.knowledgeNodeIds?.length === question.validKnowledgeNodeIds.length)
}

export function questionForm(question?: QuestionDto, initial: QuestionType = 'single') {
  const { type, options, answer } = question ? readQuestionFields(question) : { type: initial, options: [], answer: '' }
  return {
    type, stem: question?.stem ?? '', catalogNodeId: question?.catalogNodeId ?? null,
    knowledgeNodeIds: [...(question?.knowledgeNodeIds ?? [])],
    difficulty: (question?.difficulty ?? 'EASY') as Difficulty,
    score: Number(question?.score ?? 5),
    options: options.length >= 2 ? options.map(stripOption) : ['', '', '', ''],
    answerChoices: type === 'single' || type === 'multiple' ? [...(answer.toUpperCase().match(/[A-F]/g) ?? [])] : [],
    fillAnswers: type === 'fill' ? blanks(answer) : [['']],
    judgeAnswer: type === 'judge' ? answer : '',
    shortAnswer: type === 'short' || type === 'coding' ? answer : '',
    analysis: question?.analysis ?? '',
    codingLanguage: question?.codingLanguage || 'python',
    testCases: question?.judgeConfigJson ?? '',
  }
}
export type EditorForm = ReturnType<typeof questionForm>

export function formError(f: EditorForm) {
  if (!stemText(f.stem).trim()) return '请填写题干。'
  if (!(f.score > 0) || f.score > 9999.99) return '请输入 0.01 至 9999.99 的分值。'
  if (f.type === 'single' || f.type === 'multiple') {
    const options = f.options.map((o, i) => stripOption(o.trim(), i).trim())
    if (options.length < 2 || options.some(v => !v)) return '请填写每个选项，或移除空选项。'
    if (new Set(options).size !== options.length) return '选项内容不能重复。'
    const ids = new Set(f.answerChoices)
    if (ids.size !== f.answerChoices.length || [...ids].some(k => !/^[A-F]$/.test(k) || k.charCodeAt(0) - 65 >= options.length)) return '请检查正确选项。'
    if (f.type === 'single' && ids.size !== 1) return '单选题需选择一个正确答案。'
    if (f.type === 'multiple' && ids.size < 2) return '多选题至少选择两个正确答案。'
  }
  if (f.type === 'judge' && !judgeMeaning(f.judgeAnswer)) return '请选择正确或错误。'
  if (f.type === 'fill' && (!f.fillAnswers.length || f.fillAnswers.some(row => !row.length || row.some(s => !s.trim())))) return '请填写每空的所有标准答案。'
  if (['coding', 'short'].includes(f.type) && !f.shortAnswer.trim()) return '请填写参考答案。'
  if (f.type === 'short' && !f.analysis.trim()) return '请填写答案解析或评分要点。'
  if (f.type === 'coding' && f.testCases.trim()) {
    try { JSON.parse(f.testCases) } catch { return '测试用例需要有效的 JSON。' }
  }
  return ''
}
export function questionPayload(f: EditorForm) {
  const choice = f.type === 'single' || f.type === 'multiple'
  const answer = choice ? f.answerChoices.join('') : f.type === 'judge' ? f.judgeAnswer :
    f.type === 'fill' ? JSON.stringify(f.fillAnswers.map(row => row.map(text => text.trim()))) : f.shortAnswer
  return {
    questionType: backendTypes[f.type], difficulty: f.difficulty, score: f.score,
    stem: f.stem, catalogNodeId: f.catalogNodeId ?? null, answer, analysis: f.analysis,
    options: choice ? f.options.map((s, i) => String.fromCharCode(65 + i) + '. ' + stripOption(s.trim(), i)) : [],
    codingLanguage: f.type === 'coding' ? f.codingLanguage : undefined,
    testCases: f.type === 'coding' ? f.testCases : undefined,
  }
}
