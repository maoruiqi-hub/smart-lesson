import { ref, onBeforeUnmount, type Ref } from 'vue'

export interface WebRTCClient {
  on(type: string, callback: (msg: any) => void): void
  send(type: string, content?: string, data?: unknown): void
}

export function useWebRTC(chatClient: Ref<WebRTCClient | null>, _isInitiator: boolean) {
  const localStream = ref<MediaStream | null>(null)
  const remoteStream = ref<MediaStream | null>(null)
  const isConnected = ref(false)
  const videoEnabled = ref(true)
  const audioEnabled = ref(true)
  const error = ref<string | null>(null)

  let peerConnection: RTCPeerConnection | null = null
  let pendingIceCandidates: RTCIceCandidateInit[] = []
  let offerInProgress = false

  const rtcConfig: RTCConfiguration = {
    iceServers: [
      { urls: 'stun:stun.l.google.com:19302' },
      ...(import.meta.env.VITE_TURN_URL
        ? [{
            urls: import.meta.env.VITE_TURN_URL,
            username: import.meta.env.VITE_TURN_USERNAME,
            credential: import.meta.env.VITE_TURN_CREDENTIAL,
          }]
        : []),
    ],
  }

  async function startLocalStream(): Promise<void> {
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: true,
        audio: true,
      })
      localStream.value = stream
      videoEnabled.value = true
      audioEnabled.value = true
      addLocalTracks()
    } catch (e) {
      error.value = '无法访问摄像头或麦克风'
      console.error('Failed to get local stream:', e)
    }
  }

  function setupSignalingListeners(): void {
    const client = chatClient.value
    if (!client) return

    client.on('OFFER', async (msg) => {
      if (!peerConnection) createPeerConnection()
      try {
        await peerConnection!.setRemoteDescription(new RTCSessionDescription(msg.data as RTCSessionDescriptionInit))
        await flushPendingIceCandidates()
        const answer = await peerConnection!.createAnswer()
        await peerConnection!.setLocalDescription(answer)
        chatClient.value?.send('ANSWER', undefined, answer)
      } catch (e) {
        console.error('Error handling offer:', e)
      }
    })

    client.on('ANSWER', async (msg) => {
      if (peerConnection) {
        try {
          await peerConnection.setRemoteDescription(new RTCSessionDescription(msg.data as RTCSessionDescriptionInit))
          await flushPendingIceCandidates()
        } catch (e) {
          console.error('Error handling answer:', e)
        }
      }
    })

    client.on('ICE_CANDIDATE', async (msg) => {
      if (!msg.data) return
      if (!peerConnection) {
        createPeerConnection()
      }

      const candidate = msg.data as RTCIceCandidateInit
      if (!peerConnection?.remoteDescription) {
        pendingIceCandidates.push(candidate)
        return
      }

      try {
        await peerConnection.addIceCandidate(new RTCIceCandidate(candidate))
      } catch (e) {
        console.error('Error adding ICE candidate:', e)
      }
    })
  }

  function createPeerConnection(): void {
    if (peerConnection) {
      addLocalTracks()
      return
    }

    peerConnection = new RTCPeerConnection(rtcConfig)

    peerConnection.onicecandidate = (event) => {
      if (event.candidate) {
        chatClient.value?.send('ICE_CANDIDATE', undefined, event.candidate)
      }
    }

    peerConnection.ontrack = (event) => {
      remoteStream.value = event.streams[0]
      isConnected.value = true
    }

    peerConnection.onconnectionstatechange = () => {
      if (!peerConnection) return

      if (peerConnection.connectionState === 'connected') {
        isConnected.value = true
        error.value = null
      }

      if (peerConnection.connectionState === 'disconnected' || peerConnection.connectionState === 'failed') {
        isConnected.value = false
        remoteStream.value = null
        error.value = peerConnection.connectionState === 'failed'
          ? '视频连接失败，请确认双方网络可互通，跨网络访问需要 TURN 中继'
          : '对方视频连接已断开'
      }
    }

    addLocalTracks()
  }

  function addLocalTracks(): void {
    if (!peerConnection || !localStream.value) return

    const senderTrackIds = new Set(
      peerConnection.getSenders()
        .map((sender) => sender.track?.id)
        .filter(Boolean),
    )

    localStream.value.getTracks().forEach((track) => {
      if (!senderTrackIds.has(track.id)) {
        peerConnection!.addTrack(track, localStream.value!)
      }
    })
  }

  async function call(): Promise<void> {
    if (!chatClient.value || !localStream.value) return
    createPeerConnection()
    if (!peerConnection || peerConnection.signalingState !== 'stable' || offerInProgress) return

    try {
      offerInProgress = true
      const offer = await peerConnection!.createOffer()
      await peerConnection!.setLocalDescription(offer)
      chatClient.value.send('OFFER', undefined, offer)
    } catch (e) {
      console.error('Error creating offer:', e)
    } finally {
      offerInProgress = false
    }
  }

  async function flushPendingIceCandidates(): Promise<void> {
    if (!peerConnection || !peerConnection.remoteDescription || pendingIceCandidates.length === 0) return

    const candidates = [...pendingIceCandidates]
    pendingIceCandidates = []
    for (const candidate of candidates) {
      try {
        await peerConnection.addIceCandidate(new RTCIceCandidate(candidate))
      } catch (e) {
        console.error('Error adding pending ICE candidate:', e)
      }
    }
  }

  function toggleVideo(): void {
    if (localStream.value) {
      const videoTrack = localStream.value.getVideoTracks()[0]
      if (videoTrack) {
        videoTrack.enabled = !videoTrack.enabled
        videoEnabled.value = videoTrack.enabled
      }
    }
  }

  function toggleAudio(): void {
    if (localStream.value) {
      const audioTrack = localStream.value.getAudioTracks()[0]
      if (audioTrack) {
        audioTrack.enabled = !audioTrack.enabled
        audioEnabled.value = audioTrack.enabled
      }
    }
  }

  function hangUp(): void {
    if (peerConnection) {
      peerConnection.close()
      peerConnection = null
    }
    pendingIceCandidates = []
    offerInProgress = false
    if (localStream.value) {
      localStream.value.getTracks().forEach((track) => track.stop())
      localStream.value = null
    }
    remoteStream.value = null
    isConnected.value = false
  }

  onBeforeUnmount(() => {
    hangUp()
  })

  return {
    localStream,
    remoteStream,
    isConnected,
    videoEnabled,
    audioEnabled,
    error,
    startLocalStream,
    setupSignalingListeners,
    createOffer: call,
    call,
    toggleVideo,
    toggleAudio,
    hangUp,
  }
}
