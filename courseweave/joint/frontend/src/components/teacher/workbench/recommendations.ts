import { attention } from '../../grades/attention'
import type { RouteLocationRaw } from 'vue-router'
import type { KnowledgeAssociations } from '../../../api/knowledge'
import type { MasteryMetric } from '../../../api/mastery'
import type { RecentTask } from '../../../api/teacherDashboard'
import type { Row } from '../../../api/teaching'
import { predictHabits, type ModuleId, type Visit } from './habits'
import { featuresFor, trainBandit, type Feedback } from './bandit'

export const names = {
  students:'学生管理', resources:'教学资源', graph:'知识图谱', prep:'备课中心',
  exams:'题库组卷', tasks:'任务中心', grades:'成绩分析', qa:'互动答疑',
} satisfies Record<ModuleId, string>

export interface Recommendation {
  id: ModuleId
  title: string
  reason: string
  score: number
  features: number[]
  urgent: boolean
  to?: RouteLocationRaw
  submission?: number
}

export interface ClassContext {
  room: { id: number; className: string; semester?: string }
  lessons?: Row[]
  nodes?: MasteryMetric[]
}

export interface Context extends Partial<ClassContext> {
  now: number
  visits: readonly Visit[]
  feedback?: readonly Feedback[]
  others?: readonly ClassContext[]
  selected?: Row
  links?: KnowledgeAssociations
  tasks?: RecentTask[]
  openQuestions?: number
  studentCount?: number
}

const minute = 60_000

// Times in lesson records are local wall clock times, including the year.
// The dashboard's yearless deadline strings are display labels, not timestamps.
export function teachingSlots(classes: ClassContext[], selected?: Row) {
  return classes.flatMap(group => (selected ? [selected] : group.lessons ?? [])
    .filter(row => row.lesson.classId === group.room.id)
    .map(row => ({ group, row, start:Date.parse(row.lesson.start), end:Date.parse(row.lesson.end) })))
    .filter(s => s.end > s.start).sort((a,b) => a.start-b.start)
}

export function classLabel(room: ClassContext['room'], classes: ClassContext[]) {
  const name = room.className.replace(/^Python\s*数据分析\s*·\s*/, '') || room.className
  return room.semester && classes.some(c => c.room.id !== room.id && c.room.className === room.className)
    ? room.semester+' · '+name : name
}

// Compare evidence by class. Never pool students or link a lesson to
// another class's measurements, even for the same knowledge node.
export function priorityGrade(classes: ClassContext[], selected?: Row) {
  return classes.map(({ room, nodes }) => {
    const measured = (nodes ?? []).filter(n => n.stats.valid && (!selected || n.id === selected.lesson.nodeId))
    const weak = measured.filter(n => attention(n))
      .sort((a,b) => (a.stats.rate ?? 100) - (b.stats.rate ?? 100))[0]
    return { room, count:measured.length, weak }
  }).filter(g => g.count).sort((a,b) =>
    Number(!!b.weak)-Number(!!a.weak) || (a.weak?.stats.rate ?? 100)-(b.weak?.stats.rate ?? 100))[0]
}

function lessonContext(ctx: Context, classes: ClassContext[]) {
  const slots = teachingSlots(classes, ctx.selected)
  const active = slots.find(s => s.start <= ctx.now && s.end > ctx.now)
  const upcoming = slots.find(s => s.start > ctx.now)
  const finished = slots.filter(s => s.end <= ctx.now && ctx.now-s.end <= 120*minute)
    .sort((a,b) => b.end-a.end)[0]
  if (active) return { ...active, phase:'上课中', priority:1.16, checks:true }
  if (upcoming && upcoming.start-ctx.now <= 60*minute) {
    const left = Math.ceil((upcoming.start-ctx.now)/minute)
    return { ...upcoming, phase:'距上课还有 '+left+' 分钟', priority:1.12, checks:false }
  }
  if (finished) return { ...finished, phase:'课后回顾', priority:.87, checks:true }
  if (upcoming && (ctx.selected || upcoming.start-ctx.now <= 7*24*60*minute)) {
    return { ...upcoming, phase:upcoming.row.lesson.start.slice(5,16).replace('T',' '),
      priority:upcoming.start-ctx.now <= 24*60*minute ? .52 : .31, checks:false }
  }
  if (ctx.selected && slots[0]) return { ...slots[0], phase:'回顾所选课次', priority:.36, checks:true }
}

/** One actionable candidate per branch. Business urgency works even with zero
 * clicks. Learned scores shrink toward zero when observations are sparse. */
export function rankActions(ctx: Context): Recommendation[] {
  if (ctx.selected && ctx.selected.lesson.classId !== ctx.room?.id) return []
  const habits = predictHabits(ctx.visits, ctx.now)
  const predict = trainBandit(ctx.feedback ?? [], ctx.now)
  const ranked: Recommendation[] = []
  function add(id: ModuleId, urgency: number, reason = '', title: string = names[id],
    action: Pick<Recommendation,'to'|'submission'> = {}) {
    const h = habits[id]
    const temporal = .72 * h.time
    const sequence = .66 * h.transition
    const baseline = urgency + temporal + sequence + .2 * h.recent
    // Exploration may re-order eligible actions, never manufacture one.
    if (!urgency && baseline < .09) return
    const features = featuresFor(ctx.now, urgency, !!ctx.selected, h)
    const { mean, adjustment } = predict(id, features)
    const score = baseline + adjustment
    if (!urgency && score < .09) return
    const hint = h.previous && sequence >= temporal
      ? '你曾在打开'+names[h.previous]+'后使用此功能'
      : h.similarDays ? '近 60 天有 '+h.similarDays+' 天在相近时段使用过' : '近期用过这个入口'
    const explain = !reason || (temporal + sequence >= .18 && h.recent > 0)
    const adopted = mean > .35 && ctx.feedback?.some(f => f.id === id && f.kind === 'adopt')
    const detail = adopted ? '你曾采纳过该功能的推荐' : explain ? hint : ''
    ranked.push({ id, title, score, features, urgent:urgency >= 1,
      reason:[reason, detail].filter(Boolean).join(' · '), ...action })
  }

  const classId = ctx.room?.id
  const selected = ctx.selected
  const classes: ClassContext[] = ctx.room ? [{ room:ctx.room, lessons:ctx.lessons, nodes:ctx.nodes }] : []
  if (!selected) classes.push(...(ctx.others ?? []))
  const slot = lessonContext(ctx, classes)
  if (slot) {
    const { row, phase, priority, checks, group } = slot
    add('prep', priority, classLabel(group.room,classes)+' · '+phase+' · '+row.lesson.title,
      checks ? '查看课堂反馈' : '查看教学日程',
      { to:{path:'/teacher/assistant',query:{classId:group.room.id, tab:checks?'checks':'today', lesson:checks?row.key:undefined}} })
  } else if (ctx.room && ctx.lessons) add('prep', 0)

  // Selected lessons narrow the candidate pool before scoring. Never fall
  // back to another lesson's pending work while associations are loading.
  const ids = new Set(ctx.links?.tasks.filter(t => t.classId === classId).map(t => t.id))
  const tasks = ctx.tasks?.filter(t => !selected || ids.has(t.id)) ?? []
  const review = tasks.filter(t => t.status === '待批改')
  const ready = tasks.filter(t => t.status === '待发布')
  const first = review[0] ?? ready[0]
  if (first) {
    const count = review.length || ready.length
    const owner = classes.length > 1 ? first.className.replace(/^Python\s*数据分析\s*·\s*/, '')+' · ' : ''
    add('tasks', (review.length ? .69 : .47) + Math.min(count,4)*.04,
      count+' 项'+first.status+'，先看「'+owner+first.title+'」', review.length ? '查看待批改任务' : '核对待发布成绩',
      { submission:first.id })
  } else if (tasks.length) add('tasks', selected ? .42 : 0, '当前范围有 '+tasks.length+' 项任务')

  // QA only exposes class-level counts. They cannot be attributed to a lesson.
  if (!selected && ctx.openQuestions) add('qa', .6 + Math.min(ctx.openQuestions,6)*.04,
    '当前范围还有 '+ctx.openQuestions+' 条提问待回复', '回复学生提问')

  const grade = priorityGrade(classes, selected)
  if (grade) {
    const { room, count, weak } = grade
    const message = weak ? weak.name + (weak.singleTaskAlert ? '有单次失分记录' : attention(weak))
      : count+' 个知识点有逐题成绩'
    add('grades', weak ? .65 : .19, classLabel(room,classes)+' · '+message, '查看知识点学情',
      { to:{path:'/teacher/grades',query:{classId:room.id,tab:'mastery'}} })
  }
  const point = slot?.group.nodes?.find(n => n.id === slot.row.lesson.nodeId)
  if (slot && point) {
    add('graph', selected ? .57 : .29, classLabel(slot.group.room,classes)+' · '+(selected ? '所选课次' : slot.phase)+' · '+point.name,
      '定位知识点', { to:{path:'/teacher/knowledge-graph',query:{knowledgeNodeId:point.id}} })
  } else if (!selected && ctx.nodes?.length) add('graph', 0)

  if (selected) {
    const resources = ctx.links?.resources.length
    const questions = ctx.links?.questions.length
    if (resources) add('resources', .54, '所选知识点关联 '+resources+' 份本班资料', '查看本课资源')
    if (questions) add('exams', .38, '所选知识点关联 '+questions+' 道题', '查看关联题目')
  } else if (ctx.room) {
    add('resources', 0)
    add('exams', 0)
  }
  if (ctx.studentCount && !selected) add('students', 0)
  return ranked.sort((a,b) => Number(b.urgent)-Number(a.urgent) || b.score-a.score)
}
