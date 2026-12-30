import type { QuestionDto } from '../../api/questions'
import type { PaperQuestionDto } from '../../api/papers'
import type { PaperRules, RuleType } from '../../api/paperRules'
import { backendTypes, difficulties, readQuestionFields, typeKeys, typeName } from './questionData'

export type PaperRow = Pick<QuestionDto,'id'|'stem'|'questionType'|'difficulty'|'optionsJson'|'answerJson'|'analysis'|'score'
  |'knowledgeNodeIds'|'validKnowledgeNodeIds'|'catalogNodeId'|'knowledgeNodeNames'>
  & { updatedAt?: string; questionScore: number; status?: string; deleted?: boolean }

export function paperRow(question: QuestionDto | PaperQuestionDto, points: number = question.score): PaperRow {
  return { ...question, questionType: backendTypes[readQuestionFields(question).type], questionScore: Number(points) }
}
export function sumScore(rows: { questionScore: number }[]) {
  return rows.reduce((sum, row) => sum + Math.round(Number(row.questionScore || 0) * 100), 0) / 100
}
export function entries(rows: PaperRow[]) {
  return rows.map(({ id, questionScore, updatedAt }, i) => ({ id, questionScore, updatedAt, sortOrder: i + 1 }))
}
export function groups(rows: PaperRow[]) {
  // Never reorder a teacher's sequence when presenting the preview.
  const result: { type: string; start: number; rows: PaperRow[] }[] = []
  rows.forEach((q, i) => {
    const group = result.at(-1)
    if (!group || group.type !== q.questionType) result.push({type:q.questionType, start:i, rows:[q]})
    else group.rows.push(q)
  })
  return result
}
export function paperStats(rows: PaperRow[]) {
  return {
    total: sumScore(rows),
    nodes: new Set(rows.flatMap(r => r.knowledgeNodeIds ?? [])).size,
    chapters: new Set(rows.map(r => r.catalogNodeId).filter(Boolean)).size,
    difficulty: difficulties.map(name => rows.filter(row => row.difficulty === name).length),
    types: typeKeys.map(type => {
      const items = rows.filter(r => r.questionType === type)
      return { type, label: typeName(type), count: items.length, score: sumScore(items) }
    }).filter(t => t.count > 0),
  }
}

export function validateRows(rows: PaperRow[]) {
  if (!rows.length) return '请至少加入一道题。'
  if (rows.length > 500) return '一张试卷至多包含 500 道题。'
  if (rows.some(q => q.deleted || (q.status && q.status !== 'PUBLISHED') || q.validKnowledgeNodeIds?.length === 0)) return '试卷含不可用的题目，请换题。'
  if (rows.some(q => !Number.isSafeInteger(q.id) || q.id < 1)) return '存在未入库的题目，请重新选择。'
  if (new Set(rows.map(q => q.id)).size !== rows.length) return '试卷中含重复题目。'
  if (rows.some(q => !(q.questionScore > 0) || !Number.isFinite(q.questionScore))) return '请为每题设置有效分值。'
  if (sumScore(rows) > 9999.99) return '试卷总分不能超过 9999.99 分。'
  return ''
}

export function defaultRules(): PaperRules {
  return {
    action: 'CHECK', source: 'ALL', totalScore: 100,
    types: {
      SINGLE: {count:8,score:4}, MULTIPLE: {count:4,score:5}, JUDGE: {count:4,score:2},
      FILL: {count:2,score:5}, SHORT: {count:2,score:15},
    },
    difficultyRatios: { EASY:30, MEDIUM:50, HARD:20 }, knowledgeNodeIds: [], catalogNodeIds: [],
    requiredNodeIds: [], lockedQuestionIds: [], excludedPaperIds: [], excludedQuestionIds: [],
    balance: true, preferLessUsed: true,
  }
}
// Older rule payloads may omit types that have zero quota.
export function restoreRules(source: string) {
  const original = JSON.parse(source) as PaperRules
  const defaults = defaultRules()
  for (const item of Object.values(defaults.types)) item.count = 0
  return { ...defaults, ...original, types: { ...defaults.types, ...original.types } }
}
export const autoTypes = typeKeys.filter(type => type !== 'CODING') as RuleType[]
export function ruleStats(rule: PaperRules) {
  const parts = Object.values(rule.types)
  const count = parts.reduce((sum, item) => sum + Number(item.count || 0), 0)
  const total = parts.reduce((sum, item) => sum + Number(item.count || 0) * Math.round((item.score || 0) * 100), 0) / 100
  const ratio = difficulties.reduce((sum,key) => sum + Number(rule.difficultyRatios[key] || 0), 0)
  const errors: string[] = []
  if (count === 0) errors.push('请设置至少一道题。')
  if (parts.some(item => !Number.isInteger(item.count) || item.count < 0 || (item.count && !(item.score > 0)))) errors.push('检查每个题型的数量和分值。')
  if (total !== rule.totalScore) errors.push('题型分值合计 ' + total + ' 分，与目标 ' + (rule.totalScore || 0) + ' 分不一致。')
  if (ratio !== 100 || difficulties.some(key => !Number.isInteger(rule.difficultyRatios[key]) || rule.difficultyRatios[key] < 0)) errors.push('难度比例需为非负整数，合计 100%。')
  return { count, total, ratio, errors }
}

export function mapSelection(items: { id: number; questionScore: number }[], source: Map<number, QuestionDto>) {
  const result = items.map(item => {
    const question = source.get(item.id)
    if (!question) throw new Error('题库内容已变化，请刷新后重新组卷。')
    return paperRow(question, item.questionScore)
  })
  const issue = validateRows(result)
  if (issue) throw new Error(issue)
  return result
}
