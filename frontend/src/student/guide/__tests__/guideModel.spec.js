import { describe, it, expect } from 'vitest'
import {
  masteryState,
  normalizeTrend,
  buildTrendSeries,
  buildTaskCountsView,
  sortUrgentTasks,
  recentChangeText,
  sourceLabel,
  modelStatusText,
  normalizeFocus,
  formatSourceStatus,
  gradesSummary,
  buildRecentLossPoint,
  describeEvidence
} from '../model'

describe('guide model', () => {
  it('null 掌握度是未评估而不是 0', () => {
    expect(masteryState(null)).toBe('unknown')
    expect(masteryState(undefined)).toBe('unknown')
    expect(masteryState(0)).toBe('weak')
    expect(masteryState(60)).toBe('learning')
    expect(masteryState(85)).toBe('mastered')
  })

  it('成绩趋势只计算有效百分比，单点不伪造趋势', () => {
    const single = buildTrendSeries([{ taskNo: '501', score: 16, maxScore: 20 }])
    expect(single.points[0].scorePct).toBe(80)
    expect(single.hasLine).toBe(false)
    expect(single.delta).toBeNull()

    const missingMax = normalizeTrend([{ taskNo: '1', score: 10 }, { taskNo: '2', score: 8, maxScore: 0 }])
    expect(missingMax[0].scorePct).toBeNull()
    expect(missingMax[1].scorePct).toBeNull()

    const pending = buildTrendSeries([{ taskNo: '3', score: null, maxScore: 20, scorePct: null }])
    expect(pending.points[0].scorePct).toBeNull()
    expect(pending.validCount).toBe(0)
  })

  it('两次成绩生成趋势和差值', () => {
    const series = buildTrendSeries([
      { taskNo: '501', score: 16, maxScore: 20 },
      { taskNo: '502', score: 8, maxScore: 20, scorePct: 40 }
    ])
    expect(series.points.map(p => p.scorePct)).toEqual([80, 40])
    expect(series.hasLine).toBe(true)
    expect(series.delta).toBe(-40)
  })

  it('任务计数四类与最近到期排序', () => {
    expect(buildTaskCountsView({ total: 3, done: 2, pending: 1, awaitingReview: 0, returned: 0, overdue: 0 }).subtitle)
      .toContain('已完成 2/3')
    const sorted = sortUrgentTasks([
      { taskNo: '2', deadline: '2026-12-20T20:00:00+08:00' },
      { taskNo: '1', deadline: '2026-12-19T20:00:00+08:00' },
      { taskNo: '3' }
    ])
    expect(sorted.map(t => t.taskNo)).toEqual(['1', '2', '3'])
  })

  it('掌握变化文案前后相同也如实显示', () => {
    expect(recentChangeText({ correctCount: 2, total: 3, masteryBefore: 55, masteryAfter: 58 }))
      .toBe('新答了三题，正确两题，掌握度从 55 变为 58')
    expect(recentChangeText({ correctCount: 2, total: 3, masteryBefore: 55, masteryAfter: 55 }))
      .toContain('保持 55（本次无变化）')
    expect(recentChangeText({ masteryBefore: null, masteryAfter: null })).toContain('暂未更新')
  })

  it('只有 llm 来源可标记为 AI 分析', () => {
    expect(sourceLabel('llm')).toBe('AI 分析')
    expect(sourceLabel('rule')).toBe('规则建议')
    expect(sourceLabel('rule', 'pending')).toContain('AI 生成中')
    expect(sourceLabel('fallback')).toContain('非 AI')
    expect(modelStatusText('mock', 'rule')).toContain('未使用 AI')
    expect(modelStatusText('failed', 'fallback')).toContain('根据学习记录给出建议')
  })

  it('normalizeTrend 归一化 kpIds', () => {
    const withKpIds = normalizeTrend([{ taskNo: '501', score: 16, maxScore: 20, kpIds: [102, '103'] }])
    expect(withKpIds[0].kpIds).toEqual(['102', '103'])
    const withoutKpIds = normalizeTrend([{ taskNo: '501', score: 16, maxScore: 20 }])
    expect(withoutKpIds[0].kpIds).toEqual([])
  })

  it('最近失分点选择', () => {
    const point = buildRecentLossPoint([
      { taskNo: '501', taskName: '索引练习', score: 16, maxScore: 20, scorePct: 80, gradedAt: '2026-12-17T10:00:00+08:00' },
      { taskNo: '502', taskName: '切片测验', score: 8, maxScore: 20, scorePct: 40, gradedAt: '2026-12-18T10:00:00+08:00', kpIds: [102] }
    ])
    expect(point.taskNo).toBe('502')
    expect(point.taskName).toBe('切片测验')
    expect(point.kpIds).toEqual(['102'])
    expect(point.scorePct).toBe(40)

    const tie = buildRecentLossPoint([
      { taskNo: '1', scorePct: 80, gradedAt: '2026-12-18T10:00:00+08:00' },
      { taskNo: '2', scorePct: 50, gradedAt: '2026-12-18T10:00:00+08:00' }
    ])
    expect(tie.taskNo).toBe('2')

    const noTime = buildRecentLossPoint([
      { taskNo: '1', scorePct: 80, gradedAt: '' },
      { taskNo: '2', scorePct: 50, gradedAt: '' }
    ])
    expect(noTime.taskNo).toBe('2')

    expect(buildRecentLossPoint([{ taskNo: '1', score: null, maxScore: 20, scorePct: null }])).toBeNull()
    expect(buildRecentLossPoint([])).toBeNull()
  })

  it('evidence 可读描述', () => {
    const focus = {
      kpName: '列表切片',
      steps: [{ type: 'resource', id: '701', title: '切片右边界', taskNo: '503' }]
    }
    expect(describeEvidence('', {})).toBe('')
    expect(describeEvidence(null, {})).toBe('')
    expect(describeEvidence('grade:kp:102', { focus })).toContain('列表切片')
    expect(describeEvidence('grade:kp:102', { focus })).toContain('成绩评估')
    expect(describeEvidence('grade:kp:102', { focus })).not.toContain('掌握度')
    expect(describeEvidence('grade:82', {
      focus,
      trend: [{ submissionId: 82, taskName: '切片测验', score: 8, maxScore: 20, scorePct: 40 }]
    })).toBe('成绩 · 切片测验（8/20，得分率 40%）')
    expect(describeEvidence('grade:82', {
      focus,
      trend: [{ submissionId: 82, taskName: '切片测验', score: 8, maxScore: null, scorePct: 40 }]
    })).toBe('成绩 · 切片测验（得分率 40%）')
    expect(describeEvidence('grade:999', { focus, trend: [] })).toContain('成绩记录')
    expect(describeEvidence('grade:999', { focus, trend: [] })).toContain('999')
    expect(describeEvidence('task:503', { focus, urgentTasks: [{ taskNo: '503', taskName: '切片变式' }] }))
      .toBe('待交任务 · 切片变式')
    expect(describeEvidence('task:503', { focus })).toBe('任务 · 切片右边界')
    expect(describeEvidence('task:777', { focus })).toBe('关联任务 777')
    expect(describeEvidence('video:701:120', { focus })).toBe('切片右边界 · 120 秒处')
    expect(describeEvidence('video:999', { focus })).toBe('学习视频')
    expect(describeEvidence('mastery:102', { focus })).toContain('列表切片')
    expect(describeEvidence('mastery:102', { focus })).toContain('掌握度')
    expect(describeEvidence('resource:701', { focus })).toBe('学习资源 · 切片右边界')
    expect(describeEvidence('doc:701', { focus })).toBe('学习资源 · 切片右边界')
    expect(describeEvidence('upload:701', { focus })).toBe('学习资源 · 切片右边界')
    expect(describeEvidence('resource:999', { focus })).toBe('学习资源')
    expect(describeEvidence('unknown:1', { focus })).toBe('学习依据')
  })

  it('focus 归一化与来源状态、成绩摘要', () => {
    const focus = normalizeFocus({
      recId: 'r1', kpId: 102, source: 'rule', modelStatus: 'mock', priority: 57.5,
      steps: [{ stepId: 's0', type: 'resource', id: 701, startSec: 120, endSec: 150 }],
      alternative: { actionId: 'alt', type: 'task', id: '503', taskNo: '503' }
    })
    expect(focus.kpId).toBe('102')
    expect(focus.steps[0].id).toBe('701')
    expect(focus.sourceLabel).toBe('规则建议')

    const sources = formatSourceStatus([
      { source: 'external', status: 'stale', updatedAt: '2026-12-18T12:00:00+08:00' },
      { source: 'model', status: 'mock' }
    ])
    expect(sources[0].statusText).toContain('上次成功')
    expect(sources[1].statusText).toContain('非 AI')

    const summary = gradesSummary({
      results: [{ taskNo: 501, score: 16, maxScore: 20, scorePct: 80, feedback: '' }],
      pending: [{ taskNo: 503, status: 'submitted' }],
      kpScores: []
    })
    expect(summary.results[0].scoreText).toBe('16/20')
    expect(summary.results[0].feedbackText).toBe('暂无评语')
    expect(summary.pending[0].taskNo).toBe('503')
  })
})
