export const TASK_STATE_VALUES = ['pending', 'returned', 'overdue', 'submitted', 'completed']

export const TASK_STATE_LABELS = {
  pending: '待提交',
  returned: '已退回',
  overdue: '已逾期',
  submitted: '待批改',
  completed: '已完成'
}

export const normalizeTaskStateFilter = value => {
  const raw = String(value ?? '').trim()
  if (!raw) return ''
  if (['awaitingReview', 'awaiting_review', 'awaiting-review'].includes(raw)) return 'submitted'
  if (raw === 'done' || raw === 'graded') return 'completed'
  return TASK_STATE_VALUES.includes(raw) ? raw : ''
}

const isPastDeadline = (task, now) => {
  if (!task?.deadline) return false
  const text = String(task.deadline).trim()
  let normalized = text.replace(' ', 'T')
  // 后端 LocalDateTime 无时区偏移时按 Asia/Shanghai 解释，避免浏览器/测试环境时区不同导致误判
  if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(:\d{2})?$/.test(normalized)) {
    normalized = `${normalized.length === 16 ? `${normalized}:00` : normalized}+08:00`
  }
  const time = new Date(normalized).getTime()
  return Number.isFinite(time) && time < now
}

// 学生视角任务状态：优先读取 studentStatus/state；缺失的非关闭任务按截止时间推导逾期，与驾驶舱计数同口径
export const studentTaskState = (task, now = Date.now()) => {
  if (!task) return ''
  const raw = String(task.studentStatus ?? task.state ?? '').trim().toLowerCase()
  if (raw === 'closed') return 'closed'
  if (['completed', 'done', 'graded', 'passed'].includes(raw)) return 'completed'
  if (raw === 'submitted' || raw === 'awaitingreview' || raw === 'awaiting_review') return 'submitted'
  if (raw === 'returned') return 'returned'
  if (raw === 'overdue') return 'overdue'
  if (raw === 'pending' || raw === '') {
    if (task.status === 'closed') return 'closed'
    return isPastDeadline(task, now) ? 'overdue' : 'pending'
  }
  return raw
}

export const filterTasksByState = (tasks, stateFilter, now = Date.now()) => {
  const normalized = normalizeTaskStateFilter(stateFilter)
  const list = Array.isArray(tasks) ? tasks : []
  if (!normalized) return list
  return list.filter(task => studentTaskState(task, now) === normalized)
}
