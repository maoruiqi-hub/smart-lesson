import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { QaChatClient, type WsMessage } from '../src/api/qaChat'

class FakeWebSocket {
  static OPEN = 1
  static CLOSED = 3

  readyState = FakeWebSocket.CLOSED
  onopen: ((event: Event) => void) | null = null
  onmessage: ((event: MessageEvent) => void) | null = null
  onerror: ((event: Event) => void) | null = null
  onclose: ((event: CloseEvent) => void) | null = null
  send = vi.fn()
  close = vi.fn(() => {
    this.readyState = FakeWebSocket.CLOSED
    this.onclose?.(new CloseEvent('close'))
  })

  constructor(public url: string) {
    sockets.push(this)
  }
}

let sockets: FakeWebSocket[] = []

function open(socket: FakeWebSocket) {
  socket.readyState = FakeWebSocket.OPEN
  socket.onopen?.(new Event('open'))
}

describe('QaChatClient', () => {
  beforeEach(() => {
    sockets = []
    vi.stubGlobal('WebSocket', FakeWebSocket)
  })

  afterEach(() => {
    vi.unstubAllEnvs()
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('connects, sends messages, emits callbacks and disconnects', async () => {
    const client = new QaChatClient(10, 5, 'STUDENT', 'Alice')
    client.sendChat('before-connect')

    const connected = client.connect()
    expect(sockets[0].url).toContain('/ws/qa')
    open(sockets[0])
    await connected

    expect(client.isConnected()).toBe(true)
    expect(sockets[0].send).toHaveBeenCalledWith(expect.stringContaining('"type":"JOIN"'))

    const callback = vi.fn()
    client.on('CHAT', callback)
    const message: WsMessage = {
      type: 'CHAT',
      meetingId: 10,
      senderId: 6,
      senderName: 'Bob',
      senderType: 'TEACHER',
      content: 'hello',
      timestamp: Date.now(),
    }
    sockets[0].onmessage?.({ data: JSON.stringify(message) } as MessageEvent)
    expect(callback).toHaveBeenCalledWith(message)

    client.off('CHAT', callback)
    sockets[0].onmessage?.({ data: JSON.stringify(message) } as MessageEvent)
    expect(callback).toHaveBeenCalledTimes(1)

    await client.connect()
    expect(sockets).toHaveLength(1)

    client.sendChat('reply')
    expect(sockets[0].send).toHaveBeenLastCalledWith(expect.stringContaining('"content":"reply"'))

    client.disconnect()
    expect(client.isConnected()).toBe(false)
    expect(sockets[0].close).toHaveBeenCalledOnce()
  })

  it('rejects connection errors and ignores malformed messages', async () => {
    const client = new QaChatClient(10, 5, 'STUDENT', 'Alice')
    const failed = client.connect()
    sockets[0].onerror?.(new Event('error'))
    await expect(failed).rejects.toThrow()

    const consoleError = vi.spyOn(console, 'error').mockImplementation(() => undefined)
    const secondClient = new QaChatClient(10, 5, 'STUDENT', 'Alice')
    const connected = secondClient.connect()
    open(sockets[1])
    await connected
    sockets[1].onmessage?.({ data: '{bad-json' } as MessageEvent)
    expect(consoleError).toHaveBeenCalled()

    sockets[1].onclose?.(new CloseEvent('close'))
    expect(secondClient.isConnected()).toBe(false)
  })

  it('resolves websocket urls from configured http and https api bases', async () => {
    vi.stubEnv('VITE_API_BASE_URL', 'https://api.example.com/base/')
    const httpsClient = new QaChatClient(10, 5, 'STUDENT', 'Alice')
    const httpsConnected = httpsClient.connect()
    expect(sockets[0].url).toBe('wss://api.example.com/base/ws/qa')
    open(sockets[0])
    await httpsConnected
    httpsClient.disconnect()

    vi.stubEnv('VITE_API_BASE_URL', 'http://api.example.com/base/')
    const httpClient = new QaChatClient(10, 5, 'STUDENT', 'Alice')
    const httpConnected = httpClient.connect()
    expect(sockets[1].url).toBe('ws://api.example.com/base/ws/qa')
    open(sockets[1])
    await httpConnected
  })

  it('[boundary] ignores missing listeners and unknown callback removal', async () => {
    const client = new QaChatClient(10, 5, 'STUDENT', 'Alice')
    const first = vi.fn()
    const second = vi.fn()
    const unknown = vi.fn()
    client.on('CHAT', first)
    client.on('CHAT', second)
    client.off('CHAT', unknown)
    client.off('MESSAGE', unknown)

    const connected = client.connect()
    open(sockets[0])
    await connected

    const message: WsMessage = {
      type: 'CHAT',
      meetingId: 10,
      senderId: 6,
      senderName: 'Bob',
      senderType: 'TEACHER',
      content: 'hello',
      timestamp: Date.now(),
    }
    sockets[0].onmessage?.({ data: JSON.stringify(message) } as MessageEvent)

    expect(first).toHaveBeenCalledWith(message)
    expect(second).toHaveBeenCalledWith(message)

    sockets[0].onmessage?.({ data: JSON.stringify({ ...message, type: 'MESSAGE' }) } as MessageEvent)
    expect(unknown).not.toHaveBeenCalled()
  })

  it('[boundary] skips sends when socket is not open and disconnects safely without socket', async () => {
    const idleClient = new QaChatClient(10, 5, 'STUDENT', 'Alice')
    idleClient.disconnect()
    expect(idleClient.isConnected()).toBe(false)

    const client = new QaChatClient(10, 5, 'STUDENT', 'Alice')
    const connected = client.connect()
    open(sockets[0])
    await connected

    sockets[0].readyState = FakeWebSocket.CLOSED
    client.sendChat('after-close')

    expect(sockets[0].send).not.toHaveBeenLastCalledWith(expect.stringContaining('after-close'))
  })
})
