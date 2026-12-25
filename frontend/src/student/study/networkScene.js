import { project } from './learningNetwork'

const tau = 2 * Math.PI
const noise = (i) => {
  const v = Math.sin(i * 438.33 + 341) * 46872.38
  return v - Math.floor(v)
}
const particles = Array.from({ length: 1200 }, (_, i) => {
  const angle = i * 2.399963,
    r = Math.sqrt(noise(i)) * 1.5
  return [r * Math.cos(angle), noise(i + 1300) * 0.62 - 0.31, r * Math.sin(angle)]
})
// Fibonacci sampling gives an evenly tessellated surface without visible poles.
function sphere(count) {
  const points = Array.from({ length: count }, (_, i) => {
    const y = 1 - ((i + 0.5) * 2) / count,
      r = Math.sqrt(1 - y * y),
      a = i * 2.399963
    return [Math.cos(a) * r, y, Math.sin(a) * r]
  })
  const lines = []
  for (let i = 0; i < count; i++)
    for (let j = i + 1; j < count; j++) {
      const p = points[i],
        q = points[j]
      if (Math.hypot(p[0] - q[0], p[1] - q[1], p[2] - q[2]) < 4.28 / Math.sqrt(count)) lines.push([i, j])
    }
  return { points, lines }
}
const main = sphere(140),
  satellite = sphere(56)
function glow(c, x, y, r, color, opacity) {
  const g = c.createRadialGradient(x, y, 0, x, y, r)
  g.addColorStop(0, color)
  g.addColorStop(1, color + '00')
  c.fillStyle = g
  c.globalAlpha = opacity
  c.fillRect(x - r, y - r, 2 * r, 2 * r)
}
function mesh(c, p, angle, tilt, selected, opacity) {
  const r = p.radius,
    color = p.color
  c.save()
  c.translate(p.x, p.y)
  const model = selected ? main : satellite
  const cs = Math.cos(angle),
    sn = Math.sin(angle),
    ct = Math.cos(tilt),
    st = Math.sin(tilt)
  const vertices = model.points.map(([x, y, z]) => {
    const rz = z * cs - x * sn,
      depth = rz * ct + y * st
    const k = r / (1 - depth * 0.1)
    return [(x * cs + z * sn) * k, (y * ct - rz * st) * k, depth]
  })
  c.globalAlpha = opacity * 0.85
  c.fillStyle = '#071827'
  c.beginPath()
  c.arc(0, 0, r, 0, tau)
  c.fill()
  glow(c, 0, 0, r * 2.6, color, opacity * 0.42)
  c.strokeStyle = color
  for (let k = 0; k < 2; k++) {
    c.beginPath()
    for (const [i, j] of model.lines) {
      const a = vertices[i],
        b = vertices[j]
      if (a[2] + b[2] > 0 !== !!k) continue
      c.moveTo(a[0], a[1])
      c.lineTo(b[0], b[1])
    }
    c.globalAlpha = (k ? 0.9 : 0.35) * opacity
    c.lineWidth = selected ? 0.9 : 0.75
    c.stroke()
  }
  c.fillStyle = '#f4ffff'
  c.globalAlpha = opacity
  for (const [x, y, z] of vertices) if (z > -0.1) c.fillRect(x - 0.7, y - 0.7, 1.4, 1.4)
  c.globalAlpha = opacity * 0.82
  c.lineWidth = 1
  c.beginPath()
  c.arc(0, 0, r, 0, tau)
  c.stroke()
  if (selected) {
    c.save()
    c.rotate(angle * 0.25)
    for (let i = 0; i < 60; i++) {
      c.rotate(tau / 60)
      c.beginPath()
      c.moveTo(r + 6, 0)
      c.lineTo(r + (i % 5 ? 8 : 13), 0)
      c.globalAlpha = (i % 5 ? 0.54 : 0.96) * opacity
      c.stroke()
    }
    c.restore()
  }
  c.restore()
}

// The orbital grid is a coordinate reference only; all selectable edges come from the course.
export function drawField(canvas, camera, nodes, active, neighbours, time) {
  const c = canvas.getContext('2d')
  if (!c) return
  const { width: w, height: h } = camera
  const ratio = Math.min(window.devicePixelRatio || 1, 2)
  if (canvas.width !== Math.round(w * ratio) || canvas.height !== Math.round(h * ratio)) {
    canvas.width = Math.round(w * ratio)
    canvas.height = Math.round(h * ratio)
  }
  c.setTransform(ratio, 0, 0, ratio, 0, 0)
  c.clearRect(0, 0, w, h)
  const size = Math.min(w * 0.43, h * 0.69, 420)
  const gridCamera = { ...camera, pitch: camera.pitch + 0.36, scale: Math.sqrt(camera.scale) }
  const pos = (x, y, z) => project(x * size, y * size, z * size, gridCamera)
  c.lineWidth = 0.7
  c.strokeStyle = '#ffe3a3'
  for (let j = 0; j < 8; j++) {
    c.globalAlpha = j % 3 === 0 ? 0.24 : 0.098
    c.setLineDash(j % 2 ? [2, 5] : [])
    c.beginPath()
    for (let i = 0; i <= 160; i++) {
      const t = (tau * i) / 160,
        rad = 0.24 + j * 0.15
      const v = pos(Math.cos(t) * rad, 0.13, Math.sin(t) * rad)
      if (!i) c.moveTo(v.x, v.y)
      else c.lineTo(v.x, v.y)
    }
    c.stroke()
  }
  c.setLineDash([])
  c.globalAlpha = 0.13
  c.beginPath()
  for (let i = 0; i < 48; i++) {
    const t = (tau * i) / 48
    const a = pos(Math.cos(t) * 0.1, 0.13, Math.sin(t) * 0.1),
      b = pos(Math.cos(t) * 1.34, 0.13, Math.sin(t) * 1.34)
    c.moveTo(a.x, a.y)
    c.lineTo(b.x, b.y)
  }
  c.stroke()
  c.fillStyle = '#ffe8aa'
  for (let i = 0; i < particles.length; i++) {
    const p = pos(...particles[i])
    c.globalAlpha = (i % 17 === 0 ? 0.71 : 0.22) * Math.min(1, p.k)
    const d = Math.min(2.1, p.k * (i % 17 === 0 ? 1.6 : 0.92))
    c.fillRect(p.x, p.y, d, d)
  }
  for (const p of nodes) {
    const selected = active === p.id
    const opacity = selected || neighbours.has(p.id) ? 1 : 0.62
    if (p.type === 'knowledge')
      mesh(c, p, time * 0.00022 + camera.yaw + p.x * 0.002, camera.pitch + 0.4, selected, opacity)
    else {
      const r = p.radius
      glow(c, p.x, p.y, r * 3.9, p.color, 0.34 * opacity)
      c.save()
      c.translate(p.x, p.y)
      const sides = { resource: 4, skill: 6, task: 4, drill: 3, error: 8 }[p.type] || 5
      if (p.type === 'task') c.rotate(Math.PI / 4)
      c.lineWidth = 1.3
      c.strokeStyle = p.color
      c.globalAlpha = opacity
      c.beginPath()
      for (let i = 0; i <= sides; i++)
        c.lineTo(Math.sin((i * tau) / sides) * r, -Math.cos((i * tau) / sides) * r)
      c.closePath()
      c.fillStyle = '#091421'
      c.fill()
      c.stroke()
      c.fillStyle = p.color
      c.beginPath()
      c.arc(0, 0, 2.5, 0, tau)
      c.fill()
      if (selected) {
        c.beginPath()
        c.arc(0, 0, r + 6, 0, tau)
        c.stroke()
      }
      c.restore()
    }
  }
  c.globalAlpha = 1
}
