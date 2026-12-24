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
  const matches = target.kpId ? run.nodes.filter(n => n.kpId === target.kpId) : []
  const focus = (!target.runId || target.runId === run.runId) && run.nodes.find(n => n.nodeId === target.nodeId)
  const current = run.nodes.find(n => n.nodeId === run.currentNodeId)
  const available = n => ['available','failed'].includes(n.status)
  const retry = current?.roomType === 'elite' && run.nodes.find(n =>
    n.roomType === 'event' && n.boundEliteId === current.nodeId && n.status === 'failed')
  const selected = focus || (!target.kpId && retry) || matches.find(n => available(n) && ['battle','elite'].includes(n.roomType)) ||
    matches.find(n => available(n) && !n.optional) || matches.find(n => !n.optional) || current || run.nodes[0]
  return { ...run, selected, pendingRewards: run.pendingRewards || [] }
}

// Optional rooms and event choices do not advance the battle counter.
export function battleProgress(nodes) {
  const required = nodes.filter(node => node.enemyHp > 0 && !node.optional)
  return { required, cleared: required.filter(node => node.status === 'cleared').length }
}

export function battleNumber(run) {
  if (!run?.nodes?.length || !run.currentNodeId) return 1
  const index = run.nodes.findIndex(n => String(n.nodeId) === String(run.currentNodeId))
  return index >= 0 ? index + 1 : 1
}
