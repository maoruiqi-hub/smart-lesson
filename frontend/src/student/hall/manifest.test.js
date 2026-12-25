import { existsSync, readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { expect, it } from 'vitest'
import { validHall, sceneFor, nearby } from './engine'
import { badgeList } from './badges'

const directory = resolve('src/student/hall/art')
const manifestPath = resolve(directory, 'hallManifest.json')

// Runs against the delivered files without maintaining a second manifest.
it('美术联调：清单、切帧、文件与昼夜热区', () => {
  const m = JSON.parse(readFileSync(manifestPath, 'utf8'))
  expect(validHall(m)).toBe(true)
  function check(name, width, height) {
    expect(name).toMatch(/^[a-z0-9-]+\.(png|webp)$/)
    const path = resolve(directory,name)
    expect(existsSync(path),name).toBe(true)
    if (width) {
      const png = readFileSync(path)
      expect([png.readUInt32BE(16),png.readUInt32BE(20)],name).toEqual([width,height])
    }
  }
  check(m.hero.spriteSheet, m.hero.frameWidth*4, m.hero.frameHeight*4)
  check(m.hero.idleFrontSheet,m.hero.frameWidth*(Math.max(...m.hero.animations.idleFront.frames)+1),m.hero.frameHeight)
  for (const {sprite} of [...m.entities,...(m.decorations || [])]) {
    if (sprite.type === "baked") continue
    const frameSize = sprite.type === 'sheet' ? [sprite.frameWidth*sprite.frames,sprite.frameHeight] : []
    check(sprite.idle,...frameSize)
    if (sprite.highlight) check(sprite.highlight,...frameSize)
  }
  check(m.badges.lockedIcon,m.badges.iconSize,m.badges.iconSize)
  for (const {code} of badgeList([])) check(m.badges.items[code],m.badges.iconSize,m.badges.iconSize)
  for (const theme of ['day','night']) {
    const {layers,canStand} = sceneFor(m,theme)
    check(layers.background)
    if (layers.foreground) check(layers.foreground)
    for (const e of m.entities) {
      const zone = e.interactZone
      let usable = false
      for (let y=zone.y; !usable && y<=zone.y+zone.h; y++) {
        for (let x=zone.x; x<=zone.x+zone.w; x++) {
          if (canStand({x,y}) && nearby({x,y},m.entities) === e) {
            usable = true
            break
          }
        }
      }
      expect(usable,theme+' / '+e.id).toBe(true)
    }
  }
})
