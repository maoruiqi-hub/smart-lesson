import { computed, reactive } from 'vue'
import { getCourse, type CourseInfo } from '../api/courses'
import { getClasses, type TeachingClass } from '../api/classes'

export const teaching = reactive({
  course: null as CourseInfo | null, classes: [] as TeachingClass[],
  classId: null as number | null, semester: '',
})
export const semesters = computed(() => [...new Set(teaching.classes.map(c => c.semester))].sort().reverse())
export const semesterClasses = computed(() => teaching.classes.filter(c => !teaching.semester || c.semester === teaching.semester))
export const scopedClasses = computed(() => semesterClasses.value.filter(c => !teaching.classId || c.id === teaching.classId))
const storageKey = (id: number) => 'teaching-scope-' + id

export async function refreshTeaching(userId?: number) {
  const [course, classes] = await Promise.all([getCourse(), getClasses({page:1,pageSize:500})])
  const records = classes.data.records
  for (let page=2; records.length < classes.data.total; page++) {
    const next = (await getClasses({page,pageSize:500})).data.records
    if (!next.length) break
    records.push(...next)
  }
  teaching.classes = records
  teaching.course = course.data
  if (userId) {
    const [semester, id] = (sessionStorage.getItem(storageKey(userId)) || '').split('|')
    teaching.semester = semester && semesters.value.includes(semester) ? semester : ''
    const saved = semesterClasses.value.find(c => c.id === Number(id))
    // A deliberate "all classes" choice is distinct from an empty or obsolete selection.
    const allSelected = id === '0' && semester === teaching.semester
    const preferred = semesterClasses.value
      .filter(c => c.status === 'OPEN')
      .sort((a, b) => b.semester.localeCompare(a.semester) || a.id - b.id)[0]
    const selected = saved ?? (allSelected ? undefined : preferred)
    teaching.classId = selected?.id ?? null
    if (!saved && selected) teaching.semester = selected.semester
  }
  if (!scopedClasses.value.length) teaching.classId = null
  if (!semesterClasses.value.length) teaching.semester = ''
}

export function selectScope(userId: number, semester: string, classId: number | null) {
  teaching.semester = semester
  teaching.classId = classId
  sessionStorage.setItem(storageKey(userId),semester+'|'+(classId ?? 0))
}
