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
    matches.find(n => available(n) && !n.optional) || matches.find(n => !n.optional) || (run.rulesVersion && (!available(current || {}) || current?.optional) && nextRoom(run)) || current || run.nodes[0]
  return { ...run, selected, pendingRewards: run.pendingRewards || [] }
}

// Optional rooms and event choices do not advance the battle counter.
export function battleProgress(nodes) {
  const required = nodes.filter(node => node.enemyHp > 0 && !node.optional)
  return { required, cleared: required.filter(node => node.status === 'cleared').length }
}

export function nextRoom(run) {
  const nodes = run?.nodes || []
  const choices = nodes.filter(n => !n.optional && ['available', 'failed'].includes(n.status))
  return choices.find(n => n.status === 'failed') || choices[0]
}

// Use one destination for camp, archive and the battle number on the continue button.
export function resumeRoom(run) {
  if (run?.rulesVersion && run.battle?.phase === 'map') {
    const next = nextRoom(run)
    if (next) return next
  }
  return run?.nodes?.find(n => n.nodeId === (run.battle?.nodeId || run.currentNodeId))
}

export function battleNumber(run) {
  if (!run?.nodes?.length) return 1
  const current = resumeRoom(run)
  const { required, cleared } = battleProgress(run.nodes)
  if (!required.length) return Math.max(1, run.nodes.indexOf(current) + 1)
  const index = required.findIndex(n => n.nodeId === (current?.boundEliteId || current?.nodeId))
  return index >= 0 ? index + 1 : Math.min(required.length, cleared + 1)
}

// One adapter keeps the inventory, chapter and in-progress wording identical in camp and on the map.
export function campGame(run) {
  const b = run?.battle
  if (!b) return null
  const powers = Object.values(b.shields || {})
  return {
    courseCode:run.courseCode,runId:run.runId,
    shop:run.nodes?.find(n=>n.roomType==='shop'),
    hp:b.life, gold:b.coins, streak:b.winStreak || 0, revision:b.revision,
    section:run.section || 1, strategy:b.strategies || {},
    maxShields:b.maxShields ?? 4, maxPotions:b.maxPotions ?? 2,
    shieldCount:powers.length, shieldUsed:!!b.shieldUsed,
    inventory:{light:powers.filter(v=>v<=8).length,strong:powers.filter(v=>v>8).length,potion:b.potions||0},
    shields:[],
    fight:['answering','bonus'].includes(b.phase) ? {nodeId:b.nodeId,index:b.turnIndex-1,total:b.total} : null,
    training:b.phase==='drill', settled:b.phase==='settled',
    nextSection:b.phase==='settled' && b.roomType==='boss' && b.outcome!=='failed' && !!run.remaining?.length,
  }
}
export const resultName = r => r?.review && r?.reason==='abandoned' ? '已结束复习' : ({skipped:'备战全对 · 直接通过',defeated:'击败对手',survived:'坚持过关',failed:r?.reason==='abandoned'?'主动撤退':'挑战失败'}[r?.outcome] || '战报')

// Practice and combat both start at question 1. Name the phase when reviewing an elite fight.
export function battleReviewHint(report) {
  const main = report?.turns || []
  const practice = report?.practiceTurns || []
  const missed = main.find(turn => !turn.correct)
  const turn = missed || practice.find(row => !row.correct)
  if (!turn) return main.length || practice.length ? '这次全部答对了。挑一道题改个条件，试试看答案会不会变。' : ''
  const phase = practice.length ? (missed ? '挑战' : '备战') : ''
  const which = `${phase}第 ${turn.turnIndex} 题`
  const answer = (turn.correctOptionIds || []).map(id => turn.options?.[id] || id).join('、')
  return answer && answer.length < 65
    ? `${which}的正确答案是「${answer}」。对照你的选择，看看哪一步想岔了。`
    : `再看一遍${which}，先盖住选项，写下你的思路。`
}
