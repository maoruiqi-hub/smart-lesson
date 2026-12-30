import type { QaDetail } from '../../api/qa'

// 创建问题时服务端也把原文写为首条消息。后续同文追问仍要显示。
export function qaReplies(detail: QaDetail | null) {
  if (!detail) return []
  const { question, messages } = detail
  const first = messages[0]
  return first?.senderType === 'STUDENT' && first.senderId === question.studentId &&
    first.content.trim() === question.content.trim() ? messages.slice(1) : messages
}
