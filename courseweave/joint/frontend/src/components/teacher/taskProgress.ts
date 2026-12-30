export type TaskStatus = 'draft' | 'published' | 'ending' | 'grading' | 'reviewed' | 'ended'

interface Progress {
  type: string
  completed: number
  total: number
  pendingReview: number
  statsUnavailable?: boolean
}

// 未提交的学生单独计入缺交处理，不作为待批改的答卷。
export function taskStatus(status: string, startAt?: string | null, deadlineAt?: string | null, progress?: Progress): TaskStatus {
  if (status === 'GRADED') return 'ended'
  if (status === 'READY_TO_PUBLISH') return 'reviewed'
  const now = Date.now()
  if (status === 'DRAFT' || (startAt && Date.parse(startAt.replace(' ', 'T')) > now)) return 'draft'
  const closed = !!deadlineAt && Date.parse(deadlineAt.replace(' ', 'T')) < now
  if (progress && !progress.statsUnavailable && ['homework','exam'].includes(progress.type)) {
    if (progress.pendingReview > 0 && (closed || progress.type === 'exam')) return 'grading'
    if (!progress.pendingReview && (closed || (progress.total > 0 && progress.completed >= progress.total))) return 'reviewed'
  }
  if (closed) return 'grading'
  return deadlineAt && Date.parse(deadlineAt.replace(' ', 'T')) - now <= 86400000 ? 'ending' : 'published'
}
