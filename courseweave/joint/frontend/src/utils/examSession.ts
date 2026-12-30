import type { ExamPrompt, StudentAnswer } from '../api/examSessions'

export function publicationId() {
  return crypto.getRandomValues(new Uint32Array(4)).join('-')
}

export function examError(error: unknown, fallback: string) {
  const reason = error as { response?: { data?: { message?: string } }; message?: string } | undefined
  return reason?.response?.data?.message || reason?.message || fallback
}

export function blankValues(answer: string, count: number): string[] {
  let values: unknown[] = [answer]
  try {
    const parsed = JSON.parse(answer)
    if (Array.isArray(parsed)) values = parsed
  } catch { /* Old single blanks may be stored directly. */ }
  return Array.from({ length: count || 1 }, (_, i) => String(values[i] ?? ''))
}

export function answered(q: Pick<ExamPrompt,'questionType'|'blankCount'>, answer: string) {
  return q.questionType === 'FILL'
    ? blankValues(answer, q.blankCount).every(value => Boolean(value.trim()))
    : Boolean(answer.trim())
}

export function clockText(seconds: number) {
  const t = Math.max(0, Math.ceil(seconds))
  return [Math.floor(t/3600), Math.floor(t/60)%60, t%60].map(i => String(i).padStart(2, '0')).join(':')
}

export function restoreAnswers(ids: number[], saved: StudentAnswer[]) {
  const rows = new Map(saved.map(row => [row.questionId, row]))
  return Object.fromEntries(ids.map(questionId => {
    const row = rows.get(questionId)
    return [questionId, { questionId, answer: row?.answer ?? '', marked: Boolean(row?.marked) }]
  })) as Record<number, StudentAnswer>
}
