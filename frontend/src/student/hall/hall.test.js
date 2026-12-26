import { describe, expect, it, vi } from 'vitest'
import { cameraFor, move, nearby, pose, sceneFor, targets, themeAt, validHall } from './engine'
import { paint } from './render'
import { badgeList } from './badges'
import { destination } from '../tower/navigation'

const clock = { dayStartHour:6, nightStartHour:19, defaultTheme:'night' }
const fire = { visibleIn:['night'], collider:{x:30,y:45,w:2,h:10}, zBaselineY:48 }
const hero = {
  directions:{right:2}, footHitbox:{offsetX:-2,offsetY:-1,w:4,h:2},
  animations:{
    walk:{fps:5,frames:[1,0,3,0],stepBobY:[-4,0,-4,0]},
    idleFront:{fps:1,frames:[0,2]},idleOther:{frameCol:0,breatheOffsetY:2}
  }
}
const board = { x:70, zBaselineY:50, collider:{x:65,y:46,w:10,h:8}, interactZone:{x:60,y:40,w:20,h:20} }
const m = {
  world:{width:100,height:90,walkBounds:{x:5,y:5,w:90,h:80},colliders:[{x:5,y:6,w:90,h:5}]},
  layers:{themes:{night:{},day:{}}}, entities:[board], decorations:[fire], hero
}
describe('探索大厅 v1.2', () => {
  it.each([[5,'night'],[6,'day'],[18,'day'],[19,'night'],[NaN,'night']])('本地时间 %s', (hour,target) => {
    expect(themeAt(clock,hour)).toBe(target)
  })
  it('脚底箱不越界、不穿墙、滑过底座，夜间篝火阻拦大步移动', () => {
    const p = {x:15,y:50}
    const night = sceneFor(m,'night'), day = sceneFor(m,'day')
    move(p,90,0,night.canStand)
    expect(p.x).toBe(28)
    move(p,90,0,day.canStand)
    expect(p.x).toBe(63)
    move(p,20,40,day.canStand)
    expect(p.x).toBeGreaterThan(63)
    expect(p.y).toBe(84)
    move(p,-120,-120,day.canStand)
    expect(p.x).toBeGreaterThanOrEqual(7)
    expect(p.x).toBeLessThan(8)
    expect(p.y).toBe(12)
    expect(day.canStand({...p,x:p.x-1})).toBe(false)
  })
  it('重叠触发区按脚底到热区中心的距离选定，离开即取消', () => {
    const other = {...board,interactZone:{x:60,y:40,w:10,h:6}}
    expect(nearby({x:66,y:41},[board,other])).toBe(other)
    expect(nearby({x:70,y:59},[other,board])).toBe(board)
    expect(nearby({x:80,y:61},[board])).toBeNull()
  })
  it('按清单播放方向、迈步、眨眼和呼吸', () => {
    expect(pose(hero,'right',true,.45)).toMatchObject({row:2,col:3,bob:-4})
    expect(pose(hero,'right',false,1.5)).toMatchObject({col:0,bob:-2})
  })
  it('从实体后方走到同一基线，角色移至前方，前景始终最后绘制', () => {
    const obj = {...board, sprite:{type:'sheet',idle:'normal',highlight:'active',fps:2,frames:3,frameWidth:20,frameHeight:10},anchor:{x:.5,y:1}}
    const scene = {objects:[obj],layers:{background:'bg',foreground:'fg'}}
    const images = new Map(['bg','fg','hero','active'].map(k=>[k,k]))
    const ctx = {drawImage:vi.fn(),createRadialGradient:()=>({addColorStop(){}}),fillRect(){},ellipse(){},beginPath(){},fill(){}}
    const config = {...m,hero:{...hero,spriteSheet:'hero',anchor:{x:.5,y:1}}}
    for (const y of [49,50]) {
      ctx.drawImage.mockClear()
      paint(ctx,config,images,scene,{x:45,y,dir:'right'},obj,1,0,false)
      expect(ctx.drawImage.mock.calls.map(a=>a[0])).toEqual(y===49?['bg','hero','active','fg']:['bg','active','hero','fg'])
      expect(ctx.drawImage.mock.calls.find(a=>a[0]==='active')[1]).toBe(40)
    }
  })
  it('未知或不完整的清单不替换营地', () => {
    expect(validHall(null)).toBe(false)
    expect(validHall(m)).toBe(false)
  })
  it('五个导航沿用课程，勋章墙不改变路由', () => {
    const names = {map:'TowerMap',graph:'KnowledgeGraph',tasks:'TaskList',resources:'CourseResources',mistakes:'TaskList'}
    expect(Object.values(targets).sort()).toEqual([...Object.keys(names),'achievements'].sort())
    for (const [key,name] of Object.entries(names)) {
      expect(destination(key,{courseId:'07'})).toMatchObject({name,query:{courseId:'07'}})
    }
    expect(destination('mistakes',{courseId:'07'}).query.tab).toBe('mistakes')
  })
  it('过滤其他课程、其他学生及重复成就，未知勋章也可展示', () => {
    const list = badgeList([{badgeCode:'combo_10'},{badgeCode:'combo_10'},{badgeCode:'future',name:'新星'},
      {badgeCode:'night_5',studentNo:2},{badgeCode:'helpful_3',courseCode:2}],{items:{combo_10:'win'},lockedIcon:'lock'},'1','1')
    expect(list).toHaveLength(8)
    expect(list.filter(b=>b.earned).map(b=>b.icon)).toEqual(['win','lock'])
    expect(list.find(b=>b.code==='night_5').icon).toBe('lock')
  })
})

describe('全屏跟随镜头', () => {
  const world = { width:1600, height:900 }
  it('16:9 完整展示，移动不改变构图', () => {
    for (const point of [{x:140,y:300},{x:1450,y:820}]) {
      expect(cameraFor(world,point,1280,720)).toEqual({width:1280,height:720,x:0,y:0})
    }
  })
  it.each([[844,390],[2560,1080],[1024,768],[390,844]])('在 %s × %s 等比铺满且不露边', (w,h) => {
    const start = cameraFor(world,{x:140,y:300},w,h)
    const end = cameraFor(world,{x:1450,y:820},w,h)
    for (const view of [start,end]) {
      expect(view.width/view.height).toBeCloseTo(world.width/world.height)
      expect(view.x).toBeGreaterThanOrEqual(0)
      expect(view.y).toBeGreaterThanOrEqual(0)
      expect(view.width-view.x).toBeGreaterThanOrEqual(w-.001)
      expect(view.height-view.y).toBeGreaterThanOrEqual(h-.001)
    }
    if (w/h > world.width/world.height) expect(end.y).toBeGreaterThan(start.y)
    else expect(end.x).toBeGreaterThan(start.x)
  })
})

describe('四向行走朝向', () => {
  it.each([
    [120,2,'right'], [-120,-2,'left'], [2,-120,'up'], [-2,120,'down'],
  ])('拖动 (%s, %s) 播放 %s，保留次轴位移', (dx,dy,dir) => {
    const player = {x:0,y:0,dir:'down'}
    expect(move(player,dx,dy,()=>true)).toBe(true)
    expect(player.dir).toBe(dir)
    expect(player.x).toBeCloseTo(dx)
    expect(player.y).toBeCloseTo(dy)
  })
  it.each([['up','up'],['right','right'],['down','right']])('W+D 从 %s 开始，保持 %s', (before,dir) => {
    const player = {x:1000,y:300,dir:before}
    for (let i=0;i<20;i++) {
      move(player,3.123,-3.123,()=>true)
      expect(player.dir).toBe(dir)
    }
    expect(move(player,0,0,()=>true)).toBe(false)
    expect(player.dir).toBe(dir)
  })
  it('贴墙时朝实际移动方向，完全受阻时仍能转身', () => {
    const player = {x:0,y:0,dir:'up'}
    move(player,3,-5,p=>p.y>=0)
    expect(player.dir).toBe('right')
    expect(move(player,-3,1,()=>false)).toBe(false)
    expect(player.dir).toBe('left')
  })
})
