import { expect, it } from 'vitest'
import { taskTitle } from '../src/utils/taskTitle'
import { axisTitle } from '../src/components/grades/gradeCharts'

it('keeps distinguishing task variants legible in lists and charts', () => {
  for (const format of ['DOCX', 'PDF']) {
    const title = taskTitle('Python 数据清洗实验 · ' + format)
    expect(title).toBe(`Python 数据清洗实验（${format}）`)
    expect(axisTitle(title, true)).toContain(format)
  }
  expect(taskTitle('函数与返回值 · 随堂练习')).toBe('函数与返回值（随堂练习）')
})

it('omits the legacy video suffix without dropping the actual topic', () => {
  expect(taskTitle('函数定义与返回值 · 视频学习')).toBe('函数定义与返回值')
  expect(taskTitle('Python · 入门 · 视频学习')).toBe('Python（入门）')
  expect(taskTitle('视频学习')).toBe('视频学习')
  expect(taskTitle('图灵与冯·诺依曼')).toBe('图灵与冯·诺依曼')
  expect(taskTitle(null)).toBe('')
})
