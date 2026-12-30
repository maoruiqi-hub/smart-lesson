export type WsMessageType = 'JOIN' | 'LEAVE' | 'MESSAGE' | 'CHAT' | 'READY' | 'OFFER' | 'ANSWER' | 'ICE_CANDIDATE' | 'END'
export type MessageCallback = (msg: WsMessage) => void

export interface WsMessage {
  type: WsMessageType
  meetingId: number
  senderId: number
  senderName: string
  senderType: string
  content?: string
  data?: unknown
  timestamp: number
}

function resolveWebSocketUrl() {
  const apiBase = import.meta.env.VITE_API_BASE_URL?.trim()
  if (apiBase) {
    const normalized = apiBase.replace(/\/$/, '')
    if (normalized.startsWith('https://')) {
      return `${normalized.replace('https://', 'wss://')}/ws/qa`
    }
    if (normalized.startsWith('http://')) {
      return `${normalized.replace('http://', 'ws://')}/ws/qa`
    }
  }

  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${protocol}//${window.location.host}/ws/qa`
}

export class QaChatClient {
  private meetingId: number
  private userId: number
  private userRole: string
  private userName: string
  private listeners: Map<WsMessageType, MessageCallback[]> = new Map()
  private connected = false
  private socket: WebSocket | null = null

  constructor(meetingId: number, userId: number, userRole: string, userName: string) {
    this.meetingId = meetingId
    this.userId = userId
    this.userRole = userRole
    this.userName = userName
  }

  async connect(): Promise<void> {
    if (this.connected && this.socket?.readyState === WebSocket.OPEN) {
      return
    }

    const socketUrl = resolveWebSocketUrl()
    this.socket = new WebSocket(socketUrl)

    await new Promise<void>((resolve, reject) => {
      if (!this.socket) {
        reject(new Error('WebSocket 初始化失败'))
        return
      }

      this.socket.onopen = () => {
        this.connected = true
        this.send('JOIN')
        resolve()
      }

      this.socket.onmessage = (event) => {
        try {
          const msg = JSON.parse(String(event.data)) as WsMessage
          this.emit(msg)
        } catch (error) {
          console.error('Failed to parse WebSocket message:', error)
        }
      }

      this.socket.onerror = () => {
        reject(new Error('WebSocket 连接失败'))
      }

      this.socket.onclose = () => {
        this.connected = false
      }
    })
  }

  on(type: WsMessageType, callback: MessageCallback): void {
    if (!this.listeners.has(type)) {
      this.listeners.set(type, [])
    }
    this.listeners.get(type)!.push(callback)
  }

  off(type: WsMessageType, callback: MessageCallback): void {
    const callbacks = this.listeners.get(type)
    if (callbacks) {
      const index = callbacks.indexOf(callback)
      if (index > -1) {
        callbacks.splice(index, 1)
      }
    }
  }

  send(type: WsMessageType, content?: string, data?: unknown): void {
    if (!this.connected || !this.socket || this.socket.readyState !== WebSocket.OPEN) {
      return
    }

    const payload: WsMessage = {
      type,
      meetingId: this.meetingId,
      senderId: this.userId,
      senderName: this.userName,
      senderType: this.userRole,
      content,
      data,
      timestamp: Date.now(),
    }

    this.socket.send(JSON.stringify(payload))
  }

  sendChat(content: string): void {
    this.send('CHAT', content)
  }

  disconnect(notify = true): void {
    if (notify && this.socket && this.socket.readyState === WebSocket.OPEN) {
      this.send('LEAVE')
      this.socket.close()
    } else if (this.socket && this.socket.readyState === WebSocket.OPEN) {
      this.socket.close()
    }
    this.connected = false
    this.socket = null
    this.listeners.clear()
  }

  isConnected(): boolean {
    return this.connected
  }

  private emit(msg: WsMessage): void {
    const callbacks = this.listeners.get(msg.type)
    if (callbacks) {
      callbacks.forEach((cb) => cb(msg))
    }
  }
}
