export const readVideoDurationSeconds = (file: File): Promise<number | undefined> => new Promise((resolve) => {
  const video = document.createElement('video')
  const objectUrl = URL.createObjectURL(file)
  const cleanup = () => {
    URL.revokeObjectURL(objectUrl)
    video.removeAttribute('src')
    video.load()
  }
  video.preload = 'metadata'
  video.onloadedmetadata = () => {
    const duration = Number.isFinite(video.duration) ? Math.ceil(video.duration) : undefined
    cleanup()
    resolve(duration && duration > 0 ? duration : undefined)
  }
  video.onerror = () => {
    cleanup()
    resolve(undefined)
  }
  video.src = objectUrl
})
