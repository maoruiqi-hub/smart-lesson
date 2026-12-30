// 视频片段路由参数解析：startSec/endSec 来自学习驾驶舱的推荐动作（如 video:701:120）
export const parseSegmentSeconds = value => {
  if (typeof value === 'string') {
    if (!value.trim()) return null
  } else if (typeof value !== 'number') return null
  const num = Number(value)
  return Number.isFinite(num) && num >= 0 ? num : null
}

export const resolveSegment = (startSec, endSec) => {
  const start = parseSegmentSeconds(startSec)
  const rawEnd = parseSegmentSeconds(endSec)
  const end = rawEnd !== null && rawEnd > 0 && (start === null || rawEnd > start) ? rawEnd : null
  return { start, end, hasSegment: start !== null || end !== null }
}

export const formatSegmentClock = value => {
  const total = Math.max(0, Math.floor(Number(value) || 0))
  const minutes = Math.floor(total / 60)
  const seconds = total % 60
  return `${String(minutes).padStart(2, '0')}:${String(seconds).padStart(2, '0')}`
}
