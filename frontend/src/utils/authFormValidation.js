const trimText = value => typeof value === 'string' ? value.trim() : value

const normalize = form => Object.fromEntries(
  Object.entries(form).map(([key, value]) => [key, trimText(value)])
)

export const validateLoginForm = form => {
  const normalized = normalize(form)
  const errors = {}
  if (!normalized.username) errors.username = '请输入用户名'
  if (!normalized.password) errors.password = '请输入密码'
  return { valid: Object.keys(errors).length === 0, errors, normalized }
}
export const validateRegistrationForm = (form, role = 'student') => {
  const normalized = normalize(form)
  const errors = {}
  if (!normalized.username) errors.username = '请输入用户名'
  if (!normalized.password) errors.password = '请输入密码'
  if (!normalized.name) errors.name = '请输入姓名'

  const idField = role === 'teacher' ? 'teacherNo' : 'studentNo'
  if (normalized[idField] && !/^\d+$/.test(normalized[idField])) {
    errors[idField] = role === 'teacher' ? '教职工码必须为数字' : '学号必须为数字'
  }
  if (normalized.phone && !/^[0-9+\- ]{6,20}$/.test(normalized.phone)) {
    errors.phone = '请输入 6–20 位有效联系电话'
  }
  return { valid: Object.keys(errors).length === 0, errors, normalized }
}
