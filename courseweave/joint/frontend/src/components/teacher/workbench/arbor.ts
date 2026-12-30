// The same cubic spine drives the wood profile, bark, side shoots and pointer targets.
type P = [number, number]
type Limb = [P, P, P, P]
type Paths = Record<string, string>
const limbs: Limb[] = [
  [[398,361],[311,355],[271,407],[121,353]],
  [[401,325],[313,329],[250,241],[102,245]],
  [[404,297],[371,194],[256,145],[170,137]],
  [[416,214],[355,159],[402,102],[318,53]],
  [[414,241],[419,144],[465,149],[499,63]],
  [[406,285],[515,244],[512,155],[642,154]],
  [[398,348],[489,341],[545,243],[702,263]],
  [[395,395],[508,339],[587,414],[674,364]],
]
export const navTips: P[] = limbs.map(line => line[3])
const stem: Limb = [[401,457],[365,383],[431,303],[415,194]]
const pt=(p:P)=>p.map(x=>x.toFixed(1)).join(' ')
function at([a,b,c,d]:Limb,t:number):P{
  const u=1-t
  const axis=(i:0|1)=>u**3*a[i]+3*u*u*t*b[i]+3*t*t*u*c[i]+t**3*d[i]
  return [axis(0),axis(1)]
}
function move([x,y]:P,a:number,l:number):P{return [x+l*Math.cos(a),y+l*Math.sin(a)]}
function angle(line:Limb,t:number){
  const a=at(line,t),b=at(line,t+.0001)
  return Math.atan2(b[1]-a[1],b[0]-a[0])
}
function drawTree(){
  // Keep the canopy independent of changes to the ground below the tree.
  let seed=1638632308
  function random(){seed=seed*16807%2147483647;return seed/2147483647}
  function add(g:Paths,c:string,d:string){g[c]=(g[c]??'')+d}
  function wood(g:Paths,line:Limb,w:number){
    const side=(k:number)=>Array.from({length:23},(_,i)=>{
      const t=i/22, r=w*(.06+.94*(1-t)**1.28)*(1+.065*Math.cos(13*t))
      return pt(move(at(line,t),angle(line,t)+Math.PI/2,r*k))
    })
    add(g,'#4e5140','M'+side(-1).join('L')+'L'+side(1).reverse().join('L')+'Z')
    if(w>3) for(const k of [-.77,-.37,.24,.73]){
      add(g,'#868065','M'+side(k).join('L')+'L'+side(k+.12).reverse().join('L')+'Z')
    }
  }
  const trunk:Paths={}
  wood(trunk,stem,31)
  const flare:Paths={}
  // Extend the four grain lines into the root flare behind the bank.
  add(flare,'#4e5140', 'M366 442 C367 472 365 491 333 502 Q319 508 288 519 '+
    'Q335 515 351 513 Q343 524 326 532 L395 540 L475 533 L459 519 '+
    'Q492 526 521 524 C483 514 445 506 438 486 C434 470 443 456 420 428 L405 442 Z')
  add(flare,'#868065', 'M372 442 C377 477 365 497 325 510 C366 501 381 486 375 442Z'+
    'M384 442 C388 477 381 494 347 524 C385 499 394 472 387 442Z'+
    'M403 442 C418 480 390 506 383 535 C397 507 422 483 406 442Z'+
    'M414 432 C443 479 405 498 480 518 C413 497 448 478 417 432Z')
  add(flare,'#383f32', 'M368 476 Q365 502 306 519 Q357 512 368 476Z'+
    'M393 487 Q389 514 351 534 L371 534 Q388 515 393 487Z'+
    'M414 479 Q414 509 445 533 L412 526 Q402 514 414 479Z'+
    'M430 477 Q433 519 517 524 Q450 512 430 477Z')
  const branches=limbs.map((line,i)=>{
    const bark:Paths={}
    // Group nearby side shoots at their attachment to the limb. Wind can move
    // each spray with its leaves without rotating the entire tree as one sheet.
    const sprays=Array.from({length:3},(_,j)=>({
      wood:{} as Paths, leaves:{} as Paths, young:{} as Paths,
      base:at(line,.21+.78*(j*7+3)/21),
    }))
    const palette=['#075f54','#138373','#399782','#68b59c','#a2c995','#286e62']
    function spray(s:(typeof sprays)[number],p:P,a:number,len:number,depth:number){
      const end=move(p,a,len)
      const ctrl=move(p,a-.31,len*.62)
      add(s.wood,'#476954','M'+pt(move(p,a-1.57,depth*.48+.38))+'Q'+pt(ctrl)+' '+pt(end)+'Q'+pt(move(ctrl,a+1.57,1.5))+' '+pt(move(p,a+1.57,depth*.55+.5))+'Z')
      if(depth>0){
        spray(s,end,a-.36-random()*.48,len*(.6+random()*.26),depth-1)
        spray(s,end,a+.24+random()*.62,len*(.5+random()*.38),depth-1)
      }
      if(depth<2)for(let j=-2;j<=2;j++){
        const theta=a+j*.57+(random()-.5)*.52
        const l=7+random()*14, base=move(end,theta,-random()*5),tip=move(base,theta,l)
        const c=move(base,theta,l*.52)
        add(random()<.24?s.young:s.leaves,palette[Math.floor(random()*palette.length)]!,
          'M'+pt(base)+'Q'+pt(move(c,theta+1.57,l*.43))+' '+pt(tip)+'Q'+pt(move(c,theta-1.57,l*.31))+' '+pt(base)+'Z')
      }
    }
    const width=10+(i===0||i===7?4:0)
    const [x,y]=line[0]
    add(bark,'#4e5140',`M${x-width} ${y}a${width} ${width} 0 1 1 ${2*width} 0a${width} ${width} 0 1 1 ${-2*width} 0`)
    wood(bark,line,width)
    for(let j=0;j<21;j++){
      const t=.21+.78*j/21, p=at(line,t)
      const a=angle(line,t)
      const side=(i<4?1:-1)*(j%4===1?-1:1)
      const dir=a+side*(.33+random()*.96)
      spray(sprays[Math.floor(j/7)]!,p,dir,14+random()*21,j%3===1?1:2)
    }
    return {bark,sprays,path:'M'+pt(line[0])+'C'+line.slice(1).map(pt).join(' '),base:line[0]}
  })
  const grass:Paths={}
  const tufts:P[]=[[241,526],[268,525],[282,520],[301,522],[342,523],[358,524],
    [423,520],[438,519],[476,526],[497,522],[511,526],[547,526],[577,530]]
  for(const [x,y] of tufts){
    const height=5+random()*11
    for(let i=-3;i<=3;i++){
      const base:P=[x+i*1.7,y+random()*3]
      const tip:P=[base[0]+i*(1+random()*3),y-height*(1-random()*.46)]
      const color=i%2?'#589780':random()<.6?'#87b99a':'#417960'
      add(grass,color,'M'+pt(base)+'Q'+pt([base[0]-1.6,base[1]-height*.58])+' '+pt(tip)+
        'Q'+pt([base[0]+1.6,base[1]-height*.48])+' '+pt(base)+'Z')
    }
  }
  return {branches,trunk,flare,grass}
}
export const tree=drawTree()
