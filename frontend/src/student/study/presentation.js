export function timeLabel(sec) {
  const seconds = Math.floor(Math.max(0, Number(sec) || 0))
  return [Math.floor(seconds / 60), seconds % 60].map((x) => String(x).padStart(2, '0')).join(':')
}
export function dateLabel(value) {
  if (!value) return ''
  const d = new Date(value)
  if (!Number.isFinite(d.getTime())) return '时间待确认'
  return d.toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  })
}
export function progress(seconds, total) {
  return total > 0 ? Math.min(100, Math.floor((Math.max(0, seconds || 0) * 100) / total)) : 0
}
export function dueSoon(task, now) {
  const left = Date.parse(task.deadline) - now
  return (
    task.status === 'published' &&
    ['pending', 'returned'].includes(task.state) &&
    (task.canSubmit || (task.automatic && task.material)) &&
    left > 0 &&
    left <= 48 * 3600000
  )
}
export function taskIcon(t) {
  if (t.isQuiz || t.taskType === 'quiz') return 'task'
  if (t.automatic) return t.videoRatio ? 'play' : 'book'
  return 'pen'
}
export function segmentText(seg) {
  return seg ? timeLabel(seg.startSec) + ' – ' + timeLabel(seg.endSec) : ''
}
