export const masteryState = score => score == null ? 'unknown'
  : score < 60 ? 'weak' : score < 85 ? 'learning' : 'mastered'

export function studyGraph(study, completed = []) {
  const done = new Set(completed)
  return study.nodes.map(node => {
    const requires = study.edges.filter(e => e.type === 'prerequisite' && e.to === node.kpId).map(e => e.from)
    return { ...node, requires, masteryState: masteryState(node.mastery),
      status: done.has(node.kpId) ? 'cleared' : requires.every(id => done.has(id)) ? 'available' : 'locked' }
  })
}

export function readRun(run, courseId, target = {}) {
  if (run === null) return null
  if (!run?.runId || run.courseCode !== courseId || !Array.isArray(run.nodes)) throw new Error('存档与当前课程不匹配')
  const matches = run.nodes.filter(n => n.kpId === target.kpId)
  const focus = (!target.runId || target.runId === run.runId) && run.nodes.find(n => n.nodeId === target.nodeId)
  const current = run.nodes.find(n => n.nodeId === run.currentNodeId)
  const available = n => ['available','failed'].includes(n.status)
  const selected = focus || matches.find(n => available(n) && ['battle','elite'].includes(n.roomType)) ||
    matches.find(n => available(n) && !n.optional) || matches.find(n => !n.optional) || current || run.nodes[0]
  return { ...run, selected, pendingRewards: run.pendingRewards || [] }
}

// Events and supplies are decisions along the route, not additional combat stages.
export function battleNumber(run) {
  const nodes = run?.nodes || []
  const current = nodes.find(n => n.nodeId === run?.currentNodeId)
  const target = current?.boundEliteId || current?.nodeId
  const index = nodes.filter(n => !n.optional && n.roomType !== 'event').findIndex(n => n.nodeId === target)
  return index < 0 ? 1 : index + 1
}
