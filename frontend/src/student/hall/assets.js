import { validHall } from './engine'

// Scan the parent so the application also builds before the art directory exists.
function bundledFiles() {
  if (typeof __webpack_require__ === 'undefined') return {}
  const files = require.context('./', true, /^\.\/art\/(hallManifest\.json|[a-z0-9-]+\.(png|webp))$/)
  return Object.fromEntries(files.keys().map(key => {
    const module = files(key)
    return [key.slice('./art/'.length), module.default || module]
  }))
}
const assets = bundledFiles()
export const asset = name => Object.hasOwn(assets, name) ? assets[name] : null
const manifest = asset('hallManifest.json')
export const hall = validHall(manifest) ? manifest : null

export async function loadImages(m) {
  const names = new Set([m.hero.spriteSheet, ...Object.values(m.hero.animations).map(clip => clip.sheet)])
  for (const layer of Object.values(m.layers.themes)) {
    names.add(layer.background)
    names.add(layer.foreground)
  }
  for (const {sprite} of [...m.entities, ...(m.decorations || [])]) {
    names.add(sprite.idle)
    names.add(sprite.highlight)
  }
  const images = new Map()
  await Promise.all([...names].filter(asset).map(async name => {
    const image = new Image()
    image.src = asset(name)
    try { await image.decode(); images.set(name, image) } catch { /* Optional layers can be absent. */ }
  }))
  return images
}
