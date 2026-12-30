import { DurableObject } from 'cloudflare:workers'
import templates from './templates.json'
import { handle } from './course.mjs'

// All installations and copies use one ledger. Do not derive its name from client input.
export class CourseBudget extends DurableObject {
  reserve(grant, limits, check) {
    const now = Date.now()
    const day = Math.floor((now + 8 * 3600000) / 86400000)
    const sql = this.ctx.storage.sql
    return this.ctx.storage.transactionSync(() => {
      sql.exec('CREATE TABLE IF NOT EXISTS calls (at INTEGER, day INTEGER, grant_id TEXT)')
      const { total, today, recent } = sql.exec(
        'SELECT count(*) total, count(*) FILTER (WHERE day=?) today, count(*) FILTER (WHERE at>? AND grant_id=?) recent FROM calls',
        day, now - 60000, grant).one()
      if (total >= limits.total || today >= limits.day) return false
      if (check) {
        sql.exec('CREATE TABLE IF NOT EXISTS checks (at INTEGER, grant_id TEXT)')
        sql.exec('DELETE FROM checks WHERE at<=?', now - 60000)
        if (sql.exec('SELECT count(*) n FROM checks WHERE grant_id=?', grant).one().n >= 20) return false
        sql.exec('INSERT INTO checks VALUES (?, ?)', now, grant)
        return true
      }
      if (recent >= limits.minute) return false
      sql.exec('INSERT INTO calls VALUES (?, ?, ?)', now, day, grant)
      return true
    })
  }
}

export default {
  async fetch(request, env) {
    return handle(request, env, templates, fetch)
  }
}
