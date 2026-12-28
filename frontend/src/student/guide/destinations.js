// 根据既有路由 name/params/query 生成目标位置，绝不手拼 URL。
// context: { courseId, studentNo, runId, nodeId, recId, from }

const ALLOWED_FROM = ['home', 'map', 'graph', 'tasks', 'resources', 'report', 'mistakes']

const safeFrom = from => ALLOWED_FROM.includes(from) ? from : 'home'

const clean = query => {
  const out = {}
  Object.entries(query || {}).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') out[key] = String(value)
  })
  return out
}

export const resolveStepLocation = (step, context = {}) => {
  if (!step) return null
  const courseId = context.courseId === undefined || context.courseId === null ? '' : String(context.courseId)
  const studentNo = context.studentNo === undefined || context.studentNo === null ? '' : String(context.studentNo)
  const runId = context.runId ? String(context.runId) : ''
  const nodeId = context.nodeId ? String(context.nodeId) : ''
  const recId = context.recId ? String(context.recId) : ''
  const from = safeFrom(context.from)
  const common = clean({ courseId, studentNo, from, recId, runId, nodeId })
  const kpId = step.kpId ? String(step.kpId) : ''

  switch (step.type) {
    case 'resource': {
      if (!step.id) return null
      if (String(step.kind || '').toLowerCase() === 'lesson') {
        return {
          name: 'LessonDetail',
          params: { lessonNo: String(step.id) },
          query: clean({ ...common, kpId, startSec: step.startSec, endSec: step.endSec, stepId: step.stepId })
        }
      }
      return {
        name: 'CourseResourcePreview',
        params: { resourceId: String(step.id) },
        query: clean({ ...common, kpId, startSec: step.startSec, endSec: step.endSec, stepId: step.stepId })
      }
    }
    case 'drill': {
      const target = step.id || kpId
      if (!target) return null
      return {
        name: 'KnowledgePointDetail',
        params: { knowledgePointId: String(target) },
        query: clean({
          ...common,
          kpId: kpId || target,
          mode: 'drill',
          stepId: step.stepId
        })
      }
    }
    case 'map': {
      return {
        name: 'TowerMap',
        query: clean({ ...common, kpId: kpId || step.id, stepId: step.stepId })
      }
    }
    case 'task': {
      const taskNo = step.taskNo || step.id
      if (!courseId || !taskNo) return null
      return {
        name: 'TaskDetail',
        params: { taskNo: String(taskNo) },
        query: clean({ ...common, kpId, stepId: step.stepId })
      }
    }
    case 'graph': {
      if (!courseId) return null
      return {
        name: 'KnowledgeGraph',
        params: { code: courseId },
        query: clean({ ...common, kpId })
      }
    }
    default:
      return null
  }
}

export const resolveAlternativeLocation = (alternative, context = {}) => {
  if (!alternative) return null
  return resolveStepLocation({
    stepId: alternative.actionId || 'alt',
    type: alternative.type,
    kind: alternative.kind,
    id: alternative.id,
    startSec: alternative.startSec,
    endSec: alternative.endSec,
    kpId: alternative.kpId,
    taskNo: alternative.taskNo
  }, context)
}

export const knowledgePointLocation = (kpId, context = {}) => {
  if (!kpId) return null
  const courseId = context.courseId === undefined || context.courseId === null ? '' : String(context.courseId)
  return {
    name: 'KnowledgePointDetail',
    params: { knowledgePointId: String(kpId) },
    query: clean({
      courseId,
      mode: 'drill',
      runId: context.runId,
      nodeId: context.nodeId,
      from: safeFrom(context.from)
    })
  }
}

export const knowledgeGraphLocation = (courseId, options = {}) => {
  if (courseId === undefined || courseId === null || String(courseId).trim() === '') return null
  const status = ['weak', 'learning', 'mastered', 'unknown'].includes(String(options.status || ''))
    ? String(options.status) : ''
  return {
    name: 'KnowledgeGraph',
    params: { code: String(courseId) },
    query: clean({ kpId: options.kpId, status, from: safeFrom(options.from) })
  }
}

export const taskListLocation = (courseId, options = {}) => {
  if (courseId === undefined || courseId === null || String(courseId).trim() === '') return null
  return {
    name: 'TaskList',
    params: { courseCode: String(courseId) },
    query: clean({ state: options.state || 'pending', from: safeFrom(options.from) })
  }
}
