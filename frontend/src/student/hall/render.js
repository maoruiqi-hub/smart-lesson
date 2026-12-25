import { pose } from './engine'

export function paint(ctx, m, images, scene, player, active, time, elapsed, walking) {
  const {width, height} = m.world
  const {hero} = m
  const {layers} = scene
  const background = images.get(layers.background)
  if (!background) return false
  ctx.drawImage(background,0,0,width,height)

  function glow({x,y,radius,color,pulse}) {
    const r = radius * (pulse ? 1 + .08*Math.sin(time*4) : 1)
    const g = ctx.createRadialGradient(x,y,0,x,y,r)
    g.addColorStop(0,color)
    g.addColorStop(1,'transparent')
    ctx.fillStyle = g
    ctx.fillRect(x-r,y-r,2*r,2*r)
  }
  function shadow({x,y}, shape) {
    if (!shape) return
    ctx.fillStyle = layers.shadowColor
    ctx.beginPath()
    ctx.ellipse(x,y+shape.offsetY,shape.rx,shape.ry,0,0,Math.PI*2)
    ctx.fill()
  }
  function sprite(image,brightness,...args) {
    if (brightness && brightness !== 1) ctx.filter = 'brightness('+brightness+')'
    ctx.drawImage(image,...args)
    ctx.filter = 'none'
  }
  function drawPlayer() {
    let frame = pose(hero,player.dir,walking,elapsed)
    if (!images.has(frame.sheet)) frame = {sheet:hero.spriteSheet,row:hero.directions[player.dir],col:0,bob:0}
    const w = hero.renderWidth, h = hero.renderHeight
    shadow(player,hero.shadow)
    sprite(images.get(frame.sheet),layers.heroBrightness,frame.col*hero.frameWidth,frame.row*hero.frameHeight,
      hero.frameWidth,hero.frameHeight,player.x-w*hero.anchor.x,player.y-h*hero.anchor.y+frame.bob,w,h)
  }
  let drawn = false
  for (const o of scene.objects) {
    if (!drawn && o.layer !== 'wall' && player.y < o.zBaselineY) { drawPlayer(); drawn = true }
    const {sprite:s, renderWidth:w, renderHeight:h} = o
    if (o === active && s.highlightGlow) glow(s.highlightGlow)
    if (s.type === 'baked') continue
    const image = (o === active && images.get(s.highlight)) || images.get(s.idle)
    if (!image) continue
    shadow(o,o.shadow)
    if (o.lightGlow) glow(o.lightGlow)
    const x = o.x-w*o.anchor.x, y = o.y-h*o.anchor.y
    if (s.type === 'sheet') {
      const col = Math.floor(time*s.fps) % s.frames
      ctx.drawImage(image,col*s.frameWidth,0,s.frameWidth,s.frameHeight,x,y,w,h)
    } else sprite(image,layers.entityBrightness,x,y,w,h)
    if (scene.theme === 'night' && o.nightLightGlow) glow(o.nightLightGlow)
  }
  if (!drawn) drawPlayer()
  const front = images.get(layers.foreground)
  if (front) ctx.drawImage(front,0,0,width,height)
  return true
}
