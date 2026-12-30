<script lang="ts">
// Each petal has a cleft at its outer edge. The five petals share a darker throat.
const petal='M0 .2C-2.7 -1.4 -4.6 -6.1 -1.4 -7.1L0 -6.1L1.3 -7.3C4.1 -6.8 3.6 -2.4 0 .2Z'
const palette=[
  ['#e9a1b0','#f9bfca','#fdd8dc'],
  ['#ffcfd7','#ffe5e5','#fff5ee'],
  ['#d98297','#ee9eb1','#fab7c6'],
  ['#f9baca','#ffd7dd','#ffedea'],
]
const clusters=[
  [[-5,-8,.92,2],[6,-7,1,0],[.5,1,1.14,1]],
  [[7,-4,1.14,3],[-5,-4,.97,1]],
  [[-8,-2,.8,0],[1,-9,1,3],[5,-1,.83,1],[.3,3,.8,0]],
  [[1,-4,1.25,3]],
] as const

const throat='M0 -3.9L.85 -1.15L3.6 -1.2L1.5 .5L2.5 3.2L0 1.25L-2.6 3.4L-1.4 .3L-3.5 -1.35L-.8 -1.2Z'
const stamens='M-1 -1.5h.1M1.67 -.37h.1M-.76 1.39h.1'
const shades=[1,0,1,2,2]
const stem='M0 0Q-1 -4 -5 -6M0 0Q3 -4 2 -9'
const bud='M-4 -4Q-11 -7 -6 -10Q-3 -10 -4 -4M2 -6Q-3 -12 2 -14Q6 -13 2 -6'
const blush='M-4.5 -7Q-9 -9 -6 -10Q-4 -10 -4.5 -7M1 -9Q-2 -12 2 -14Q5 -14 1 -9'

// Share five small, high-DPI stamps between every branch and every class.
// Expanding the nested SVG references for every bud produced >20k SVG nodes.
function drawStamps(){
  if(typeof document==='undefined'||typeof Path2D==='undefined')return
  const canvas=document.createElement('canvas')
  const scale=4
  canvas.width=canvas.height=36*scale
  const ctx=canvas.getContext('2d',{willReadFrequently:true})
  if(!ctx)return
  ctx.scale(scale,scale)
  ctx.translate(18,18)
  const result:Record<string,string>={}
  ctx.lineWidth=.85
  ctx.strokeStyle='#936461'
  ctx.stroke(new Path2D(stem))
  ctx.fillStyle='#be6b79'
  ctx.fill(new Path2D(bud))
  ctx.fillStyle='#f4afbd'
  ctx.fill(new Path2D(blush))
  result.bud=canvas.toDataURL()
  const petalShape=new Path2D(petal),center=new Path2D(throat),pollen=new Path2D(stamens)
  const radians=Math.PI/180
  clusters.forEach((group,i)=>{
    ctx.clearRect(-18,-18,36,36)
    group.forEach(([x,y,size,tint],j)=>{
      ctx.save()
      ctx.translate(x,y)
      ctx.rotate((i*32+j*55)*radians)
      ctx.scale(size,size)
      ctx.save()
      ctx.rotate(tint*5*radians)
      for(const shade of shades){
        ctx.fillStyle=palette[tint]![shade]!
        ctx.fill(petalShape)
        ctx.rotate(72*radians)
      }
      ctx.restore()
      ctx.fillStyle='#cd6682'
      ctx.fill(center)
      ctx.beginPath()
      ctx.arc(0,0,.93,0,Math.PI*2)
      ctx.fillStyle='#ffe7b8'
      ctx.fill()
      ctx.lineWidth=1.06
      ctx.lineCap='round'
      ctx.strokeStyle='#fff2c9'
      ctx.stroke(pollen)
      ctx.restore()
    })
    result['cluster'+i]=canvas.toDataURL()
  })
  return result
}
let cache:ReturnType<typeof drawStamps>
function prepareFlowers(){
  // Keep the vector definitions available when canvas readback is disabled.
  if(cache)return cache
  try{cache=drawStamps()}catch{return}
  return cache
}
</script>
<script setup lang="ts">
defineProps<{prefix:string}>()
const stamps=prepareFlowers()
</script>
<template>
  <image v-for="(src,key) in stamps" :key="key" :id="prefix+key" :href="src" x="-18" y="-18" width="36" height="36"/>
  <template v-if="!stamps">
    <g v-for="(colors,i) in palette" :key="i" :id="prefix+'flower'+i">
      <path v-for="(_,k) in 5" :key="k" :d="petal" :transform="'rotate('+(k*72+5*i)+')'"
        :fill="colors[shades[k]!]"/>
      <path fill="#cd6682" :d="throat"/>
      <circle r=".93" fill="#ffe7b8"/>
      <path stroke="#fff2c9" stroke-width="1.06" stroke-linecap="round" :d="stamens"/>
    </g>
    <g :id="prefix+'bud'">
      <path stroke="#936461" stroke-width=".85" fill="none" :d="stem"/>
      <path fill="#be6b79" :d="bud"/>
      <path fill="#f4afbd" :d="blush"/>
    </g>
    <g v-for="(group,i) in clusters" :key="'g'+i" :id="prefix+'cluster'+i">
      <use v-for="([x,y,size,tint],j) in group" :key="j" :href="'#'+prefix+'flower'+tint"
        :transform="'translate('+x+' '+y+') rotate('+(i*32+j*55)+') scale('+size+')'"/>
    </g>
  </template>
</template>
