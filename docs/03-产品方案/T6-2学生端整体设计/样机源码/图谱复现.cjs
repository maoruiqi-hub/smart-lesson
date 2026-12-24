const fs = require('fs')
const path = require('path')
const root = path.resolve(__dirname, '../../../../frontend')
const echarts = require(root + '/node_modules/echarts/dist/echarts.js')
let src = fs
  .readFileSync(root + '/src/student/study/trailMap.js', 'utf8')
  .replace("import { states } from './api'", 'const states={}')
  .replace(/export /g, '')
const opts = new Function(src + ';return trailOptions')()
const ids = [
  '1',
  '10',
  '11',
  '12',
  '13',
  '14',
  '15',
  '16',
  '17',
  '2',
  '3',
  '4',
  '5',
  '6',
  '7',
  '8',
  '9',
]
for (const fix of [false, true]) {
  const o = opts(
    ids.map((kpId) => ({ kpId, name: 'KP' + kpId, state: 'unknown' })),
    [],
    '1',
    [],
    1000,
    600
  )
  if (fix)
    o.series[0].data.slice(-2).forEach((n, i) => {
      n.id = '__extent:' + i
      n.silent = true
    })
  const c = echarts.init(null, null, {
    renderer: 'svg',
    ssr: true,
    width: 1000,
    height: 600,
  })
  try {
    c.setOption(o, true)
    console.log({
      fix,
      result: 'OK',
      edges: 0,
      nodes: c.getModel().getSeriesByIndex(0).getData().count(),
      rendered: c.renderToSVGString().length,
    })
  } catch (e) {
    console.log({ fix, error: e.message })
  } finally {
    c.dispose()
  }
}
