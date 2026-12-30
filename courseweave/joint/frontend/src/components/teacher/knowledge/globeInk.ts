// Render both hemispheres at different intensities. Visible label anchors,
// route marks, and pointer targets share the same projected coordinates.
import { project, type Polar } from './sphere'

type Point = { x:number; y:number; z:number }
type Star = Polar & { group:number; node:{ id:number; nodeName:string } }
type Edge = { a:number; b:number; prior:boolean }
type Hit = { id:number; x:number; y:number; w:number }
type Frame = {
  width:number; height:number; scale:number; lon:number; lat:number
  stars:Star[]; links:Edge[]; selected?:number; hover?:number; pulse:number
}
const pigments = ['#8fe0e5','#aabaff','#a0ccff','#9ce6c7','#ccc0fa','#86bdf8']
const gold='#ffda93'
const ice='#8bf0e6'
const tau=Math.PI*2
const smooth=(t:number)=>t*t*(3-2*t)

function arc(ctx:CanvasRenderingContext2D,x:number,y:number,r:number) {
  ctx.beginPath()
  ctx.arc(x,y,r,0,tau)
}

function atmosphere(ctx:CanvasRenderingContext2D,cx:number,cy:number,r:number) {
  ctx.save()
  ctx.translate(cx,cy)
  ctx.scale(r,r)
  const air=ctx.createRadialGradient(0,0,.78,0,0,1.22)
  air.addColorStop(0,'#368ad800')
  air.addColorStop(.3,'#398bd90d')
  air.addColorStop(.47,'#418feb30')
  air.addColorStop(.5,'#73cfff47')
  air.addColorStop(.57,'#3a8ae820')
  air.addColorStop(.77,'#3371bc09')
  air.addColorStop(1,'#356fa800')
  ctx.fillStyle=air
  ctx.fillRect(-1.22,-1.22,2.44,2.44)
  const night=ctx.createRadialGradient(-.42,-.51,.04,0,0,1.03)
  night.addColorStop(0,'#183c58')
  night.addColorStop(.42,'#112e4a')
  night.addColorStop(.8,'#0a2038')
  night.addColorStop(.97,'#091e35')
  night.addColorStop(1,'#0d2944')
  arc(ctx,0,0,1)
  ctx.fillStyle=night
  ctx.fill()
  const rim=ctx.createRadialGradient(0,0,.75,0,0,1)
  rim.addColorStop(0,'#499bf900')
  rim.addColorStop(.62,'#50a5f50c')
  rim.addColorStop(.9,'#51bafa31')
  rim.addColorStop(.985,'#79cafa55')
  rim.addColorStop(1,'#93e1ff82')
  ctx.fillStyle=rim
  ctx.fill()
  const light=ctx.createLinearGradient(-.3,-1,.3,1)
  light.addColorStop(0,'#b5e6fb')
  light.addColorStop(.29,'#70c4f578')
  light.addColorStop(.68,'#70c4f530')
  light.addColorStop(1,'#93cfffac')
  ctx.lineWidth=.85/r
  ctx.strokeStyle=light
  ctx.stroke()
  ctx.restore()
}

// Trace the graticule in the same camera space as the nodes. Only the near
// side is drawn. The lines converge as the teacher tilts the globe.
function grid(ctx:CanvasRenderingContext2D,cx:number,cy:number,r:number,lat:number,lon:number){
  const sin=Math.sin(lat),cos=Math.cos(lat)
  const step=Math.PI/12
  ctx.beginPath()
  function trace(meridian:boolean, angle:number){
    let pen=false
    const count=meridian?56:112
    for(let j=0;j<=count;j++){
      const a=meridian ? angle : tau*j/count
      const b=meridian ? Math.PI*(j/count-.5) : angle
      const z=Math.cos(b)*Math.cos(a)
      const y=Math.sin(b)
      const near=z*cos+y*sin>=0
      if(near){
        const x=cx+r*Math.cos(b)*Math.sin(a)
        const v=cy+r*(z*sin-y*cos)
        if(pen)ctx.lineTo(x,v)
        else ctx.moveTo(x,v)
      }
      pen=near
    }
  }
  for(let i=-5;i<=5;i++)trace(false,i*step)
  for(let i=0;i<24;i++)trace(true,i*step-lon)
  ctx.strokeStyle='#90c9ed22'
  ctx.lineWidth=.65
  ctx.stroke()
}

// Normalise each interpolated vector back onto the sphere. A small bend
// separates neighbouring routes that would otherwise share a diameter.
function between(p:Point,q:Point,t:number,cx:number,cy:number,r:number,bend:number) {
  const offset=4*t*(1-t)*bend
  const x=(p.x-cx)*(1-t)+(q.x-cx)*t-offset*(q.y-p.y)
  const y=(p.y-cy)*(1-t)+(q.y-cy)*t+offset*(q.x-p.x)
  const z=p.z*(1-t)+q.z*t
  const length=Math.max(.0001,Math.hypot(x,y,r*z))
  return {x:cx+r*x/length,y:cy+r*y/length,z}
}

function glow(ctx:CanvasRenderingContext2D,p:Point,r:number,color:string) {
  const g=ctx.createRadialGradient(p.x,p.y,0,p.x,p.y,r)
  g.addColorStop(0,color+'a6')
  g.addColorStop(.28,color+'35')
  g.addColorStop(1,color+'00')
  ctx.fillStyle=g
  ctx.fillRect(p.x-r,p.y-r,2*r,2*r)
}

function arrow(ctx:CanvasRenderingContext2D,from:Point,to:Point,tone:string){
  ctx.save()
  ctx.translate(to.x,to.y)
  ctx.rotate(Math.atan2(to.y-from.y,to.x-from.x))
  ctx.fillStyle=tone
  ctx.beginPath()
  ctx.moveTo(4.5,0)
  ctx.lineTo(-3.5,-3.5)
  ctx.lineTo(-2,0)
  ctx.lineTo(-3.5,3.5)
  ctx.closePath()
  ctx.fill()
  ctx.restore()
}

export function drawGlobe(ctx:CanvasRenderingContext2D,f:Frame):Hit[]{
  const {width:w,height:h,stars,links,selected,hover}=f
  const compact=w<555
  const cx=w/2,cy=h/2+(w<366?15:0)
  const r=Math.min(w*(compact ? .443 : .397),(h-(w<366?146:96))/2)*f.scale
  ctx.clearRect(0,0,w,h)
  if(r<1)return []
  const coords=stars.map(star=>{
    const p=project(star,f.lon,f.lat)
    return {x:cx+r*p.x,y:cy+r*p.y,z:p.z}
  })
  const focus=stars.findIndex(s=>s.node.id===selected)
  const over=stars.findIndex(s=>s.node.id===hover)
  const nearby=new Set<number>()
  const routes:Point[]=[]
  const arrows:((t:number)=>Point)[]=[]
  const visible:number[]=[]
  const hits:Hit[]=[]
  ctx.save()
  atmosphere(ctx,cx,cy,r)
  ctx.save()
  arc(ctx,cx,cy,r)
  ctx.clip()
  grid(ctx,cx,cy,r,f.lat,f.lon)
  // Distant nodes and edges give depth but are never targets until they
  // cross the horizon. No decorative points are added.
  coords.forEach((p,i)=>{
    if(p.z>=0){visible.push(i);return}
    arc(ctx,p.x,p.y,1.55)
    ctx.fillStyle=pigments[stars[i]!.group%pigments.length]!+'45'
    ctx.fill()
  })
  const stride=Math.max(1,Math.ceil(links.length/1200))
  for(const foreground of [false,true]){
    links.forEach(({a,b,prior},index)=>{
      const p=coords[a]!,q=coords[b]!
      const direct=a===focus||b===focus
      const hint=over>=0&&(a===over||b===over)
      const lit=(direct||hint)&&p.z>=0&&q.z>=0
      if(lit!==foreground || (!lit&&index%stride!==0))return
      if(lit&&direct)nearby.add(a===focus?b:a)
      const tone=direct?ice:'#afdeff'
      const depth=Math.max(0,Math.min(p.z,q.z))
      const count=lit?36:14
      const bend=lit ? (b===focus ? -.115 : .105) : 0
      const position=(t:number)=>between(p,q,t,cx,cy,r,bend)
      // Split crossing edges at the silhouette so neither side projects
      // as a bright chord through the middle of the network.
      const cross=p.z*q.z<0
      const cut=cross?p.z/(p.z-q.z):1
      function stroke(start:number,end:number,near:boolean){
        ctx.lineWidth=lit?(prior?1.65:1.2):.82
        ctx.strokeStyle=lit?tone:'#94cced'
        ctx.globalAlpha = lit ? (direct ? .94 : .63) : near ? .155+.125*depth : .055
        if(lit&&!prior)ctx.setLineDash([3,4])
        ctx.beginPath()
        const first=position(start)
        ctx.moveTo(first.x,first.y)
        for(let k=1;k<=count;k++){
          const v=position(start+(end-start)*k/count)
          if(lit&&direct&&k%3===0)routes.push(v)
          ctx.lineTo(v.x,v.y)
        }
        ctx.stroke()
        if(lit&&!prior)ctx.setLineDash([])
      }
      stroke(0,cut,p.z>=0)
      if(cross)stroke(cut,1,q.z>=0)
      if(!lit||!direct)return
      if(prior)arrows.push(position)
      if(f.pulse>0&&f.pulse<1){
        const t=smooth(f.pulse)
        const v=position(prior||a===focus?t:1-t)
        ctx.globalAlpha=Math.sin(t*Math.PI)
        glow(ctx,v,12,tone)
        arc(ctx,v.x,v.y,2.2)
        ctx.fillStyle='#ecfffb'
        ctx.fill()
      }
    })
  }
  ctx.restore()
  const rank=(i:number)=>(i===focus?12:nearby.has(i)?7:stars[i]?.group===stars[focus]?.group?2:0)+coords[i]!.z
  visible.sort((a,b)=>rank(a)-rank(b))
  for(const i of visible){
    const p=coords[i]!,star=stars[i]!
    const chosen=i===focus,lit=chosen||i===over||nearby.has(i)
    const size=chosen?6:lit?4.35:2.25+1.25*p.z
    const ink = chosen ? gold : lit ? ice : pigments[star.group%pigments.length]!
    ctx.globalAlpha=lit?1:.66+.32*p.z
    if(lit||visible.length<350)glow(ctx,p,chosen?32:lit?16:8,ink)
    if(lit){
      arc(ctx,p.x,p.y,chosen?11.5:8)
      ctx.lineWidth=chosen||i===over?1.45:1
      ctx.strokeStyle=ink
      ctx.stroke()
      if(chosen&&f.pulse>0&&f.pulse<1){
        ctx.globalAlpha=.75*(1-f.pulse)
        arc(ctx,p.x,p.y,12+19*f.pulse)
        ctx.stroke()
        ctx.globalAlpha=1
      }
    }
    arc(ctx,p.x,p.y,size)
    ctx.fillStyle=ink
    ctx.fill()
    if(lit){
      ctx.lineWidth=1
      ctx.strokeStyle='#fffdeb'
      ctx.stroke()
    }
    hits.push({id:star.node.id,x:p.x,y:p.y,w:0})
  }
  ctx.globalAlpha=1
  ctx.textBaseline='middle'
  ctx.lineJoin='round'
  const boxes:{x:number;y:number;w:number}[]=[]
  const top=w<366?99:59
  // Route arrows and direct neighbours outrank background labels.
  const free=(x:number,y:number,width:number) => x>=6 && x+width<=w-6 && y>=top && y<h-53
    && !boxes.some(b=>Math.abs(b.y-y)<24 && x<b.x+b.w+6 && b.x<x+width+6)
  const onRoute=(x:number,y:number,width:number) =>
    routes.some(p=>Math.abs(p.y-y)<10 && p.x>x && p.x<x+width)
  function costOfCover(x:number,y:number,width:number,i:number){
    let cost=0
    for(const k of visible){
      if(k===i)continue
      const p=coords[k]!
      const d=Math.abs(p.y-y)
      if(p.x<x-5||p.x>x+width+5||d>20)continue
      if(d<(k===focus?21:nearby.has(k)?16:0))return Infinity
      if(d<10)cost+=38
      else if(d<14)cost+=9
    }
    return cost
  }
  // Lay out labels independently of pointer hover. A hover-only label uses
  // the remaining space, so moving towards a visible title cannot move it.
  const priority=visible.reverse()
  const baseLabels=new Set(priority.filter(i=>i===focus||nearby.has(i)||coords[i]!.z>=.41)
    .slice(0,compact?7:17))
  const anchors=priority.filter(i=>baseLabels.has(i)||nearby.has(i))
  if(!anchors.includes(over)&&priority.includes(over)) anchors.push(over)
  for(const i of anchors){
    const p=coords[i]!,s=stars[i]!
    if(p.x<0||p.x>w||p.y<0||p.y>h)continue
    const active=i===focus, hot=active||i===over, direct=nearby.has(i)
    const n=Array.from(s.node.nodeName)
    const cap=compact?Math.max(5,Math.min(14,Math.floor((w-36)/16))):19
    const title=n.length>cap?n.slice(0,cap-1).join('')+'…':s.node.nodeName
    const font=active?(compact?16:18):direct?(compact?13:15):13
    ctx.font=(active?'700 ':direct?'600 ':'500 ')+font+'px "Microsoft YaHei",sans-serif'
    const tw=ctx.measureText(title).width+10
    const gap=active?30:21
    const side=p.x<cx?-1:1
    const places=active?[[0,gap],[0,-gap],[1,0],[-1,0]]:[[side,0],[0,gap],[0,-gap],[-side,0]]
    const attempts=places.map(([d,dy])=>[p.x-tw/2+d!*(tw/2+(active?19:10)),p.y+dy!] as const)
    let pos=attempts.find(([x,y])=>free(x,y,tw) && !onRoute(x,y,tw) && !costOfCover(x,y,tw,i))
    let leader=false
    if(!pos&&(active||direct||!baseLabels.has(i))){
      // Search a small fan around the anchor. This keeps a long title next
      // to its node on narrow screens without displacing the other labels.
      const choices=active?[.5,.65,.35,.78,.22,.9,.1]:[.5,.77,.23,1,0]
      let best=Infinity
      for(const dy of [gap,-gap,30,-30,39,-39,51,-51,66,-66,78,-78]){
        if(Math.abs(dy)>best)break
        for(const anchor of choices){
          const x=Math.max(7,Math.min(w-tw-7,p.x-tw*anchor)), y=p.y+dy
          if(!free(x,y,tw))continue
          const score=Math.abs(dy)+Math.abs(x+tw/2-p.x)*(active ? .48 : .32)
            +(onRoute(x,y,tw)?(active&&!compact?38:19):0)+costOfCover(x,y,tw,i)
          if(score<best){
            best=score;pos=[x,y];leader=Math.abs(dy)>gap+1 || Math.abs(x+tw/2-p.x)>tw*.2
          }
        }
      }
    }
    if(!pos&&active&&p.x>0&&p.x<w&&p.y>25&&p.y<h-22){
      pos=[Math.min(w-tw-5,Math.max(5,p.x-tw/2)),Math.min(h-53,Math.max(top,p.y+(p.y>h-90?-gap:gap)))]
    }
    if(!pos)continue
    const [x,y]=pos
    if(leader){
      const dx=Math.max(x+8,Math.min(x+tw-8,p.x))-p.x
      const dy=y-p.y
      const len=Math.hypot(dx,dy)
      const pad=active?14:10
      ctx.beginPath();ctx.moveTo(p.x+pad*dx/len,p.y+pad*dy/len)
      ctx.lineTo(p.x+dx,y-Math.sign(dy)*9)
      ctx.lineWidth=.85;ctx.strokeStyle=active?gold:'#c0e5fda1';ctx.stroke()
    }
    boxes.push({x,y,w:tw})
    hits.push({id:s.node.id,x:x+tw/2,y,w:tw})
    ctx.lineWidth=active?4:3
    ctx.strokeStyle='#09192ad9'
    ctx.strokeText(title,Math.round(x+5),Math.round(y))
    ctx.fillStyle=active?gold:hot||direct?'#e3fff9':'#c9deef'
    ctx.fillText(title,Math.round(x+5),Math.round(y))
  }
  // Place each arrow on a clear part of its own curve. A multilingual
  // title can cover the midpoint, especially on a small phone.
  for(const position of arrows){
    for(const t of [.57,.43,.68,.32,.75,.25,.84,.16]){
      const v=position(t)
      if(boxes.some(b=>Math.abs(b.y-v.y)<14 && v.x>b.x-4 && v.x<b.x+b.w+4))continue
      if(visible.some(i=>{
        const p=coords[i]!
        return Math.hypot(p.x-v.x,p.y-v.y)<(i===focus?16:nearby.has(i)?12:7)
      }))continue
      arrow(ctx,position(t-.02),v,ice)
      break
    }
  }
  ctx.restore()
  return hits
}
