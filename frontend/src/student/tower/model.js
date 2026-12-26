export const modeNames = { easy: '简单', medium: '中等', hard: '困难' }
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
  let focus = (!target.runId || target.runId === run.runId) && run.nodes.find(n => n.nodeId === target.nodeId)
  // Deep links into an elite point should lead to its playable preparation marker.
  if (run.journey && focus?.roomType==='elite' && focus.status!=='cleared') {
    focus=run.nodes.find(n=>n.boundEliteId===focus.nodeId) || focus
  } else if (run.journey && focus?.boundEliteId && focus.status==='cleared') {
    focus=run.nodes.find(n=>n.nodeId===focus.boundEliteId) || focus
  }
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

// Older branching routes return to the map so the student can choose a branch.
export function settlementActions(run) {
  const b = run?.battle
  if (b?.phase !== 'settled') return null
  const home = '返回营地', map = '返回地图'
  if (run.status !== 'active') {
    return { action: 'restart', label: run.status === 'failed' ? '重新挑战' : '开启新局', back: home }
  }
  if (b.review || !run.journey) {
    const chapter = !b.review && b.roomType === 'boss' && b.outcome !== 'failed' && run.remaining?.length
    return { action: 'map', label: chapter ? '前往下一章' : map, back: home }
  }
  if (b.outcome === 'failed') return { action: 'retry', label: '重试本关', back: map }
  if (!run.journey.difficulty) return { action: 'difficulty', label: '下一关', back: map }
  return { action: 'advance', label: '下一关', back: map }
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
export const resultName = r => r?.review && r?.reason==='abandoned' ? '已结束复习' : ({skipped:'备战全对 · 直接通过',defeated:'击败对手',survived:'已完成',failed:r?.reason==='abandoned'?'主动撤退':'挑战失败'}[r?.outcome] || '战报')

// An archived attempt must never borrow the current route or its stage number.
export function reportSummary(report, currentRun) {
  const { outcome, reason, review } = report
  if (review) return { title: reason === 'abandoned' ? '复习结束' : '复习完成', note: '复习只更新掌握度，生命和金币不变。' }
  if (currentRun && currentRun.status !== 'active') {
    const cleared = battleProgress(currentRun.nodes).cleared
    return currentRun.status === 'completed'
      ? { title: '登顶成功', note: `本局通过 ${cleared} 场挑战。开启新局会保留学习记录。` }
      : { title: '本局结束', note: `生命耗尽，本局通过 ${cleared} 场挑战。` }
  }
  if (outcome === 'failed') {
    const why = { abandoned: '已退出本次挑战', stamina_depleted: '本场体力耗尽', boss_alive: '未击败守关骑士' }
    return { title: reason === 'abandoned' ? '已撤退' : '挑战失败', note: `${why[reason] || '本关未通过'}${currentRun?.journey ? '，可以重试本关' : ''}。` }
  }
  if (currentRun?.battle.placement || report.placement) {
    return { title: '试炼完成', note: currentRun ? '首关答完即可通过，点击「下一关」选择难度。' : '首关试炼不扣体力，答完即可通过。' }
  }
  if (outcome === 'skipped') return { title: '备战全对', note: '三题全对，直接通过精英关。' }
  if (!currentRun) return { title: '挑战记录', note: report.createdAt?.slice(0,16).replace('T',' ') }
  const next = nextRoom(currentRun)
  if (currentRun.journey && next) {
    const name = next.roomType === 'boss' ? '守关骑士' : next.kpName
    return { title: '挑战成功', note: `下一关　${name}${next.roomType === 'event' ? ' · 精英战' : ''}` }
  }
  return { title: '挑战成功', note: outcome === 'defeated' ? '击败对手，获得额外金币。' : '答完全部题目且体力有余，顺利过关。' }
}

// Each phase starts at question 1. Keep the selected question stable through AI refreshes.
export function reportQuestions(report) {
  return [
    {key:'practice', label:'备战', turns:report.practiceTurns},
    {key:'battle', label:report.outcome==='skipped'?'备战':report.review?'复习':'挑战', turns:report.turns},
  ].filter(group => group.turns?.length).map(group => ({ ...group,
    questions: group.turns.map(turn => ({key:`${group.key}-${turn.turnIndex}`, turn})),
  }))
}

// The graded snapshot already has the answers. Display them immediately, even if
// the separate archive/diagnosis request is slow or temporarily unavailable.
export function settledReport(run) {
  const b = run?.battle
  if (b?.phase !== 'settled') return null
  const turns = b.answers || []
  const sum = key => turns.reduce((total,t)=>total+(t[key] || 0),0)
  return { ...b, runId:run.runId, turns, coinsEarned:Object.values(b.gold || {}).reduce((s,n)=>s+n,0),
    taken:sum('damageTaken'), absorbed:sum('shieldAbsorbed'), dealt:sum('damageDealt') }
}

// Practice and combat both start at question 1. Name the phase when reviewing an elite fight.
export function battleReviewHint(report, selectedKey) {
  const groups = reportQuestions(report || {})
  const entries = groups.flatMap(group => group.questions)
  const entry = selectedKey ? entries.find(q => q.key === selectedKey) : entries.find(q => !q.turn.correct)
  if (!entry) return !selectedKey && entries.length ? '这次全部答对了。挑一道题改个条件，试试看答案会不会变。' : ''
  const {key, turn} = entry
  if (turn.correct) return ''
  const phase = groups.length > 1 ? (key.startsWith('practice-') ? '备战' : '挑战') : ''
  const which = `${phase}第 ${turn.turnIndex} 题`
  const answer = (turn.correctOptionIds || []).map(id => turn.options?.[id] || id).join('、')
  return answer && answer.length < 65
    ? `${which}的正确答案是「${answer}」。对照你的选择，看看哪一步想岔了。`
    : `再看一遍${which}，先盖住选项，写下你的思路。`
}
