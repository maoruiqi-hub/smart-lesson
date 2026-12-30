import { describe, expect, it } from 'vitest'

import {
  buildStudentDetailPanels,
  buildTeacherStudentGradeRoute,
} from '../src/utils/teacherStudentDetail'

describe('teacher student detail helpers', () => {
  const student = {
    id: 7,
    name: '王小明',
    studentNo: '20245727',
    classId: 12,
    className: 'python班级一班',
    lastLogin: '2026-07-03 18:54',
  }

  it('uses teacher grade stats for learning overview and reminders', () => {
    const panels = buildStudentDetailPanels(student, {
      id: 7,
      name: '王小明',
      studentNo: '20245727',
      className: 'python班级一班',
      averageScore: 71.5,
      completionRate: 50,
      completedTasks: 1,
      totalTasks: 3,
      risk: 'watch',
      taskScores: [
        { title: '第 1 章测验', type: '测验', score: 86, rawScore: 86, totalScore: 100, average: 80, status: '已评分' },
        { title: '第 3 章测验', type: '测验', score: 58, rawScore: 58, totalScore: 100, average: 76, status: '已评分' },
      ],
      weakPoints: ['循环结构'],
    }, [
      { id: 12, name: 'python班级一班', courseName: 'Python编程与数据分析基础', studentCount: 20, taskCount: 3, averageScore: 80, completionRate: 90, passRate: 85 },
    ])

    expect(panels.courses).toEqual(['Python编程与数据分析基础'])
    expect(panels.overview).toEqual([
      { label: '待完成任务', value: '2 项' },
      { label: '最近任务成绩', value: '58 分' },
      { label: '最近学习时间', value: '2026-07-03 18:54' },
    ])
    expect(panels.reminders).toEqual([
      '2 项任务待完成',
      '第 3 章测验成绩低于 60 分',
      '薄弱知识点：循环结构',
    ])
  })

  it('builds route query for grade analysis entry buttons', () => {
    expect(buildTeacherStudentGradeRoute(student, 'analysis')).toEqual({
      path: '/teacher/grades',
      query: {
        tab: 'student',
        studentId: '7',
        classId: '12',
        className: 'python班级一班',
        studentNo: '20245727',
      },
    })

    expect(buildTeacherStudentGradeRoute(student, 'record')).toEqual({
      path: '/teacher/grades',
      query: {
        tab: 'overview',
        studentId: '7',
        classId: '12',
        className: 'python班级一班',
        studentNo: '20245727',
      },
    })
  })
})
