const known = [
  ['combo_10','连击王','连续答对 10 题'],
  ['perfect_score','完美主义','单次测验满分'],
  ['timed_complete','速通者','限时内完成测验'],
  ['pythonic_3','Pythonic','使用列表推导式解题 3 次'],
  ['self_correction_5','Debug 之眼','自行修正错误 5 次'],
  ['night_5','夜枭','非上课时段完成 5 题'],
  ['helpful_3','助人者','提出 3 次有价值的问题']
]

export function badgeList(rows, badges, student, course) {
  const earned = new Map()
  for (const row of rows) {
    if (!row?.badgeCode || (row.studentNo != null && String(row.studentNo) !== student) ||
        (row.courseCode != null && String(row.courseCode) !== course)) continue
    earned.set(row.badgeCode,row)
  }
  const items = new Map(known.map(([code,name,description]) => [code,{name,description}]))
  for (const [code,row] of earned) {
    const base = items.get(code)
    items.set(code,{name:row.name || base?.name || code,description:row.description || base?.description})
  }
  return Array.from(items,([code,badge]) => ({
    ...badge, code, earned:earned.has(code), earnedAt:earned.get(code)?.earnedAt,
    icon: earned.has(code) ? (badges?.items?.[code] || badges?.lockedIcon) : badges?.lockedIcon
  }))
}
