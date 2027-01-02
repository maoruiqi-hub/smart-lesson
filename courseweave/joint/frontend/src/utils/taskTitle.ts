/** 仅用于展示，编辑和提交沿用原始任务名。 */
export function taskTitle(title?: string | null): string {
  const raw = title?.trim() ?? ''
  // 旧版用带空格的间隔号拼接说明，保留人名、书名等内部的间隔号。
  const [name, ...notes] = raw.split(/\s+·\s+/).filter(Boolean)
  if (!name || !notes.length) return raw
  if (notes.at(-1) === '视频学习') notes.pop()
  return notes.length ? name + '（' + notes.join('，') + '）' : name
}
