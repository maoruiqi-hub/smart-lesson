export const targets = {
  'gate-tower': 'map', 'board-graph': 'graph', 'board-tasks': 'tasks',
  'shelf-resources': 'resources', 'dummy-mistakes': 'mistakes', 'wall-achievements': 'achievements'
}

export function themeAt({ dayStartHour, nightStartHour, defaultTheme }, hour) {
  if (!Number.isFinite(hour) || dayStartHour === nightStartHour) return defaultTheme
  const day = dayStartHour < nightStartHour
    ? hour >= dayStartHour && hour < nightStartHour
    : hour >= dayStartHour || hour < nightStartHour
  return day ? 'day' : 'night'
}

const inside = (x, y, r) => x >= r.x && x <= r.x+r.w && y >= r.y && y <= r.y+r.h
export function nearby(point, entities) {
  let best = null, distance = Infinity
  for (const entity of entities) {
    if (!inside(point.x, point.y, entity.interactZone)) continue
    const z = entity.interactZone
    const d = Math.hypot(point.x - z.x - z.w/2, point.y - z.y - z.h/2)
    if (d < distance) { best = entity; distance = d }
  }
  return best
}

export function sceneFor(manifest, theme) {
  const { world, hero, entities, decorations = [] } = manifest
  const objects = [...entities, ...decorations.filter(d => !d.visibleIn || d.visibleIn.includes(theme))]
    .sort((a,b) => Number(b.layer === "wall") - Number(a.layer === "wall") || a.zBaselineY - b.zBaselineY)
  const solids = [...(world.colliders || []), ...objects.map(o => o.collider).filter(Boolean)]
  const {offsetX, offsetY, w, h} = hero.footHitbox
  function canStand(point) {
    const x = point.x + offsetX, y = point.y + offsetY
    return inside(x,y,world.walkBounds) && inside(x+w,y+h,world.walkBounds) &&
      !solids.some(r => x < r.x+r.w && x+w > r.x && y < r.y+r.h && y+h > r.y)
  }
  return { objects, canStand, theme, layers: manifest.layers.themes[theme] }
}

// Axis separation lets the player slide along walls. Short steps prevent tunnelling.
export function move(player, dx, dy, canStand) {
  const steps = Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)))
  if (!steps) return false
  const { x, y } = player
  for (let i=0; i<steps; i++) {
    const nextX = player.x + dx/steps
    const nextY = player.y + dy/steps
    if (dx && canStand({x:nextX, y:player.y})) player.x = nextX
    if (dy && canStand({x:player.x, y:nextY})) player.y = nextY
  }
  // Face along the actual slide. When fully blocked, still turn toward the input.
  const moved = x !== player.x || y !== player.y
  const vx = moved ? player.x - x : dx
  const vy = moved ? player.y - y : dy
  const horizontal = vx < 0 ? 'left' : 'right'
  const vertical = vy < 0 ? 'up' : 'down'
  const difference = Math.abs(vx) - Math.abs(vy)
  // Equal keyboard steps may differ slightly after floating-point addition.
  if (vx && vy && Math.abs(difference) < 1e-8) {
    player.dir = player.dir === vertical ? vertical : horizontal
  } else {
    player.dir = difference > 0 ? horizontal : vertical
  }
  return moved
}

export function pose(hero, dir, walking, seconds) {
  const front = !walking && dir === 'down'
  const clip = hero.animations[walking ? 'walk' : front ? 'idleFront' : 'idleOther']
  const index = clip.frames ? Math.floor(seconds * clip.fps) % clip.frames.length : 0
  return {
    sheet: clip.sheet || hero.spriteSheet,
    row: front ? 0 : hero.directions[dir],
    col: clip.frames?.[index] ?? clip.frameCol,
    bob: clip.stepBobY?.[index] ?? (clip.breatheOffsetY || 0) * Math.sin(seconds * Math.PI)
  }
}

export function validHall(m) {
  try {
    if (!m.schemaVersion.startsWith('1.2.') || !m.timeOfDay || !(m.world.width > 0 && m.world.height > 0)) return false
    if (!Object.keys(targets).every(id => m.entities.some(e =>
      e.id === id && e.interactZone && e.labelPoint && (e.sprite.idle || e.sprite.type === "baked") && e.target.action === targets[id] &&
      e.target.kind === (targets[id] === 'achievements' ? 'modal' : 'route')))) return false
    for (const dir of ['up','down','left','right']) {
      for (const walk of [true,false]) {
        const frame = pose(m.hero, dir, walk, 0)
        if (!Number.isInteger(frame.col) || !Number.isInteger(frame.row)) return false
      }
    }
    return m.entities.length === 6 && ['day','night'].every(theme => {
      const scene = sceneFor(m, theme)
      return scene.layers.background && scene.canStand(m.world.spawn)
    })
  } catch { return false }
}

// Cover the viewport at a single scale. Keep the north wall visible until
// the player reaches the lower part of a wide screen.
export function cameraFor(world, player, width, height) {
  const scale = Math.max(width/world.width, height/world.height)
  const w = world.width*scale, h = world.height*scale
  const x = Math.max(0, Math.min(w-width, player.x*scale-width/2))
  const y = Math.max(0, Math.min(h-height, player.y*scale-height*.8))
  return { width:w, height:h, x, y }
}
