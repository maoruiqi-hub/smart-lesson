import { describe, expect, it } from 'vitest'
import { normalizeTaskForm, validateTaskForm } from '../taskFormValidation'

describe('任务表单统一校验', () => {
  it('拒绝空白字段、0 分和越界提交次数', () => {
    const result = validateTaskForm({
      taskName: ' ', taskType: ' ', description: ' ', submitMethod: ' ', score: 0, maxAttempts: 0
    }, { requireTaskName: true })

    expect(result.valid).toBe(false)
    expect(result.errors).toMatchObject({
      taskName: expect.any(String), taskType: expect.any(String), description: expect.any(String),
      submitMethod: expect.any(String), score: expect.any(String), maxAttempts: expect.any(String)
    })
  })

  it('测验任务自动统一提交方式并修剪文本', () => {
    const result = validateTaskForm({
      taskType: ' 在线测验 ', description: ' 章节测验 ', submitMethod: '', score: 10
    })

    expect(result.valid).toBe(true)
    expect(result.normalized).toMatchObject({
      taskType: '在线测验', taskName: '章节测验', description: '章节测验', submitMethod: '在线答题'
    })
  })

  it('两种入口共享相同的分值边界', () => {
    for (const score of [-1, 0, 101, null]) {
      expect(validateTaskForm({ taskName: '任务', taskType: '作业', description: '说明', submitMethod: '在线', score }, { requireTaskName: true }).valid).toBe(false)
      expect(validateTaskForm({ taskType: '作业', description: '说明', submitMethod: '在线', score }).valid).toBe(false)
    }
  })

  it('归一化后不改变有效业务值', () => {
    expect(normalizeTaskForm({ taskName: ' A ', taskType: '作业', description: ' D ', submitMethod: ' 上传 ', score: '20', maxAttempts: '2' }, { requireTaskName: true }))
      .toMatchObject({ taskName: 'A', description: 'D', submitMethod: '上传', score: 20, maxAttempts: 2 })
  })
})
