import { describe, it, expect } from 'vitest'
import router from '../../../router'
import {
  resolveStepLocation,
  resolveAlternativeLocation,
  knowledgePointLocation,
  knowledgeGraphLocation,
  taskListLocation
} from '../destinations'

describe('guide destinations 用真实 router.resolve 校验', () => {
  const context = { courseId: '1', studentNo: '7701', runId: 'R7', nodeId: 'N4', recId: 'rec-1' }

  it('resource 跳到资源预览并携带起止秒数', () => {
    const loc = resolveStepLocation({ stepId: 's0', type: 'resource', id: '701', startSec: 120, endSec: 150, kpId: '102' }, context)
    const resolved = router.resolve(loc)
    expect(resolved.name).toBe('CourseResourcePreview')
    expect(resolved.path).toBe('/course-resource/701/preview')
    expect(resolved.query.startSec).toBe('120')
    expect(resolved.query.endSec).toBe('150')
    expect(resolved.query.recId).toBe('rec-1')
    expect(resolved.query.courseId).toBe('1')
    expect(resolved.query.runId).toBe('R7')
    expect(resolved.query.nodeId).toBe('N4')
    expect(resolved.query.from).toBe('home')
    expect(['home', 'map', 'graph', 'tasks', 'resources', 'report', 'mistakes']).toContain(resolved.query.from)
    expect(resolved.query.kpId).toBe('102')
  })

  it('lesson 资源跳到课程详情并携带起止秒数', () => {
    const loc = resolveStepLocation({ stepId: 's2', type: 'resource', kind: 'lesson', id: '88', kpId: '102', startSec: 10, endSec: 20 }, context)
    const resolved = router.resolve(loc)
    expect(resolved.name).toBe('LessonDetail')
    expect(resolved.path).toBe('/lesson/88')
    expect(resolved.params.lessonNo).toBe('88')
    expect(resolved.query.kpId).toBe('102')
    expect(resolved.query.startSec).toBe('10')
    expect(resolved.query.endSec).toBe('20')
    expect(resolved.query.courseId).toBe('1')
    expect(resolved.query.recId).toBe('rec-1')
  })

  it('from 仅允许约定取值，非法值回退 home', () => {
    const invalid = router.resolve(resolveStepLocation({ stepId: 's0', type: 'resource', id: '701', kpId: '102' }, { ...context, from: 'guide' }))
    expect(invalid.query.from).toBe('home')

    const valid = router.resolve(resolveStepLocation({ stepId: 's0', type: 'resource', id: '701', kpId: '102' }, { ...context, from: 'map' }))
    expect(valid.query.from).toBe('map')
  })

  it('drill 跳到知识点详情并带 mode=drill/runId/nodeId', () => {
    const resolved = router.resolve(resolveStepLocation({ stepId: 's1', type: 'drill', id: '102', kpId: '102' }, context))
    expect(resolved.name).toBe('KnowledgePointDetail')
    expect(resolved.path).toBe('/knowledge-point/102')
    expect(resolved.query.mode).toBe('drill')
    expect(resolved.query.runId).toBe('R7')
    expect(resolved.query.nodeId).toBe('N4')
  })

  it('task/map/graph 使用既有路由名', () => {
    const task = router.resolve(resolveStepLocation({ stepId: 's0', type: 'task', id: '503', taskNo: '503', kpId: '102' }, context))
    expect(task.name).toBe('TaskDetail')
    expect(task.path).toBe('/task/detail/503')
    expect(task.params.taskNo).toBe('503')
    expect(task.query.courseId).toBe('1')
    expect(task.query.from).toBe('home')
    expect(task.query.kpId).toBe('102')
    expect(task.query.recId).toBe('rec-1')
    expect(task.query.runId).toBe('R7')
    expect(task.query.nodeId).toBe('N4')
    expect(task.query.taskNo).toBeUndefined()

    const map = router.resolve(resolveStepLocation({ stepId: 's1', type: 'map', id: '102', kpId: '102' }, context))
    expect(map.name).toBe('TowerMap')
    expect(map.path).toBe('/tower-map')
    expect(map.query.kpId).toBe('102')

    const graph = router.resolve(resolveStepLocation({ type: 'graph', kpId: '102' }, context))
    expect(graph.name).toBe('KnowledgeGraph')
    expect(graph.path).toBe('/course/1/knowledge-graph')
  })

  it('备选行动与知识点去练导航', () => {
    const alt = router.resolve(resolveAlternativeLocation({ actionId: 'alt', type: 'task', id: '503', taskNo: '503', kpId: '102' }, context))
    expect(alt.name).toBe('TaskDetail')
    expect(alt.path).toBe('/task/detail/503')
    expect(alt.params.taskNo).toBe('503')

    const kp = router.resolve(knowledgePointLocation('101', { courseId: '1', from: 'ability-radar' }))
    expect(kp.name).toBe('KnowledgePointDetail')
    expect(kp.path).toBe('/knowledge-point/101')
    expect(kp.query.courseId).toBe('1')
    expect(kp.query.from).toBe('home')

    const kpMap = router.resolve(knowledgePointLocation('101', { courseId: '1', from: 'map' }))
    expect(kpMap.query.from).toBe('map')
  })

  it('课程级快捷导航 helper', () => {
    const graph = router.resolve(knowledgeGraphLocation('1', { status: 'weak', kpId: '102', from: 'map' }))
    expect(graph.name).toBe('KnowledgeGraph')
    expect(graph.path).toBe('/course/1/knowledge-graph')
    expect(graph.params.code).toBe('1')
    expect(graph.query.status).toBe('weak')
    expect(graph.query.kpId).toBe('102')
    expect(graph.query.from).toBe('map')

    const graphFallback = knowledgeGraphLocation('1', { status: 'bogus', from: 'nope' })
    expect(graphFallback.query.status).toBeUndefined()
    expect(graphFallback.query.from).toBe('home')

    expect(knowledgeGraphLocation('', {})).toBeNull()
    expect(knowledgeGraphLocation(null, {})).toBeNull()

    const tasks = router.resolve(taskListLocation('1', { state: 'overdue', from: 'tasks' }))
    expect(tasks.name).toBe('TaskList')
    expect(tasks.path).toBe('/task/1')
    expect(tasks.params.courseCode).toBe('1')
    expect(tasks.query.state).toBe('overdue')
    expect(tasks.query.from).toBe('tasks')

    const defaultTasks = taskListLocation('1')
    expect(defaultTasks.query.state).toBe('pending')
    expect(defaultTasks.query.from).toBe('home')

    expect(taskListLocation('', {})).toBeNull()
  })

  it('缺少必要参数返回 null', () => {
    expect(resolveStepLocation({ type: 'resource' }, context)).toBeNull()
    expect(resolveStepLocation({ type: 'task' }, {})).toBeNull()
    expect(resolveStepLocation({ type: 'task', taskNo: '503' }, {})).toBeNull()
  })
})
