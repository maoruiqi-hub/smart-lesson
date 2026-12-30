import { describe, expect, it } from 'vitest'
import type { MasteryMetric } from '../src/api/mastery'
import type { RecentTask } from '../src/api/teacherDashboard'
import type { Row } from '../src/api/teaching'
import type { Visit } from '../src/components/teacher/workbench/habits'
import { rankActions, type Context } from '../src/components/teacher/workbench/recommendations'

const minute = 60_000
const day = 1440 * minute
const now = new Date(2026, 0, 19, 10).getTime()
const room = { id:11, className:'一班' }
const base: Context = { now, room, visits:[] }
const slot: Row = {
  key:'loop', lesson:{ classId:room.id, title:'循环', nodeId:7, note:'',
    start:'2026-01-19T10:00', end:'2026-01-19T11:00' },
}
function task(id:number, status:string): RecentTask {
  return { id, status, title:'练习'+id, className:room.className, semester:'春', deadline:'01-10 11:00',
    total:2, submitted:2, rate:100 }
}

describe('工作台推荐排序', () => {
  it('冷启动仅使用实际待办，优先进入待批改任务，不重复推荐同一模块', () => {
    expect(rankActions(base)).toEqual([])
    const results = rankActions({ ...base, openQuestions:1,
      tasks:[task(1,'待发布'), task(2,'待批改'), task(3,'待批改')] })
    expect(results.map(r => r.id)).toEqual(['tasks','qa'])
    expect(results[0]).toMatchObject({ submission:2, reason:expect.stringContaining('2 项待批改') })
    expect(results[1]?.reason).toContain('1 条')
  })

  it('随本地时间从课前日程切换到课堂反馈、课后回顾，过期后退出', () => {
    const at = (offset:number) => rankActions({ ...base, now:now+offset*minute, lessons:[slot] })[0]
    expect(at(-15)).toMatchObject({
      id:'prep', reason:expect.stringContaining('15 分钟'),
      to:{ path:'/teacher/assistant', query:{ classId:room.id, tab:'today' } },
    })
    expect(at(0)).toMatchObject({
      reason:expect.stringContaining('上课中'),
      to:{ path:'/teacher/assistant', query:{ classId:room.id, tab:'checks', lesson:slot.key } },
    })
    expect(at(60)?.reason).toContain('课后回顾')
    expect(at(181)).toBeUndefined()
  })

  it('其他班恰好在上课时，仍按本班的下一节课推荐', () => {
    const other = { key:'other', lesson:{ ...slot.lesson, title:'外班课', classId:12 } }
    const later = { key:'later', lesson:{ ...slot.lesson, start:'2026-01-19T10:30' } }
    expect(rankActions({ ...base, lessons:[other] })).toEqual([])
    const result = rankActions({ ...base, lessons:[other, later] })[0]
    expect(result?.reason).toContain('30 分钟')
    expect(result?.reason).toContain(room.className)
    expect(result?.reason).not.toContain(other.lesson.title)
  })

  it('全部班级按上课时间合并，课表和学情分别携带目标班级，筛到课次后不越界', () => {
    const later = { key:'later', lesson:{ ...slot.lesson, start:'2026-01-19T10:30' } }
    const second = { id:12, className:'二班' }
    const current = { key:'live', lesson:{ ...slot.lesson, classId:second.id, title:'函数' } }
    const node: MasteryMetric = {
      id:7, name:'函数', chapterId:1, chapter:'基础', linked:1, advice:'',
      stats:{ valid:5, total:5, noData:0, questionCount:1, taskCount:1, coverage:100, average:45,
        rate:45, score:45, full:100, fluent:0, good:0, basic:0, weakCount:5, weak:true, small:false, level:'WEAK' },
    }
    const ctx: Context = { ...base, lessons:[later], openQuestions:1,
      nodes:[{...node, name:'循环', stats:{...node.stats, weak:false, rate:85}}],
      others:[{room:second, lessons:[current], nodes:[node]}] }
    const results = rankActions(ctx)
    expect(results[0]).toMatchObject({ id:'prep', reason:expect.stringContaining('二班'),
      to:{ query:{ classId:12, tab:'checks', lesson:'live' } } })
    expect(results.find(r => r.id==='graph')?.reason).toContain('函数')
    expect(results.find(r => r.id==='grades')?.to).toMatchObject({ query:{ classId:12 } })
    expect(new Set(results.map(r => r.id)).size).toBe(results.length)
    const focused = rankActions({ ...ctx, selected:later })
    expect(focused.map(r => r.reason).join()).not.toMatch(/二班|函数|提问/)
    expect(focused[0]).toMatchObject({ id:'prep', to:{ query:{ classId:11, tab:'today' } } })
  })

  it('只返回部分班级的课表时也能找到最近课次，忽略错误班级和无效时间', () => {
    const extra = { room:{ id:12, className:'二班' }, lessons:[
      slot,
      { key:'bad', lesson:{ ...slot.lesson, classId:12, start:'invalid' } },
      { key:'near', lesson:{ ...slot.lesson, classId:12, start:'2026-01-19T10:10' } },
    ] }
    const results = rankActions({ ...base, others:[extra, { room:{id:13, className:'三班'} }] })
    expect(results).toHaveLength(1)
    expect(results[0]).toMatchObject({ id:'prep', reason:expect.stringContaining('10 分钟'),
      to:{ query:{classId:12, tab:'today'} } })
  })

  it('选择课次后，关联未到达、外班任务、未关联任务都不能回填到推荐中', () => {
    const ctx: Context = { ...base, selected:slot, tasks:[task(1,'待批改'), task(2,'待批改'), task(3,'待发布')],
      visits:[{ id:'tasks', at:now }] }
    expect(rankActions(ctx).some(r => r.id === 'tasks')).toBe(false)
    const result = rankActions({ ...ctx, links:{
      resources:[], questions:[], papers:[],
      tasks:[{ id:1, title:'练习1', classId:12 }, { id:3, title:'练习3', classId:room.id }],
    } })
    expect(result.find(r => r.id === 'tasks')).toMatchObject({ submission:3, reason:expect.stringContaining('练习3') })
    expect(result.map(r => r.reason).join()).not.toMatch(/练习[12]/)
  })

  it('不把整个教学范围的待答疑数量归到所选课次', () => {
    const ctx: Context = { ...base, openQuestions:4, visits:[{id:'qa', at:now}] }
    expect(rankActions(ctx)[0]?.id).toBe('qa')
    expect(rankActions({ ...ctx, selected:slot }).some(r => r.id === 'qa')).toBe(false)
  })

  it('无有效样本时，历史点击和其他知识点的成绩都不能替代所选点的学情', () => {
    const node: MasteryMetric = {
      id:7, name:'循环', chapterId:1, chapter:'基础', linked:0, advice:'',
      stats:{ valid:0, total:2, noData:2, questionCount:0, taskCount:0, coverage:0, average:null,
        rate:null, score:0, full:0, fluent:0, good:0, basic:0, weakCount:0, weak:false, small:true, level:'NONE' },
    }
    const measured = { ...node, id:8, name:'条件', stats:{ ...node.stats, valid:2, noData:0, average:80 } }
    const ctx: Context = { ...base, visits:[{id:'grades',at:now}], nodes:[node, measured] }
    expect(rankActions({ ...ctx, selected:slot }).some(r => r.id === 'grades')).toBe(false)
    expect(rankActions(ctx).find(r => r.id === 'grades')?.to).toMatchObject({ query:{ classId:room.id, tab:'mastery' } })
  })

  it('同样次数的资源访问，集中在当前时段才会超过常规待发布事项', () => {
    const atHour = (hoursAgo:number) => rankActions({ ...base, tasks:[task(1,'待发布')],
      visits:Array.from({ length:12 }, (_, i) => ({ id:'resources', at:now-(i+1)*day-hoursAgo*60*minute })) })
    expect(atHour(6)[0]?.id).toBe('tasks')
    expect(atHour(0)[0]).toMatchObject({ id:'resources', reason:expect.stringContaining('12 天') })
  })

  it('资源到题库的相邻点击能改变推荐顺序，超过会话上限不再沿用该转移', () => {
    const visits: Visit[] = []
    for (let i=1; i<=5; i++) {
      const at = now-i*day-6*60*minute
      visits.push({id:'resources', at}, {id:'exams', at:at+minute})
    }
    const future = { key:'future', lesson:{ ...slot.lesson, start:'2026-01-21T10:00', end:'2026-01-21T11:00' } }
    const after = (minutes:number) => rankActions({ ...base, lessons:[future],
      visits:[...visits, { id:'resources', at:now-minutes*minute }] })[0]
    expect(after(46)?.id).toBe('prep')
    expect(after(1)).toMatchObject({ id:'exams', reason:expect.stringContaining('教学资源') })
  })
})
