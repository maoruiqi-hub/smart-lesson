const QUIZ_TYPES = new Set(['quiz', '在线测验', '课堂测验'])

const trimmed = value => typeof value === 'string' ? value.trim() : value

export const normalizeTaskForm = (form, { requireTaskName = false } = {}) => {
  const taskType = trimmed(form.taskType)
  const description = trimmed(form.description)
  const quiz = QUIZ_TYPES.has(taskType)
  return {
    ...form,
    taskName: requireTaskName ? trimmed(form.taskName) : (trimmed(form.taskName) || description),
    taskType,
    description,
    deadline: trimmed(form.deadline) || '',
    submitMethod: quiz ? '在线答题' : trimmed(form.submitMethod),
    score: Number(form.score),
    maxAttempts: form.maxAttempts == null ? 1 : Number(form.maxAttempts)
  }
}

export const validateTaskForm = (form, options = {}) => {
  const normalized = normalizeTaskForm(form, options)
  const errors = {}
  if (options.requireTaskName && !normalized.taskName) errors.taskName = '请填写任务名称'
  if (!normalized.taskType) errors.taskType = '请选择任务类型'
  if (!normalized.description) errors.description = '请填写任务说明'
  if (!normalized.submitMethod) errors.submitMethod = '请填写提交方式'
  if (!Number.isFinite(normalized.score) || normalized.score < 1 || normalized.score > 100) {
    errors.score = '分值必须为 1–100'
  }
  if (!Number.isInteger(normalized.maxAttempts) || normalized.maxAttempts < 1) {
    errors.maxAttempts = '最大提交次数必须为正整数'
  }
  return { valid: Object.keys(errors).length === 0, errors, normalized }
}
