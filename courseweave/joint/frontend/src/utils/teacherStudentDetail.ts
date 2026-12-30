import type { ClassGradeStat, StudentGradeStat, TaskScoreStat } from '../api/teacherGrades'
import type { TeacherStudent } from '../api/teacherStudents'

export type StudentDetailRouteMode = 'record' | 'analysis'

export interface StudentDetailOverviewItem {
  label: string
  value: string
}

export interface StudentDetailPanels {
  courses: string[]
  overview: StudentDetailOverviewItem[]
  reminders: string[]
}

type StudentLike = Pick<TeacherStudent, 'id' | 'studentNo' | 'classId' | 'className' | 'lastLogin'>

const formatScore = (score: number | undefined) => {
  if (score === undefined || !Number.isFinite(score)) return '暂无成绩'
  return `${score} 分`
}

const latestScoreTask = (tasks: TaskScoreStat[] = []) => {
  const scoredTasks = tasks.filter((task) => task.score != null && Number.isFinite(Number(task.score)))
  return scoredTasks.at(-1)
}

const uniqueNonEmpty = (items: Array<string | undefined>) => Array.from(new Set(items.map((item) => item?.trim() || '').filter(Boolean)))

export function findStudentGradeStat(student: StudentLike, stats: StudentGradeStat[]) {
  return stats.find((item) => item.id === student.id && (!student.classId || item.classId === student.classId))
    ?? stats.find((item) => item.studentNo === student.studentNo && !!student.classId && item.classId === student.classId)
}

export function buildStudentDetailPanels(
  student: StudentLike,
  stat: StudentGradeStat | undefined,
  classStats: ClassGradeStat[] = [],
): StudentDetailPanels {
  const pendingTasks = Math.max(0, Number(stat?.totalTasks || 0) - Number(stat?.completedTasks || 0))
  const latestTask = latestScoreTask(stat?.taskScores)
  const recentScore = latestTask ? formatScore(Number(latestTask.score)) : formatScore(stat?.currentScore ?? stat?.averageScore)
  const courses = uniqueNonEmpty(classStats
    .filter((item) => item.id === student.classId)
    .map((item) => item.courseName || item.name))

  const reminders: string[] = []
  if (pendingTasks > 0) {
    reminders.push(`${pendingTasks} 项任务待完成`)
  }
  const lowScoreTask = (stat?.taskScores || []).filter((task) => task.score != null && Number(task.score) < 60).at(-1)
  if (lowScoreTask) {
    reminders.push(`${lowScoreTask.title}成绩低于 60 分`)
  }
  if (stat?.weakPoints?.length) {
    reminders.push(`薄弱知识点：${stat.weakPoints.join('、')}`)
  }
  if (!reminders.length) {
    reminders.push('暂无学习预警')
  }

  return {
    courses,
    overview: [
      { label: '待完成任务', value: `${pendingTasks} 项` },
      { label: '最近任务成绩', value: recentScore },
      { label: '最近学习时间', value: student.lastLogin || '暂无登录记录' },
    ],
    reminders,
  }
}

export function buildTeacherStudentGradeRoute(student: StudentLike, mode: StudentDetailRouteMode) {
  const query: Record<string, string> = {
    tab: mode === 'record' ? 'overview' : 'student',
    studentId: String(student.id),
    className: student.className,
    studentNo: student.studentNo,
  }
  if (student.classId) {
    query.classId = String(student.classId)
  }

  return {
    path: '/teacher/grades',
    query,
  }
}
