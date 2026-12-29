import { getAchievements } from '../../api/profile'
import { badgeList } from '../hall/badges'
import { hall } from '../hall/assets'
import { bounties } from '../study/api'
import { medals } from '../study/BountyMedal.vue'
import { loadBadges } from './badges'

// Each source has a separate ID namespace. Retired contest rewards remain in the collection.
export function bountyBadges(board) {
  const { contests = [], badges = [] } = board
  const rows = new Map()
  for (const key of ['flame', 'blade', 'star']) {
    rows.set(key, { medal: key, name: medals[key].title, description: medals[key].goal + '悬赏满分解锁' })
  }
  for (const c of contests) {
    rows.set('contest:' + c.contestId, { medal: c.medal, name: c.medalTitle, description: `报名「${c.name}」解锁` })
  }
  for (const b of badges) {
    const key = b.contestId ? 'contest:' + b.contestId : b.medal
    const item = rows.get(key) || { medal: b.medal, name: b.medalTitle || b.name }
    if (!item.earned || b.earnedAt < item.earnedAt) {
      rows.set(key, { ...item, earned: true, earnedAt: b.earnedAt, description: b.name })
    }
  }
  return Array.from(rows, ([id, row]) => ({ ...row, id: 'bounty:' + id }))
}

export async function readCollection(student, course) {
  const sources = await Promise.allSettled([
    loadBadges(student, course).then(rows => rows.map(row => ({ ...row, earned: row.earnedAt != null }))),
    bounties(course).then(board => {
      if (!Array.isArray(board?.badges)) throw new Error('悬赏暂不可用')
      return { items: bountyBadges(board), points: board.points }
    }),
    getAchievements(student, course).then(({ data }) => {
      if (data.code !== 200 || !Array.isArray(data.data)) throw new Error('徽章暂不可用')
      return badgeList(data.data, hall?.badges, student, course).map(row => ({
        ...row, id: 'profile:' + row.code, icon: hall?.badges?.items?.[row.code],
      }))
    }),
  ])
  const groups = [sources[0].value, sources[1].value?.items, sources[2].value]
  return { groups, points: sources[1].value?.points, incomplete: groups.some(rows => !rows) }
}

// Failed sources keep their last baseline. The first successful read of each is silent.
export function newAwards() {
  const history = []
  return groups => groups.flatMap((rows, index) => {
    if (!rows) return []
    const earned = rows.filter(item => item.earned)
    const seen = history[index]
    const fresh = seen ? earned.filter(item => !seen.has(item.id)) : []
    history[index] = new Set([...(seen || []), ...earned.map(item => item.id)])
    return fresh
  })
}
