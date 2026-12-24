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
