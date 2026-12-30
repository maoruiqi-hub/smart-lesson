import type { KnowledgeNodeRecord as Node } from '../../../api/knowledge'
type Unit = { members: Node[] }

// Fibonacci centres, then a sunflower on each tangent plane. Rotation never
// changes membership or the identity of the node under a label.
export interface Polar { lon:number; lat:number }
export function distribute(groups: Unit[], nodes:Node[]=[]){
  // Small maps intentionally skip the panorama partition.
  const units=groups.length?groups:nodes.map(node=>({members:[node]}))
  const spin = Math.PI * (3-Math.sqrt(5))
  return units.flatMap((unit,i)=>{
    const lon = i*spin, lat = Math.asin(1-(2*i+1)/units.length)
    return unit.members.map((node,k)=>{
      const r = Math.sqrt(k/unit.members.length)*1.63/Math.sqrt(units.length)
      const dx = Math.cos(k*spin)*Math.sin(r), dy = Math.sin(k*spin)*Math.sin(r)
      const z = Math.cos(r)*Math.cos(lat)-dy*Math.sin(lat)
      return { node, group:i, lon:lon+Math.atan2(dx,z),
        lat:Math.asin(Math.min(1,Math.max(-1,Math.cos(r)*Math.sin(lat)+dy*Math.cos(lat)))) }
    })
  })
}
export function project(p:Polar, yaw:number,pitch:number){
  const z = Math.cos(p.lat)*Math.cos(p.lon-yaw)
  const y = Math.sin(p.lat)
  return { x:Math.cos(p.lat)*Math.sin(p.lon-yaw),
    y:z*Math.sin(pitch)-y*Math.cos(pitch),z:z*Math.cos(pitch)+y*Math.sin(pitch) }
}
