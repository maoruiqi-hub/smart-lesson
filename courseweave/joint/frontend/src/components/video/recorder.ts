import type {Batch,Progress} from '../../api/videoStudy'

/** Sample movement locally, never bridge a playback discontinuity. */
export function recordVideo(el:HTMLVideoElement,session:string,serverTime:number,duration:number,
  send:(batch:Batch)=>Promise<Progress>,saved:(p:Progress)=>void,state:(s:string)=>void){
  const origin=performance.now()
  const time=()=>serverTime+Math.round(performance.now()-origin)
  const pos=()=>Math.max(0,Math.min(duration*1000,Math.round(el.currentTime*1000)||0))
  let active=false,ended=false,start=0,last=0,at=0,latest=0,speed=1,sequence=0,writing=false
  let retry:ReturnType<typeof setTimeout>|undefined
  const queue:Batch[]=[]
  let failures=0
  async function drain(){
    if(writing||!queue.length)return
    writing=true
    clearTimeout(retry)
    try{
      while(queue.length){
        state('保存中')
        const result=await send(queue[0]!)
        queue.shift();saved(result);failures=0
      }
      state('已保存')
    }catch{
      state('尚未保存，点击重试')
      if(++failures<=4)retry=setTimeout(drain,Math.min(15000,1000*2**failures))
    }finally{writing=false}
  }
  function reset(){
    last=start=pos();at=latest=time();speed=el.playbackRate
  }
  function emit(close=false,checkpoint=false){
    const moved=last>start && latest>at
    if(!moved&&!close&&!checkpoint)return
    const now=time()
    queue.push({session,eventKey:String(++sequence),began:moved?at:now,ended:moved?latest:now,
      fromMs:moved?start:pos(),toMs:moved?last:pos(),speed,positionMs:pos(),close})
    start=last;at=latest
    void drain()
  }
  function sample(){
    if(!active||el.seeking||ended)return
    const now=time(),p=pos(),delta=p-last,dt=now-latest
    if(delta===0)return
    if(delta<0||dt>2000||Math.abs(delta-speed*dt)>Math.min(300,60+dt*.15)){
      emit();reset();return
    }
    if(dt<1)return
    latest=now;last=p
    if(latest-at>=10000)emit()
  }
  function stop(){sample();active=false;emit()}
  function play(){
    if(active||ended||el.paused||el.seeking||document.hidden)return
    reset();active=true
  }
  function seek(){active=false;emit()}
  function ready(){reset();emit(false,true);if(!el.paused&&el.readyState>=3)play()}
  function rate(){stop();reset();if(el.readyState>=3)play()}
  function visible(){if(document.hidden){stop();el.pause()}else play()}
  function close(){
    if(ended)return
    sample();ended=true;active=false;emit(true)
  }
  function hide(e:PageTransitionEvent){if(e.persisted)stop();else close()}
  const listeners={play:()=>{if(!active)reset()},playing:play,timeupdate:sample,seeking:seek,seeked:ready,
    pause:stop,waiting:stop,stalled:stop,ratechange:rate,ended:stop,error:stop}
  for(const [name,handler] of Object.entries(listeners))el.addEventListener(name,handler)
  document.addEventListener('visibilitychange',visible)
  window.addEventListener('pagehide',hide);window.addEventListener('online',drain)
  if(el.readyState>=3)play()
  return {retry:drain,dispose(){
    close()
    for(const [name,handler] of Object.entries(listeners))el.removeEventListener(name,handler)
    document.removeEventListener('visibilitychange',visible)
    window.removeEventListener('pagehide',hide);window.removeEventListener('online',drain)
  }}
}
