const trimmed = value => typeof value === 'string' ? value.trim() : value

export const validateStudentForm = (form, { editing = false } = {}) => {
  const normalized = Object.fromEntries(Object.entries(form).map(([key, value]) => [key, trimmed(value)]))
  const errors = {}
  if (!normalized.username) errors.username = '请填写用户名'
  if (!editing && !normalized.password) errors.password = '请填写密码'
  if (!normalized.name) errors.name = '请填写姓名'
  return { valid: Object.keys(errors).length === 0, errors, normalized }
}
