const teacherTargets = new Set(['teacher', 'keys', 'grading', 'knowledge', 'paper', 'grades', 'assistant'])

export function isTeacherEntry(next: unknown) {
  return typeof next === 'string' && teacherTargets.has(next)
}
