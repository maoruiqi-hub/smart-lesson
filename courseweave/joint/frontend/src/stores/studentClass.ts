import { computed, reactive } from 'vue'
import { getStudentClasses, type TeachingClass } from '../api/classes'
import { useUserStore } from './user'
import { studentClassKey as key } from './authStorage'

export const studentScope = reactive({
  classes: [] as TeachingClass[],
  classId: undefined as number | undefined,
  ready: false,
  failed: false,
})

export const currentClass = computed(() => studentScope.classes.find(c => c.id === studentScope.classId))
let generation = 0

export function resetStudentClass() {
  ++generation
  sessionStorage.removeItem(key)
  Object.assign(studentScope, { classes: [], classId: undefined, ready: false, failed: false })
}

export function selectStudentClass(classId: number) {
  const userId = useUserStore().state.user?.id
  if (!userId || !studentScope.classes.some(c => c.id === classId)) return
  studentScope.classId = classId
  sessionStorage.setItem(key, JSON.stringify({ userId, classId }))
}

export async function refreshStudentClasses(preferred?: number) {
  const user = useUserStore().state
  const userId = user.user?.id
  if (!userId) return resetStudentClass()
  const ticket = ++generation
  try {
    const { data } = await getStudentClasses()
    if (generation !== ticket || user.user?.id !== userId) return
    const classes = data.filter(c => c.status === 'OPEN')
    studentScope.classes = classes
    // A manual switch during this request should take precedence over stale state.
    let previous: { userId?: number; classId?: number } = {}
    try { previous = JSON.parse(sessionStorage.getItem(key) || '{}') || {} } catch { sessionStorage.removeItem(key) }
    const selected = preferred || (previous.userId === userId ? previous.classId : undefined)
    if (classes.length === 1) selectStudentClass(classes[0]!.id)
    else if (selected && classes.some(c => c.id === selected)) selectStudentClass(selected)
    else {
      sessionStorage.removeItem(key)
      studentScope.classId = undefined
    }
    studentScope.failed = false
  } catch {
    if (ticket !== generation) return
    studentScope.failed = true
  } finally {
    if (ticket === generation) studentScope.ready = true
  }
}
