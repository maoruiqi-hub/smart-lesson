import { describe, expect, it } from 'vitest'
import { featuresFor, isFeedback, trainBandit, type Feedback } from '../src/components/teacher/workbench/bandit'
import { predictHabits } from '../src/components/teacher/workbench/habits'
import { rankActions, type Context } from '../src/components/teacher/workbench/recommendations'

const now = new Date(2026, 0, 19, 9).getTime()
const day = 86_400_000
const habit = predictHabits([], now).qa
const features = featuresFor(now, .64, false, habit)
const event: Feedback = { id:'qa', kind:'adopt', at:now, features }
const ctx: Context = {
  now, visits:[], openQuestions:1,
  tasks:[{id:51, title:'练习', status:'待批改', className:'一班', semester:'春', submitted:1, deadline:'01-20 10:00', rate:50}],
}

describe('本机推荐的 LinUCB 在线反馈', () => {
  it('单次更新的均值和置信上界与正则化最小二乘解析解一致', () => {
    const norm2 = features.reduce((n, x) => n + x*x, 0)
    const estimate = trainBandit([event], now)
    const result = estimate('qa', features)
    expect(result.mean).toBeCloseTo(norm2 / (1+norm2))
    expect(result.bonus).toBeCloseTo(.1 * Math.sqrt(norm2/(1+norm2)))
    expect(estimate('tasks', features).mean).toBe(0)
    expect(estimate('tasks', features).bonus).toBeGreaterThan(result.bonus)
  })

  it('学习不同时间的相反选择，近期采纳权重更高', () => {
    const morning = featuresFor(now, .64, false, habit)
    const evening = featuresFor(now-12*3_600_000, .64, false, habit)
    const fit = trainBandit([event, { ...event, at:now-12*3_600_000, kind:'today', features:evening }], now)
    expect(fit('qa', morning).mean).toBeGreaterThan(0)
    expect(fit('qa', evening).mean).toBeLessThan(0)
    const aged = trainBandit([{ ...event, at:now-14*day }], now)
    expect(aged('qa', features).mean).toBeLessThan(trainBandit([event], now)('qa', features).mean)
  })

  it('反馈影响实际排名，暂缓有强弱，清空后还原业务排序', () => {
    const predict = (kind: Feedback['kind']) => trainBandit([{ ...event, kind }], now)('qa', features)
    expect(predict('today').adjustment).toBeLessThan(predict('later').adjustment)
    expect(predict('later').adjustment).toBeLessThan(0)
    const baseline = rankActions(ctx)
    expect(baseline[0]?.id).toBe('tasks')
    expect(rankActions({ ...ctx, feedback:[event] })[0]).toMatchObject({
      id:'qa', reason:expect.stringContaining('采纳'),
    })
    expect(rankActions({ ...ctx, feedback:[] })).toEqual(baseline)
    expect(rankActions({ now, visits:[], feedback:[event] })).toEqual([])
  })

  it('临近上课优先，重复采纳和大量点击不会淹没教学日程', () => {
    const results = rankActions({
      ...ctx, room:{ id:1, className:'一班' },
      visits:Array.from({ length:25 }, (_, i) => ({ id:'qa', at:now-i*day })),
      feedback:Array.from({ length:25 }, (_, i) => ({ ...event, at:now-i*day })),
      lessons:[{ key:'k', lesson:{classId:1, title:'基础', note:'', start:'2026-01-19T09:10', end:'2026-01-19T10:20'} }],
    })
    expect(results[0]).toMatchObject({ id:'prep', urgent:true })
    expect(results[1]?.score).toBeGreaterThan(results[0]!.score)
  })

  it('空历史、过期、未来和畸形数据均不触发学习或探索', () => {
    const malformed = [[], [NaN,...features.slice(1)], features.map(() => 2)]
    for (const vector of malformed) expect(isFeedback({ ...event, features:vector })).toBe(false)
    const fit = trainBandit([{ ...event, at:now+1 }, { ...event, at:now-61*day }, { ...event, features:[] }], now)
    expect(fit('qa', features)).toEqual({ mean:0, bonus:0, adjustment:0 })
  })
})
