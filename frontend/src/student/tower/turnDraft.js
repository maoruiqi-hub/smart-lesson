// A tab-local selection is only a draft. Never infer a submitted turn from storage.
const key = 'tower.turnDraft.v1'

export function draftFor(student, run, battle) {
  const scope = JSON.stringify([student, run.courseCode, run.runId, battle.nodeId,
    battle.evaluationId, battle.packId, battle.revision, battle.turnIndex, battle.question?.questionId])
  const empty = { selected: [], shield: null }
  return {
    read() {
      try {
        const data = JSON.parse(sessionStorage.getItem(key))
        if (!battle.question || data?.scope !== scope) return empty
        const { selected, shield } = data
        if (!Array.isArray(selected) || (battle.question.type === 'single' && selected.length > 1)
          || selected.some(id => typeof id !== 'string' || !Object.hasOwn(battle.question.options, id))
          || new Set(selected).size !== selected.length) return empty
        const valid = battle.phase === 'answering' && typeof shield === 'string' && Object.hasOwn(battle.shields, shield)
        return { selected, shield: valid ? shield : null }
      } catch { return empty }
    },
    save(selected, shield) {
      try {
        if (!selected.length && !shield) sessionStorage.removeItem(key)
        else sessionStorage.setItem(key, JSON.stringify({ scope, selected, shield }))
      } catch { /* Browser privacy settings must not prevent answering. */ }
    }
  }
}

// Store only a pointer to the submitted turn. Feedback always comes from the server.
const fallback = new Map()
export function feedbackFor(student, run) {
  const key = JSON.stringify(['tower.feedback.v1', student, run.courseCode, run.runId])
  return {
    mark(b) {
      const pointer = JSON.stringify([b.evaluationId, b.revision + 1, b.turnIndex])
      try {
        sessionStorage.setItem(key, pointer)
        fallback.delete(key)
      } catch { fallback.set(key, pointer) }
    },
    read(b) {
      try {
        const [id, revision, turn] = JSON.parse(fallback.get(key) || sessionStorage.getItem(key) || '[]')
        if (!id || revision !== b.revision || !Number.isInteger(turn) || turn < 1) return null
        if (id === b.practiceId) return b.practiceTurns?.[turn - 1] || null
        if (id === b.evaluationId) return b.answers?.[turn - 1] || null
      } catch { /* optional */ }
      return null
    },
    clear() { fallback.delete(key); try { sessionStorage.removeItem(key) } catch { /* optional */ } },
  }
}

// An optional loadout applies once to the next combat question, never a drill or review.
export function loadoutFor(student,run) {
  const key=JSON.stringify(['tower.loadout',student,run?.courseCode,run?.runId])
  return {
    read() {
      try {const value=sessionStorage.getItem(key);return ['light','strong'].includes(value)?value:''}
      catch {return ''}
    },
    set(value) {
      try {
        if (['light','strong'].includes(value)) sessionStorage.setItem(key,value)
        else sessionStorage.removeItem(key)
        return true
      } catch {return false}
    },
    take(battle) {
      if (battle.turnIndex!==1 || battle.review || battle.shieldUsed || battle.phase!=='answering') return null
      const mode=this.read()
      if (!mode) return null
      const target = mode==='strong'?12:8
      const entries = Object.entries(battle.shields || {})
      const match = entries.find(([id,p])=>id!==battle.practiceShield && p===target) || entries.find(([,p])=>p===target)
      this.set('')
      return match?.[0] || null
    }
  }
}
