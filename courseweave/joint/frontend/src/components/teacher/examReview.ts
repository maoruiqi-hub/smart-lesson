import type { ExamAdvice, PointResult } from '../../api/grading'
import type { QuestionType } from './questionData'

export interface ExamQuestion {
  id: number
  type: QuestionType
  stem: string
  options: string[]
  referenceAnswer: string
  studentAnswer: string
  analysis: string
  maxScore: number
  score?: number
  comment?: string
  objectiveResult?: 'correct' | 'incorrect'
  gradingSource?: 'system' | 'teacher' | 'ai'
  advice?: ExamAdvice
}

export const isObjectiveQuestion = (type: QuestionType) => type !== 'short' && type !== 'coding'

export function reviewAnswer(type: QuestionType, value: string, empty: string) {
  if (!value.trim()) return empty
  if (type !== 'fill') return value
  let entries: unknown
  try { entries = JSON.parse(value) } catch { return value }
  if (!Array.isArray(entries)) return value
  if (!entries.length) return empty
  return entries.map((blank, index) => {
    const text = Array.isArray(blank) ? blank.join(' 或 ') : String(blank ?? '')
    return '第 ' + (index + 1) + ' 空　' + (text.trim() ? text : empty)
  }).join('\n')
}

export function pointReason(point: PointResult) {
  const details = [point.reason, point.issue].map(text => text?.trim())
    .filter(text => text && text !== '无' && text !== point.name.trim())
  return [...new Set(details)].join(' · ')
}
