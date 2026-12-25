import { onBeforeUnmount, ref } from 'vue'
import { getStudentId } from '../../utils/authContext'
import { logBatch, uid, stored } from './api'

// Keep only short-lived, unconfirmed batches in this tab. Never replay another user's events.
const prefix = 'study-playback:'
export function useStudyPlayback({ courseCode, kind, id, recId, startSec, endSec, onProgress }) {
  const student = getStudentId(),
    sessionId = uid()
  const key = prefix + JSON.stringify([student, courseCode])
  const base = { courseCode, kind, id, sessionId, recId: recId || undefined }
  const video = ref(),
    warning = ref(''),
    reached = ref(false),
    opened = ref(false)
  const start = Number(startSec),
    end = Number(endSec)
  let pauseAtEnd = false
  const validClip = v => Number.isFinite(start) && start >= 0 && end > start && end <= v.duration
  let active = null,
    readSince = null,
    disposed = false
  let chain = Promise.resolve()
  function store(rows) {
    try {
      if (rows.length) sessionStorage.setItem(key, JSON.stringify(rows.slice(-100)))
      else sessionStorage.removeItem(key)
    } catch {}
  }
  function queued() {
    return (stored(key) || []).filter((row) => Date.now() - row.created < 3600000)
  }
  function sync() {
    chain = chain.then(async () => {
      if (getStudentId() !== student) {
        store([])
        return
      }
      for (const row of queued()) {
        if (getStudentId() !== student) break
        try {
          const result = await logBatch(row.batch)
          if (!disposed && row.batch.sessionId === sessionId) {
            warning.value = ''
            onProgress?.(result, row.batch.events[0].type)
          }
        } catch (e) {
          if (![400, 403, 404, 409].includes(e.code)) {
            warning.value = '进度暂未同步，网络恢复后将重试。'
            break
          }
          warning.value = e.message
        }
        store(queued().filter((x) => x.batch.events[0].eventId !== row.batch.events[0].eventId))
      }
    })
    return chain
  }
  function send(type, attrs = {}) {
    if (getStudentId() !== student) return
    const event = { type, eventId: uid(), at: new Date().toISOString(), ...attrs }
    store([...queued(), { created: Date.now(), batch: { ...base, events: [event] } }])
    return sync()
  }
  function metadata() {
    const v = video.value
    if (!v) return
    reached.value = false
    pauseAtEnd = validClip(v)
    // A resume link supplies only a start. An invalid clip must not send the student to an unrelated moment.
    if (pauseAtEnd || (endSec == null && Number.isFinite(start) && start >= 0 && start < v.duration)) {
      v.currentTime = start
    }
  }
  function begin() {
    const v = video.value
    if (v && !active && !document.hidden && !v.paused && !v.seeking && !v.ended && v.readyState >= 2) {
      active = { from: v.currentTime, time: performance.now(), rate: v.playbackRate, position: v.currentTime }
    }
  }
  function close(seeking = false) {
    if (!active) return
    const a = active
    active = null
    const toSec = seeking ? a.position : video.value?.currentTime ?? a.position
    const activeMs = Math.round(performance.now() - a.time)
    if (activeMs > 0 && toSec > a.from && Math.abs(toSec - a.from - (activeMs * a.rate) / 1000) <= 2)
      send('play_span', { fromSec: a.from, toSec, activeMs, rate: a.rate })
  }
  function tick() {
    const v = video.value
    if (!v || v.seeking) return
    if (active) active.position = v.currentTime
    if (pauseAtEnd && v.currentTime >= end && !v.paused && !v.ended) {
      // Pause only on the first natural crossing, not on a seek or on continuing the full lesson.
      pauseAtEnd = false
      reached.value = true
      v.pause()
    }
  }
  const handlers = {
    loadedmetadata: metadata,
    playing: () => {
      reached.value = false
      begin()
    },
    timeupdate: tick,
    pause: () => close(),
    seeking: () => close(true),
    seeked: () => {
      const v = video.value
      reached.value = false
      pauseAtEnd = Boolean(v && validClip(v) && v.currentTime >= start && v.currentTime < end)
      begin()
    },
    waiting: () => close(),
    ratechange: () => {
      close()
      begin()
    },
    ended: () => {
      close()
      reached.value = true
    },
  }
  function open() {
    if (!opened.value) {
      opened.value = true
      send('open')
    }
    if (!document.hidden && readSince == null) readSince = performance.now()
  }
  function read() {
    if (readSince == null) return
    const activeMs = Math.round(performance.now() - readSince)
    readSince = null
    if (activeMs > 0) send('read_span', { activeMs })
  }
  function visibility() {
    if (document.hidden) {
      close()
      read()
    } else {
      begin()
      if (opened.value) open()
    }
  }
  const timer = setInterval(() => {
    if (active) {
      close()
      begin()
    }
    if (readSince != null) {
      read()
      open()
    }
    if (queued().length) sync()
  }, 15000)
  function leave() {
    close()
    read()
  }
  function checkUser() {
    if (student !== getStudentId()) {
      store([])
      clearInterval(timer)
    }
  }
  document.addEventListener('visibilitychange', visibility)
  window.addEventListener('pagehide', leave)
  window.addEventListener('online', sync)
  window.addEventListener('storage', checkUser)
  sync()
  onBeforeUnmount(() => {
    disposed = true
    clearInterval(timer)
    leave()
    checkUser()
    document.removeEventListener('visibilitychange', visibility)
    window.removeEventListener('pagehide', leave)
    window.removeEventListener('online', sync)
    window.removeEventListener('storage', checkUser)
  })
  return {
    video,
    handlers,
    warning,
    reached,
    opened,
    open,
    download: () => send('download'),
    finish: () => {
      read()
      return send('finish_reading')
    },
  }
}
