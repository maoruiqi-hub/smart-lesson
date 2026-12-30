import { describe, expect, it, vi } from 'vitest'
import { getTeacherClassAnalysis, getTeacherCourseGradeSettings, saveTeacherCourseGradeSettings, exportTeacherGradeReport } from '../src/api/teacherGrades'
import { getStudentTasks, getStudentReport, getStudentReminders } from '../src/api/student'
import { getGrades, exportStudentGradeReport } from '../src/api/grades'

const request = vi.hoisted(() => ({get:vi.fn(),put:vi.fn()}))
vi.mock('../src/api/request', () => ({ default: request }))

describe('教学班数据范围', () => {
  it('保存时只允许单个教学班，汇总时传入授权班级集合', () => {
    const payload = {weights:[{label:'作业',value:100}]}
    saveTeacherCourseGradeSettings(25, payload)
    expect(request.put).toHaveBeenCalledWith('/api/teacher/grades/course-settings',payload,{params:{classId:25}})
    getTeacherCourseGradeSettings(26)
    expect(request.get).toHaveBeenLastCalledWith('/api/teacher/grades/course-settings',{params:{classId:26}})
    getTeacherClassAnalysis([25,26])
    expect(request.get).toHaveBeenLastCalledWith('/api/teacher/grades/class-analysis',{params:{classIds:'25,26'}})
    exportTeacherGradeReport({semester:'秋季',classId:26})
    expect(request.get).toHaveBeenLastCalledWith('/api/teacher/grades/export',{params:{semester:'秋季',classId:26},responseType:'blob'})
  })

  it.each([25,26])('成绩、导出、报告、任务和提醒使用同一教学班 %i', (classId) => {
    const params = {studentId:88,classId}
    getGrades(params)
    exportStudentGradeReport(params)
    expect(request.get).toHaveBeenCalledWith('/api/grades',{params})
    expect(request.get).toHaveBeenCalledWith('/api/grades/export',{params,responseType:'blob'})
    getStudentTasks(classId)
    getStudentReport(classId)
    getStudentReminders(classId)
    for (const route of ['tasks','report','reminders']) {
      expect(request.get).toHaveBeenCalledWith('/api/student/'+route,{params:{classId}})
    }
  })
})
