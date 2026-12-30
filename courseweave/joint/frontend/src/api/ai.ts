import request from './request'
import { authState, expireSession, storedToken } from '../stores/authStorage'

export function aiChat(message: string, context?: string) {
  return request.post<any, { code: number; data: { reply: string } }>('/api/ai/chat', { message, context }, { timeout: 195000 })
}

export async function aiChatStream(message: string, onChunk: (chunk: string) => void, context?: string, signal?: AbortSignal) {
  const baseURL = import.meta.env.VITE_API_BASE_URL || ''
  const token = storedToken()
  if(token!==authState.token)throw new Error('账号已切换，请重新进入页面')

  const response = await fetch(`${baseURL}/api/ai/chat/stream`, {
    method: 'POST', signal,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: JSON.stringify({ message, context }),
  })

  if (response.status === 401) expireSession(token ? 'Bearer '+token : undefined)
  if (response.status === 429) throw new Error('提问过于频繁，请稍后重试。')
  if (!response.ok || !response.body || !response.headers.get('content-type')?.includes('text/event-stream')) {
    throw new Error('暂时无法回答，请稍后再试。')
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''
  let completed = false
  let received = false
  function dispatch(event: string) {
    const lines = event.split(/\r?\n/)
    const kind = lines.find(line => line.startsWith('event:'))?.slice(6).trim()
    const data = lines.filter(line => line.startsWith('data:')).map(line => !kind && line.startsWith('data: ') ? line.slice(6) : line.slice(5)).join('\n')
    if (kind === 'error') throw new Error(data.trim() || '生成失败，请稍后再试。')
    if (kind === 'done' || (!kind && data.trim() === '[DONE]')) { completed = true; return }
    if (data) { received = true; onChunk(data) }
  }
  try {
    while (!completed) {
      const { done, value } = await reader.read()
      buffer += decoder.decode(value, { stream: !done })
      const frames = buffer.split(/\r?\n\r?\n/)
      buffer = frames.pop() || ''
      for (const event of frames) {
        dispatch(event)
        if (completed) break
      }
      if (done) {
        if (!completed && buffer) dispatch(buffer)
        break
      }
    }
    if (!completed || !received) throw new Error('回复中断，未自动重试。')
  } finally {
    await reader.cancel().catch(() => {})
    reader.releaseLock()
  }
}
export function extractResourceKnowledge(resourceId: number) {
  return request.post<any, { code: number; data: { id: number; resultJson: string; status: string } }>(
    '/api/ai/knowledge-extract',
    { resourceId },
  )
}
