// Cherry branches and their labels share the same control points.
type Pt = [number, number]
type Knot = [number, number, number]
type Paths = Record<string,string>

const forks: Knot[][] = [
  [[390,386,13],[343,358,11],[278,367,8],[226,357,6],[185,369,4],[118,356,1]],
  [[359,300,11],[301,267,9],[255,265,7],[188,234,5],[128,246,3],[100,230,1]],
  [[344,270,13],[322,226,10],[268,190,8],[248,163,6],[186,146,3],[141,112,1]],
  [[355,242,10],[336,186,8],[341,146,6],[304,92,4],[301,72,3],[279,48,1]],
  [[353,237,12],[396,184,10],[415,134,8],[469,101,6],[471,83,4],[506,54,1]],
  [[377,338,15],[428,284,12],[491,242,9],[524,185,7],[558,171,5],[582,141,4],[645,127,1]],
  [[409,304,11],[457,286,9],[534,287,7],[592,260,5],[647,268,3],[693,246,1]],
  [[388,384,12],[452,343,9],[526,357,7],[557,351,5],[594,369,3],[672,356,1]],
]
export const growthTips: Pt[] = forks.map(knots => {
  const [x, y] = knots.at(-1)!
  return [x, y]
})
const stem: Knot[] = [[405,474,31],[404,449,31],[385,422,30],[390,380,26],[373,330,23],
  [349,300,19],[344,267,15],[354,234,11],[382,199,3]]
const ink='#574043'
const fmt=(n:number)=>Number(n.toFixed(1))
const coords=([x,y]:Pt)=>fmt(x)+' '+fmt(y)
const move=([x,y]:Pt,angle:number,length:number):Pt=>[x+length*Math.cos(angle),y+length*Math.sin(angle)]
const mid=([x,y]:Pt,[a,b]:Pt):Pt=>[(x+a)/2,(y+b)/2]
function arc(ps:Pt[]){
  let path=coords(ps[0]!)
  for(let i=1;i<ps.length-1;i++)path+='Q'+coords(ps[i]!)+' '+coords(mid(ps[i]!,ps[i+1]!))
  return path+'L'+coords(ps.at(-1)!)
}
function timber(knots:Knot[]){
  const center=knots.map(([x,y]):Pt=>[x,y])
  const side=(fraction:number)=>knots.map(([, ,r],i)=>{
    const a=center[i-1]??center[i]!,b=center[i+1]??center[i]!
    return move(center[i]!,Math.atan2(b[1]-a[1],b[0]-a[0])+Math.PI/2,r*fraction)
  })
  const strip=(a:number,b:number)=>'M'+arc(side(a))+'L'+arc(side(b).reverse())+'Z'
  return {base:center[0]!,path:'M'+arc(center),
    bark:{[ink]:strip(-1,1),'#7c5755':strip(-.92,-.55)+strip(-.4,.04),'#9d7365':strip(-.8,-.71)}}
}
export const sakuraStem=timber(stem).bark
export const sakuraRoots={
  [ink]:'M368 423 Q380 464 363 491 Q353 505 288 520 L345 513 L323 531 L379 536 L481 531 L458 517 L523 526 Q437 511 437 475 Q435 447 411 421Z',
  '#7c5755':'M372 429 Q406 492 327 511 Q391 503 390 467 Q384 443 372 429Z M381 415 C436 505 365 504 365 529 C374 505 442 510 381 415Z M403 419 C453 471 393 500 478 519 C408 496 464 467 403 419Z',
  '#9d7365':'M376 440 Q404 490 342 509 Q397 497 376 440Z M415 437 Q425 457 423 474 Q432 455 415 437Z',
  '#412f32':'M383 486 Q374 501 341 523 L355 528 Q378 510 383 486Z M406 487 Q411 506 394 531 L421 528Z M430 492 Q442 525 509 524 Q448 515 430 492Z',
}

function grow(){
  let seed=91277
  function random(){seed=seed*16807%2147483647;return seed/2147483647}
  const between=(a:number,b:number)=>a+(b-a)*random()
  const falling:string[]=[]
  const branches=forks.map((knots,i)=>{
    const branch=timber(knots)
    const direction=i<4?-1:1
    const sprays=knots.slice(1).map(([x,y],j)=>{
      const [x0,y0]=knots[j]!
      const base=mid([x,y],[x0,y0])
      // The wood profile rounds each fork. Follow that same quadratic spine
      // so that a fine twig cannot appear to hang free at a bend.
      function onSpine(u:number):Pt{
        const knot=knots[u<.5?j:j+1]!
        const near=knots[u<.5?j-1:j+2]??knot
        const pivot:Pt=[knot[0],knot[1]]
        const outer=mid(pivot,[near[0],near[1]])
        const t=Math.abs(1-2*u)*.5
        const at=(k:0|1)=>(1-t)**2*base[k]+2*t*(1-t)*pivot[k]+t*t*outer[k]
        return [at(0),at(1)]
      }
      const wood:Paths={}
      const flowers:{transform:string;variety:number;threshold:number}[]=[]
      function draw(color:string,path:string){wood[color]=(wood[color]??'')+path}
      function shoot(start:Pt,a:number,length:number,depth:number){
        const end=move(start,a,length)
        const control=move(start,a+between(-.4,.4),length*.63)
        const half=depth*.64+.37
        draw(depth?'#745155':'#8a6364','M'+coords(move(start,a-1.57,half))+
          'Q'+coords(control)+' '+coords(end)+'Q'+coords(move(control,a+1.57,half))+' '+coords(move(start,a+1.57,half))+'Z')
        if(depth){
          shoot(end,a+between(-.25,.22),length*between(.57,.84),depth-1)
          shoot(end,a+(random()>.5?1:-1)*between(.51,1.12),length*between(.48,.82),depth-1)
        }
        if(depth===2 || end[1]<-12 || end[0]<20 || end[0]>780)return
        const scale=between(.62,1.24)
        const rotation=fmt(a*180/Math.PI+90+between(-45,45))
        flowers.push({transform:'translate('+coords(end)+') rotate('+rotation+') scale('+scale.toFixed(2)+')',
          variety:Math.floor(random()*4),threshold:random()})
        if(random()<.24){
          const dir=a+between(.6,1.4)
          draw(random()<.5?'#95715f':'#78805f','M'+coords(end)+'Q'+coords(move(end,dir-.49,7))+' '+
            coords(move(end,dir,14))+'Q'+coords(move(end,dir+.47,6))+' '+coords(end)+'Z')
        }
      }
      for(let k=0;k<4;k++){
        const u=(k+.2)/4
        const origin=onSpine(u)
        const turn=k===2?between(-1.14,-.24):between(.15,1.72)
        const angle=direction===1?-turn:Math.PI+turn
        const length=j===0?between(12,26):between(18,34)
        shoot(origin,angle,length,k===0?1:2)
      }
      if(j===knots.length-2)shoot([x,y],direction===1?-.36:3.5,22,2)
      return {wood,base,flowers}
    })
    // Release a petal from a real outer spray, below the label.
    const origin=move(sprays.at(-1)!.base,1.45,24)
    return {...branch,sprays,origin,fall:Math.min(190,514-origin[1])}
  })
  for(let i=0;i<49;i++){
    const x=between(153,656)
    const y=between(518,545)+Math.abs(x-400)*.033
    falling.push('translate('+coords([x,y])+') rotate('+fmt(between(-26,29))+') scale('+between(.52,1.08).toFixed(2)+')')
  }
  return {branches,falling}
}
let cached:ReturnType<typeof grow>|undefined
export function sakura(){return cached??=grow()}
