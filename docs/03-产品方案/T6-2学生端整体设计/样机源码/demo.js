'use strict'
for (const [n, data] of Object.entries(INLINE_ASSETS)) {
  const binary = atob(data),
    bytes = new Uint8Array(binary.length)
  for (let i = 0; i < bytes.length; i++) bytes[i] = binary.charCodeAt(i)
  const url = URL.createObjectURL(
    new Blob([bytes], { type: binary.startsWith('\x89PNG') ? 'image/png' : 'image/jpeg' })
  )
  document.documentElement.style.setProperty('--' + n, 'url("' + url + '")')
  const img = new Image()
  img.src = url
}

// 演示入口独立存档。正常打开沿用之前的进度。
const entryView = location.hash.slice(1),
  quick = ['battle', 'tower', 'boss', 'event', 'home', 'normal'].includes(entryView)
const el = (id) => document.getElementById(id),
  app = el('app'),
  key = 'spark:camp:demo:11' + (quick ? ':' + entryView : '')
const icons = {
  home: 0,
  map: 1,
  task: 2,
  book: 3,
  error: 4,
  growth: 5,
  pack: 6,
  sword: 7,
  life: 8,
  coin: 9,
  shield: 10,
  fire: 11,
  shop: 12,
  lock: 13,
  tower: 14,
  star: 15,
  owl: 15,
  eye: 15,
}
const icon = (n) =>
  n in icons
    ? `<i class="ic stamp" aria-hidden="true" style="--u:${((icons[n] % 4) * 100) / 3}%;--v:${
        (Math.floor(icons[n] / 4) * 100) / 3
      }%"></i>`
    : `<i class="ic textIcon ${n}" aria-hidden="true">${
        { help: '?', back: '‹', arr: '›', play: '▸', check: '✓' }[n] || ''
      }</i>`
const btn = (a, t, c = 'btn', x = '') =>
    `<button type="button" data-a="${a}" class="${c}" ${x}>${t}</button>`,
  main = (a, t, x) => btn(a, t, 'primary', x),
  link = (a, t) => btn(a, t, 'link'),
  line = '<div class="line"></div>',
  bar = (a, b = 100, enemy = false) =>
    `<div class="rail ${enemy ? 'enemy' : ''}"><i style="width:${Math.max(
      0,
      (a * 100) / b
    )}%"></i></div>`,
  entry = (a, t, u, v = '查看') =>
    btn(a, `<span><b>${t}</b><small>${u}</small></span><span>${v}${icon('arr')}</span>`, 'entry'),
  note = (s, b = false) => `<div class="notice ${b ? 'bad' : ''}">${s}</div>`,
  group = (s) => `<div class="buttons">${s}</div>`,
  warn = (s) => `<div class="tray">${s}</div>`,
  space = (x, y) => `<div class="spread">${x}${y}</div>`
// 小型样例关卡。配置顺序为名称、类型、题量、敌方生命、图案、百分比坐标。
const rooms = {
  intro: ['索引', '普通战', 5, 30, 'sword', 49, 86],
  rest: ['篝火', '可选补给', 0, 0, 'fire', 21, 67],
  elite: ['列表切片', '精英战', 6, 42, 'star', 44, 60],
  shop: ['书商', '可选补给', 0, 0, 'shop', 76, 66],
  list: ['列表推导式', '普通战', 5, 30, 'sword', 57, 37],
  boss: ['序列守卫', '最终首领', 8, 54, 'tower', 50, 13],
}
const route = ['intro', 'elite', 'list', 'boss']
const run = (fresh = false) => ({
  hp: fresh ? 100 : 75,
  gold: fresh ? 0 : 25,
  inv: [0, 0, 0],
  prep: 0,
  next: fresh ? 0 : 1,
  rest: false,
  strategy: '',
  shield: 0,
  battle: null,
  streak: 0,
  runReports: [],
  lockDrill: null,
})
const reset = () => ({
  v: 11,
  page: 'home',
  history: [],
  focus: 'elite',
  quiz: null,
  submitted: false,
  read: false,
  mistakes: [],
  free: null,
  drilled: null,
  feedback: '',
  skipped: false,
  reviewed: false,
  rev: 1,
  info: 0,
  archive: [],
  ...run(),
})
let s = reset()
const entrySeed = () => {
  if (quick && entryView !== 'home') {
    s.history = ['home']
    s.page = ['normal', 'boss'].includes(entryView) ? 'battle' : entryView
    if (s.page === 'event') s.history.push('tower')
    if (s.page === 'battle') {
      const boss = entryView === 'boss',
        normal = entryView === 'normal'
      s.next = boss ? 3 : normal ? 2 : 1
      s.focus = boss ? 'boss' : normal ? 'list' : 'elite'
      s.strategy = boss || normal ? '' : 'bound'
      s.shield = boss || normal ? 0 : 1
      s.battle = {
        n: s.focus,
        i: 0,
        total: rooms[s.focus][2],
        energy: 30,
        enemy: rooms[s.focus][3],
        pick: null,
        feed: '',
        streak: 0,
        right: 0,
        heal: 0,
        hits: [],
        shield: s.shield ? 3 : 0,
      }
    }
  }
}
entrySeed()
try {
  const obj = JSON.parse(localStorage.getItem(key))
  if (obj?.v === 11 && (!quick || performance.getEntriesByType('navigation')[0]?.type === 'reload'))
    s = obj
} catch {}
let timer
function toast(t) {
  el('toast').textContent = t
  clearTimeout(timer)
  timer = setTimeout(() => (el('toast').textContent = ''), 2700)
}
function save() {
  try {
    localStorage.setItem(key, JSON.stringify(s))
  } catch {
    toast('本地存储关闭，本次仅在页面内保存')
  }
}
const active = () => route[s.next],
  ended = () => !s.hp || s.next === 4,
  title = (n) => rooms[n]?.[0] || '',
  status = (n) =>
    route.indexOf(n) < 0
      ? s.next > 0
        ? 'open'
        : 'locked'
      : route.indexOf(n) < s.next
      ? 'done'
      : route.indexOf(n) === s.next
      ? 'open'
      : 'locked'
const names = {
  home: '营地',
  tower: '塔图',
  graph: '知识地图',
  tasks: '课程任务',
  task: '切片变式',
  resources: '资源中心',
  mistakes: '错题本',
  growth: '成长档案',
  bag: '角色备战',
  help: '玩法手册',
  demo: '演示说明',
  courses: '我的课程',
  event: '精英事件',
  video: '切片右边界',
  report: '战报',
  why: '推荐依据',
  battle: '战斗',
  grades: '成绩',
  progress: '进度',
  skill: '能力',
  quiz: '正式测验',
  drill: '专项',
  prep: '战前准备',
  archive: '战报',
  reportold: '历史战报',
  pause: '暂停',
  try: '护盾演练',
  newrun: '开局预览',
  solo: '自主练习',
  rest: '篝火',
  shop: '书商',
  mistake: '错题详情',
  guide: '新手引导',
  lesson: '课程导论',
  roundErrors: '本场错题',
  introK: '索引',
  sliceK: '列表切片',
  listK: '列表推导式',
  grade: '成绩详情',
  plan: '备战',
  results: '专项结果',
  boss: '战斗',
}
function go(p, mode = 'push') {
  if (mode === 'root') s.history = []
  else if (mode === 'push' && s.page !== p) s.history.push(s.page)
  s.history = s.history.slice(-18)
  s.page = p
  draw(true)
}
function parent() {
  return s.history.at(-1) || 'home'
}
function back() {
  go(s.history.pop() || 'home', 'replace')
}
function origin(p, trail = ['home']) {
  s.history = trail
  s.page = p
  draw(true)
}
const backBtn = () => link('back', icon('back') + '返回' + (names[parent()] || '上一页'))
function head() {
  return `<header><div class="row">${btn(
    'bag',
    '<span class="avatar"></span><span><b>林小满</b><small>角色 · 备战</small></span>',
    'user'
  )}${btn(
    'courses',
    icon('book') + 'Python 程序设计  ⌄',
    'course'
  )}</div><div class="row stats"><span aria-label="本局生命"><i class="heart">${icon('life')}</i>${
    s.hp
  } / 100</span><span aria-label="本局金币">${icon('coin')}${s.gold}</span>${btn(
    'bag',
    icon('pack'),
    'gold',
    'aria-label="背包" title="背包"'
  )}${btn('help', icon('help'), 'gold', 'aria-label="玩法手册" title="玩法手册"')}${btn(
    'demo',
    '离线演示',
    'demo'
  )}</div></header>`
}
function dock() {
  return `<nav class="dock" aria-label="学生导航">${[
    ['home', 'home', '营地'],
    ['graph', 'map', '知识地图'],
    ['tasks', 'task', '课程任务'],
    ['resources', 'book', '资源中心'],
    ['mistakes', 'error', '错题本'],
    ['growth', 'growth', '成长档案'],
  ]
    .map(([p, i, t]) =>
      btn(
        'nav:' + p,
        icon(i) + t + (p === 'tasks' && !s.submitted ? '<span class="mark"></span>' : ''),
        p === s.page ||
          (p === 'growth' && ['skill', 'grades', 'archive', 'progress'].includes(s.page)) ||
          (p === 'tasks' && ['quiz', 'task', 'confirm'].includes(s.page))
          ? 'active'
          : ''
      )
    )
    .join('')}</nav>`
}
function frame(label, t, html, narrow = true) {
  return `<section class="page ${narrow ? 'narrow' : ''}">${
    [
      'report',
      'reportold',
      'mistake',
      'video',
      'roundErrors',
      'results',
      'try',
      'reset',
      'quiz',
      'confirm',
      'demo',
      'giveup',
      'pause',
      'purchase',
      'solo',
      'guide',
      'help',
      'bag',
      'direct',
      'plan',
      'rest',
      'shop',
      'lesson',
      'grade',
      'newrun',
    ].includes(s.page)
      ? ''
      : '<div class="spread subhead">' + backBtn() + '</div>'
  }<div class="glass inner"><div class="eyebrow">${label}</div><h1>${t}</h1>${html}</div></section>`
}
const mark = (x) => `<span class="tag">${x}</span>`
function home() {
  const ref = s.drilled >= 2,
    skip = s.skipped
  return `<div class="stage"><div class="place"><div class="eyebrow">第一章　·　序列之塔</div><h1>星火营地</h1>${link(
    'guide',
    '新手指引 ' + icon('arr')
  )}</div><div class="ground"></div><div class="hero"></div><button class="actorHot" data-a="actor" aria-label="查看角色与背包" title="查看角色与背包"></button><button class="gateHot" data-a="gate" aria-label="进入塔门" title="进入塔门"></button><div class="compass"><section class="glass intel">${space(
    `<span class="headline">${icon('eye')} 学习建议</span>`,
    link('why', '为什么推荐')
  )}<h2>${
    skip ? '回顾索引与负数下标' : ref ? '列表切片 · 检查学习成果' : '读懂列表切片的右边界'
  }</h2><p>${
    skip
      ? '从最后一个元素往回数，试试负索引。'
      : ref
      ? '专项已答对 ' + s.drilled + ' / 3 题，看看对应的知识点。'
      : '上次测验得分率 40%，你回看了这一段 2 次。'
  }</p>${space(
    link(
      skip ? 'introK' : ref ? 'sliceK' : 'video',
      icon(skip || ref ? 'map' : 'play') + (skip || ref ? '查看知识点' : '看 30 秒片段')
    ),
    link('skip', skip ? '恢复建议' : '换一个')
  )}<div class="metrics">${btn('progress', '<small>已掌握</small><b>1 / 3</b>', 'metric')}${btn(
    'grades',
    '<small>成绩趋势</small><b>80% <span class="red">↘ 40%</span></b>',
    'metric'
  )}${btn(
    'tasks',
    `<small>任务完成</small><b>${s.submitted ? '3' : '2'} / 3</b>`,
    'metric'
  )}</div>${btn(
    'task',
    `<span>${icon(s.submitted ? 'check' : 'task')}切片变式</span><small>${
      s.submitted ? '已提交 · 待批改' : '12 月 19 日 20:00 截止'
    } ›</small>`,
    'todo'
  )}</section><section class="door">${space(
    `<h3>${
      ended() ? (s.hp ? '已登顶' : '本局结束') : title(active()) + '　·　' + rooms[active()][1]
    }</h3>`,
    link('bag', icon('shield') + '备战')
  )}${btn(
    'resume',
    icon(ended() ? 'growth' : 'sword') +
      (ended()
        ? '查看本局战报'
        : s.battle
        ? s.battle.feed
          ? '查看第 ' + (s.battle.i + 1) + ' 题反馈'
          : '继续第 ' + (s.battle.i + 1) + ' / ' + s.battle.total + ' 题'
        : s.lockDrill
        ? '继续备战专项'
        : '继续登塔'),
    'primary big'
  )}</section></div></div>`
}
function tower() {
  const n = s.focus,
    r = rooms[n],
    st = status(n),
    side = route.indexOf(n) < 0
  const edges = [
    ['intro', 'elite'],
    ['intro', 'rest', 1],
    ['intro', 'shop', 1],
    ['elite', 'list'],
    ['list', 'boss'],
  ]
    .map(([a, b, opt]) => {
      let x = rooms[a][5],
        y = rooms[a][6],
        u = rooms[b][5],
        v = rooms[b][6]
      return `<path d="M${x} ${y}C${x} ${y - 10},${u} ${
        v + 11
      },${u} ${v}" fill="none" vector-effect="non-scaling-stroke" stroke="${
        opt ? '#876645' : status(a) === 'done' ? '#42605a' : '#80552a'
      }" stroke-width="${opt ? 2 : 3}" stroke-dasharray="${opt ? '6 7' : 'none'}"/>`
    })
    .join('')
  const markers = Object.entries(rooms)
    .map(([k, [t, , q, h, i, x, y]]) =>
      btn(
        'focus:' + k,
        `<span class="coin">${icon(status(k) === 'done' ? 'check' : i)}</span><b>${
          status(k) === 'locked' ? icon('lock') : ''
        }${t}</b>`,
        `token ${k} ${status(k)} ${k === n ? 'focus' : ''}`,
        `style="left:${x}%;top:${y}%" aria-pressed="${k === n}" aria-label="${t}，${
          { locked: '未开放', open: '可进入', done: '已完成' }[status(k)]
        }"`
      )
    )
    .join('')
  let text =
    st === 'locked'
      ? `还需要完成${route
          .slice(s.next, side ? 1 : route.indexOf(n))
          .map(title)
          .join('、')}。现在可以先查知识，或点亮下一步。`
      : st === 'done'
      ? '你已经走过这里。重温知识不消耗生命，也不会重复获得金币。'
      : n === 'shop'
      ? '书商收集旅人带来的金币。可以买护盾，也能先存着留给首领。'
      : n === 'rest'
      ? `休息可恢复最多 20 生命，本局${s.rest ? '已经休息过' : '还可以休息一次'}。`
      : n === 'elite'
      ? '守书鸮会在你答错时反击。可以先练三题换取优势，也可以直攻争取额外金币。'
      : n === 'boss'
      ? '必须在题包结束前击败首领。题目涵盖本章的三个知识点。'
      : '读懂问题，连续答对可以提高攻击力。答完仍有体力即可通关。'
  let action = ended()
    ? main('archive', '查看战报')
    : s.battle
    ? main('resume', '返回进行中的战斗')
    : st === 'locked'
    ? main('focus:' + active(), '定位' + title(active()))
    : st === 'done'
    ? main('graph', '查看知识地图')
    : side
    ? main(n, '进入' + r[0])
    : n === 'elite' && !s.strategy
    ? main('event', '查看精英事件')
    : s.lockDrill
    ? main('resume', '继续专项')
    : main('prep', '准备挑战')
  return `<section class="stageMap"><div class="paper"><b class="maptitle">序列之塔</b><svg class="mapline" viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true">${edges}</svg>${markers}<div class="legend"><div>━━　必经路线</div><div>┄┄　可选补给</div></div></div><div id="mapinfo" class="glass mapinfo">${space(
    '<span class="eyebrow">第一章　/　塔图</span>',
    parent() === 'home' ? link('nav:home', '回营地') : backBtn()
  )}<h1>${r[0]}</h1>${mark(
    r[1] + ' · ' + { open: '可进入', locked: '未开放', done: '已通过' }[st]
  )}${line}<p>${text}</p>${
    !side && st === 'open'
      ? `<div class="tray">${space('题量', `<strong>${r[2]} 题</strong>`)}${space(
          '敌方生命',
          `<strong>${r[3]}</strong>`
        )}${space('答错一次', '<span class="red">−12 体力</span>')}</div>`
      : ''
  }${group(
    action +
      btn(
        n === 'intro' ? 'introK' : n === 'elite' ? 'sliceK' : n === 'list' ? 'listK' : 'graph',
        '查看知识点'
      )
  )}${line}<small>本局已完成 ${s.next} / 4 场挑战 · ${link(
    'help',
    '地图与战斗说明'
  )}</small></div></section>`
}
// 离线示例题。正式环境只在服务端保存正确答案。
const Q = [
  [
    'a = [2, 4, 6, 8]，a[1:3] 是什么？',
    ['[4, 6]', '[4, 6, 8]', '[2, 4]'],
    0,
    '取下标 1 和 2，到 3 之前停下。',
  ],
  [
    'a = [2, 4, 6, 8]，a[:2] 是什么？',
    ['[2, 4, 6]', '[2, 4]', '[4, 6]'],
    1,
    '省略起点时，从第一个元素开始取。',
  ],
  ['a = [2, 4, 6, 8]，a[-2:] 是什么？', ['[4, 6]', '[8]', '[6, 8]'], 2, '从倒数第二位一直取到末尾。'],
  [
    'a = [1, 3, 5, 7, 9]，a[1:4:2] 是什么？',
    ['[3, 7]', '[1, 5]', '[3, 5, 7]'],
    0,
    '从下标 1 开始，每次前进 2，在 4 前停下。',
  ],
  [
    'a = [1, 3, 5, 7]，a[2:2] 是什么？',
    ['[5]', '[]', '报错'],
    1,
    '起点等于终点，没有任何元素会被取出。',
  ],
  ['a = [1, 3, 5]，a[::-1] 是什么？', ['[1, 3]', '[]', '[5, 3, 1]'], 2, '负步长让取值方向反转。'],
  ['[x * 2 for x in [1, 2]] 的结果？', ['[2, 4]', '[1, 2, 1, 2]', '[1, 4]'], 0, '每个元素分别乘 2。'],
  [
    '[x for x in range(4) if x % 2] 的结果？',
    ['[0, 2]', '[1, 3]', '[2, 4]'],
    1,
    '余数为 1 时保留奇数。',
  ],
  ['[x + 1 for x in []] 的结果？', ['[1]', '报错', '[]'], 2, '输入为空，没有元素参与计算。'],
  [
    '[x*x for x in range(3)] 的结果？',
    ['[0, 1, 4]', '[1, 4, 9]', '[0, 2, 4]'],
    0,
    'range(3) 生成 0、1、2。',
  ],
  ['[i for i in [3, 1, 3] if i > 1] 的结果？', ['[3]', '[3, 3]', '[1]'], 1, '逐个筛选，保留重复值。'],
  ['a = [7, 8, 9]，a[0] 是多少？', ['7', '8', '9'], 0, '下标从 0 开始。'],
  ['a = [7, 8, 9]，a[-1] 是多少？', ['7', '9', '8'], 1, '−1 指向末尾。'],
  [
    'a = [7, 8, 9]，a[3] 会怎样？',
    ['返回 9', '返回空值', '索引越界'],
    2,
    '长度为 3，最后的正下标是 2。',
  ],
  ['a = [7, 8, 9]，a[-2] 是多少？', ['8', '9', '7'], 0, '从末尾向前走一位。'],
  ['a = [7, 8, 9]，a[len(a)-1] 是多少？', ['8', '9', '越界'], 1, '长度减一是末尾下标。'],
  [
    'a = [0, 1, 2, 3, 4]，哪一种切片返回 [1, 2, 3]？',
    ['a[1:3]', 'a[1:4]', 'a[2:4]'],
    1,
    '目标下标为 1、2、3。',
  ],
  ['a = [0, 1, 2, 3, 4]，a[2:4] 是什么？', ['[2, 3]', '[2, 3, 4]', '[1, 2]'], 0, '取下标 2、3。'],
  [
    'a = [0, 1, 2, 3, 4]，a[3:8] 是什么？',
    ['报错', '[3, 4]', '[3]'],
    1,
    '正步长切片的终点超出长度时，取到末尾即可。',
  ],
  ['a = [0, 1, 2, 3, 4]，a[:-1] 有几项？', ['2', '3', '4'], 2, '切到最后一个元素之前，共 4 项。'],
]
const sets = {
    intro: [11, 12, 13, 14, 15],
    elite: [0, 1, 2, 3, 4, 5],
    list: [6, 7, 8, 9, 10],
    boss: [11, 1, 8, 3, 12, 5, 6, 10],
  },
  kps = ['索引', '列表切片', '列表推导式'],
  topics = ['introK', 'sliceK', 'listK'],
  qsOf = (i) => (i >= 11 && i <= 15 ? 0 : i >= 6 && i <= 10 ? 2 : 1)
const choose = (id, v, cmd) =>
  `<div class="question">${Q[id][0]}</div>` +
  Q[id][1]
    .map((t, i) =>
      btn(
        `${cmd}:${i}`,
        `<strong>${'ABC'[i]}</strong>${t}`,
        'choice ' + (v === i ? 'selected' : ''),
        `aria-pressed="${v === i}"`
      )
    )
    .join('')
const shields = () => [s.inv[0], s.inv[1], active() === 'elite' ? s.shield : 0],
  shieldName = ['不用盾', '轻盾 8', '强盾 12', '专项盾 12'],
  canUse = (i) => !i || shields()[i - 1] > 0
function shieldButtons(v) {
  return `<div class="buttons">${shieldName
    .map((t, i) =>
      canUse(i)
        ? btn(
            'shield:' + i,
            t + (i ? ' ×' + shields()[i - 1] : ''),
            'btn ' + (v === i ? 'selected' : ''),
            `aria-pressed="${v === i}"`
          )
        : ''
    )
    .join('')}</div>`
}
function remember(id, answer, src) {
  s.mistakes.unshift({ id, answer, src, run: s.rev, round: s.archive.length })
}
function finish(won, skip = false, giveup = false) {
  const n = active(),
    b = s.battle || { right: 3, i: 3, total: 3, hits: [] },
    dead = b.enemy === 0,
    bonus = won && !skip && s.strategy === 'direct' && n === 'elite' ? 10 : 0,
    coins = won ? (n === 'boss' ? 20 : n === 'elite' ? 15 : 10) + (dead ? 5 : 0) + bonus : 0
  let gain = 0
  if (!won) {
    s.hp = Math.max(0, s.hp - 25)
    s.streak = 0
  } else {
    if (!skip && ++s.streak % 3 === 0) {
      gain = Math.min(100 - s.hp, 10)
      s.hp += gain
    }
    s.gold += coins
    s.next++
    s.strategy = ''
    s.shield = 0
    s.lockDrill = null
  }
  let r = {
    n,
    round: s.archive.length,
    won,
    skip,
    giveup,
    coins,
    dead,
    bonus,
    gain,
    run: s.rev,
    right: b.right,
    i: b.i,
    total: b.total,
    hits: b.hits,
    heal: b.heal || 0,
  }
  s.archive.unshift(r)
  s.runReports.unshift(r)
  s.battle = null
  s.focus = active() || 'boss'
  s.prep = 0
  origin('report')
}
function begin() {
  if (ended() || s.battle || s.lockDrill) return
  let n = active()
  s.battle = {
    n,
    i: 0,
    total: rooms[n][2],
    energy: 30,
    enemy: rooms[n][3],
    pick: null,
    feed: '',
    streak: 0,
    right: 0,
    heal: 0,
    hits: [],
    shield: canUse(s.prep) ? s.prep : 0,
  }
  s.prep = 0
  origin('battle')
}
// 确认出招才消耗护盾。反馈期间不能重答。
function hit() {
  const b = s.battle
  if (!b || b.pick === null || b.feed) return
  let id = sets[b.n][b.i],
    ok = b.pick === Q[id][2],
    damage = 0,
    shield = b.shield,
    heal = 0,
    after = b.enemy === 0
  if (shield === 3) s.shield--
  else if (shield) s.inv[shield - 1]--
  if (ok) {
    b.right++
    b.streak++
    if (after) {
      heal = Math.min(5, 100 - s.hp)
      s.hp += heal
      b.heal += heal
    } else {
      damage = Math.min(b.enemy, Math.min(16, 8 + 2 * b.streak))
      b.enemy -= damage
    }
  } else {
    b.streak = 0
    if (!after) b.energy = Math.max(0, b.energy - (shield === 1 ? 4 : shield ? 0 : 12))
    remember(id, b.pick, '登塔 · ' + title(b.n))
  }
  let msg = ok
    ? after
      ? '追击答对 · 生命 +' + heal
      : '命中 ' + damage + ' 点 · ' + b.streak + ' 连击' + (!b.enemy ? ' · 已击败' : '')
    : after
    ? '追击答错 · 不再受伤'
    : shield
    ? '答错 · 护盾抵消 ' + (shield === 1 ? 8 : 12) + ' · 连击归零'
    : '答错 · 体力 −12 · 连击归零'
  b.hits.push({ id, ok, msg, shield })
  b.feed = msg + '。' + Q[id][3]
  draw()
}
function figures(n, cast = false, dead = false, guard = false) {
  const type = n === 'boss' ? 'warden' : n === 'elite' ? 'professor' : 'grimoire'
  return `<div class="actors ${type} ${dead ? 'defeated' : ''}" aria-hidden="true"><div class="player ${
    guard ? 'defending' : cast ? 'casting' : ''
  }"></div><div class="rival"></div></div>`
}
function encounter() {
  const options = [
    ['video', '先看例题', '回看 30 秒，不影响之后的选择', 'book'],
    ['plan', '先练三题', '全对过关得 15 金，答对两题获得护盾', 'shield'],
    ['direct', '直接迎战', '放弃专项奖励，通关多得 10 金', 'sword'],
  ]
  return `<section class="sceneTalk encounter"><div class="screenTop">${backBtn()}<b>列表切片　·　精英事件</b>${btn(
    'try',
    '试一次护盾',
    'smallAction'
  )}</div>${figures(
    'elite',
    true
  )}<div class="talkBase"><section class="speech"><div class="speaker"><h1>守书鸮</h1><span>教室守卫</span></div><p class="words">翻到切片那一页。<br>先练三道题，还是直接和我比一场？</p><p class="minor">我有 42 点生命。答错一次，你会损失 12 点体力。</p></section><section class="responses">${options
    .map(([a, t, d, i]) =>
      btn(a, `${icon(i)}<span><b>${t}</b><small>${d}</small></span>${icon('arr')}`, 'reply story')
    )
    .join('')}</section></div></section>`
}
function battle() {
  const b = s.battle,
    id = sets[b.n][b.i],
    off = b.pick === null,
    over = b.energy === 0 || b.i === b.total - 1,
    after = b.enemy === 0
  const [source, answers, correct, explanation] = Q[id]
  const question = source.includes('，')
    ? source
        .split('，')
        .map((t, i) => `<span class="qline">${i ? t : `<code>${t}</code>`}</span>`)
        .join('')
    : source
  const tip = after
    ? '追击时答对最多恢复 5 点生命，答错不受伤。'
    : b.n === 'boss'
    ? '答完全部题目，并击败首领。'
    : '答完全部题目且体力大于 0 即可通过。'
  const intent = after
    ? '已击败，继续追击'
    : !b.energy
    ? '本场结束'
    : b.feed
    ? '本题已结算'
    : b.shield
    ? '答错扣 ' + (b.shield === 1 ? 4 : 0) + ' 体力，已计护盾'
    : '答错扣 12 体力'
  const who = b.n === 'boss' ? '序列守卫' : b.n === 'elite' ? '守书鸮' : '书页精灵'
  const selector = answers
    .map((t, i) =>
      btn(
        'pick:' + i,
        `<span class="opt">${'ABC'[i]}</span><span>${t}</span><span class="pickmark">${
          b.pick === i ? '✓' : ''
        }</span>`,
        'reply ' + (b.pick === i ? 'selected' : ''),
        `aria-pressed="${b.pick === i}"`
      )
    )
    .join('')
  const gear =
    !b.feed && !after && shields().some(Boolean)
      ? `<div class="gear">${shieldButtons(b.shield)}<small>${
          b.shield ? '出招消耗 1 张，答对也会用掉。' : '本题不用盾。'
        }</small></div>`
      : ''
  const message = b.feed
    ? `<div class="words resultText">${
        b.feed.split('。')[0]
      }</div><p class="explain">${explanation}</p><p class="minor">你的答案　${answers[b.pick]}${
        b.shield ? '　已使用' + shieldName[b.shield] : ''
      }</p>`
    : `<div class="words">${question}</div><p class="minor">${tip}</p>${gear}`
  const next = b.feed
    ? `<div class="battleNote"><small>${b.pick === correct ? '回答正确' : '正确答案'}</small><b>${
        'ABC'[correct]
      }　${answers[correct]}</b></div>${btn(
        'next',
        (over ? '查看战报' : after ? '继续追击' : '下一题') + icon('arr'),
        'sendAnswer'
      )}`
    : `${selector}${btn('hit', '确认出招 ' + icon('arr'), 'sendAnswer', off ? 'disabled' : '')}`
  return `<section class="sceneTalk fight"><div class="battleTop"><div class="battleHud"><div class="meter"><strong>林小满</strong><span>体力 ${
    b.energy
  } / 30</span></div>${bar(b.energy, 30)}<small>本局生命 ${s.hp}　·　连击 ${
    b.streak
  }</small></div><div class="roundName"><b>${b.n === 'boss' ? '序列之塔' : title(b.n)}</b><small>第 ${
    b.i + 1
  } 题　/　共 ${b.total} 题</small></div><div class="battleHud foe"><div class="meter"><strong>${
    b.n === 'boss' ? '最终首领' : who
  }</strong><span>生命 ${b.enemy} / ${rooms[b.n][3]}</span></div>${bar(
    b.enemy,
    rooms[b.n][3],
    true
  )}<small>${intent}</small></div>${btn('pause', 'Ⅱ　暂停', 'pauser')}</div>${figures(
    b.n,
    !!b.feed && b.pick === correct,
    after,
    b.shield && (!b.feed || b.pick !== correct)
  )}<div class="talkBase"><section class="speech" aria-live="polite"><div class="speaker"><h1>${who}</h1><span>${
    after ? '追击练习' : b.n === 'boss' ? '单选' : rooms[b.n][1] + '　·　单选'
  }</span></div>${message}</section><section class="responses">${next}</section></div></section>`
}
function drillPage() {
  let d = s.bound ? s.lockDrill : s.free
  return frame(
    s.bound ? '精英备战　/　绑定列表切片' : '自主练习　/　不计正式成绩',
    '切片专项 · ' + (d.i + 1) + ' / 3',
    `<p>${
      s.bound ? '首次交卷决定本关效果，退出可继续。' : '本次只记学习结果，不领取登塔奖励。'
    }</p>${choose(17 + d.i, d.a[d.i], 'dPick')}${group(
      (d.i ? btn('dBack', '上一题') : '') +
        main('dNext', d.i === 2 ? '提交三题' : '下一题', d.a[d.i] == null ? 'disabled' : '')
    )}`
  )
}
function report(r, old = false) {
  return frame(
    '第 ' + r.run + ' 局　/　' + title(r.n),
    r.skip ? '专项通过' : r.giveup ? '已认输' : r.won ? (r.dead ? '成功击败' : '存活通关') : '挑战失败',
    `<p>${r.right} 题正确，已答 ${r.i} / ${r.total} 题${
      r.i ? '，正确率 ' + Math.round((100 * r.right) / r.i) + '%' : '，暂无正确率'
    }。</p>${note(
      r.won
        ? '金币 +' +
            r.coins +
            '　·　基础 ' +
            (r.coins - r.bonus - (r.dead ? 5 : 0)) +
            (r.dead ? '　击败 +5' : '') +
            (r.bonus ? '　直攻 +10' : '') +
            '　·　生命恢复 ' +
            (r.gain + r.heal)
        : '本场扣除 25 生命。回看错因再挑战，学习记录会保留。',
      !r.won
    )}${r.hits
      .map(
        (h, i) =>
          `<p class="small record"><span>第 ${i + 1} 题</span>　${h.msg}${
            h.shield ? '　用了' + shieldName[h.shield] : ''
          }</p>`
      )
      .join('')}${
      old
        ? ''
        : ended()
        ? note(
            s.hp
              ? '序列之塔已登顶。可以查看本局记录，或重新挑战。'
              : '生命已经耗尽。重开后课程记录仍然保留。'
          )
        : ''
    }${group(
      (old
        ? btn('back', '返回记录')
        : ended()
        ? main('newrun', '新局预览')
        : main('resume', r.won ? '选择下一关' : '返回塔图重试')) +
        (r.hits.some((h) => !h.ok) ? btn('errorsHere', '复盘本场错题') : '')
    )}`
  )
}
function panels(p) {
  switch (p) {
    case 'event':
      return encounter()
    case 'plan':
      return frame(
        '备战　/　列表切片',
        '先练三题',
        `<p>三题全对通过本关，答对两题获得一张本关盾。其他结果仍可正常挑战。</p>${note(
          '领取后锁定备战策略。首份有效答卷决定奖励，重练只能用于学习。此练习不代交作业。'
        )}${group(main('bind', '确认领取三题') + backBtn())}`
      )
    case 'direct':
      return frame(
        '直攻　/　列表切片',
        '用风险换取金币',
        `<p>精英首通 15 金，直攻 +10，击败另 +5。可用背包中的盾。失败扣 25 生命，可以沿用直攻重试。</p>${note(
          '确认后放弃这一关的专项盾与专项跳关机会。',
          true
        )}${group(main('lock', '确认直攻') + btn('back', '重新考虑'))}`
      )
    case 'prep':
      return frame(
        '战前准备　/　' + rooms[active()][1],
        title(active()),
        `<p>${rooms[active()][2]} 题 · 敌方 ${rooms[active()][3]} 生命 · 我方 30 体力。${
          active() === 'boss' ? '必须击败对手。' : '存活至答完即可。'
        }失败扣 25 生命。</p>${note(
          s.strategy === 'direct'
            ? '已选直攻，通关额外 +10 金。'
            : s.shield
            ? '已获得一张本关盾，下面可调整用盾时机。'
            : s.strategy
            ? '已选备战，本次无剩余专项盾。'
            : '连续命中会逐步提高伤害，最高 16 点。'
        )}<h3>第一题用盾</h3>${shieldButtons(s.prep)}<p class="small">${
          shields().some(Boolean)
            ? '战斗中可改选。确认出招时消耗，答对也会消耗。'
            : '目前没有护盾。可以先试试演练。'
        }</p>${group(main('begin', '进入战斗') + btn('try', '护盾演练') + btn('bag', '查看背包'))}`
      )
    case 'pause':
      return frame(
        '暂停　/　进度保存在当前浏览器',
        '暂时歇一歇',
        `<p>${title(active())} · 第 ${s.battle.i + 1} / ${s.battle.total} 题 · 体力 ${
          s.battle.energy
        } / 30 · ${s.battle.feed ? '已判定，等待继续' : '当前选择已保留'}。</p>${group(
          main('resume', '继续战斗') +
            btn('nav:home', '保存并回营地') +
            btn('help', '玩法手册') +
            (!s.battle.feed && s.battle.enemy ? btn('giveup', '认输…') : '')
        )}`
      )
    case 'giveup':
      return frame(
        '本场认输',
        '确定放弃本场吗？',
        `<p>扣除 25 生命，已用物品不返还。只想稍后再打，可以直接保存。</p>${group(
          main('nav:home', '保存并回营地') + btn('lose', '确认认输') + btn('back', '取消')
        )}`
      )
    case 'report':
      return report(s.archive[0])
    case 'reportold':
      return report(s.archive[s.which], true)
    case 'drill':
      return drillPage()
    case 'results': {
      const d = s.lastD
      return frame(
        d.bound ? '精英备战 · 已确认' : '自主练习 · 已记录',
        '答对 ' + d.score + ' / 3 题',
        `${note(
          d.bound
            ? d.score === 2
              ? '获得 12 点本关盾，第一题已预选。'
              : '本次未获得护盾，随时可以正常挑战。'
            : '不改变塔图、金币或正式成绩。'
        )}${d.a
          .map(
            (x, i) =>
              `<p>第 ${i + 1} 题　${
                x === Q[i + 17][2] ? '<em>答对</em>' : '<span class="red">答错</span>'
              }　${Q[i + 17][3]}</p>`
          )
          .join('')}${
          group(
            d.bound
              ? main('toPrep', '返回精英战前')
              : main('back', '返回' + (names[parent()] || '原页面'))
          ) + link('mistakes', '查看错题本')
        }`
      )
    }
    case 'bag':
      return frame(
        '林小满　/　局内背包',
        '角色备战',
        `<p>第 ${s.rev} 局　生命 ${s.hp} / 100　金币 ${s.gold}</p>${bar(
          s.hp
        )}<div class="tray">轻盾 × ${s.inv[0]}　强盾 × ${s.inv[1]}　恢复药 × ${s.inv[2]}　专项盾 × ${
          s.shield
        }</div>${
          s.battle
            ? '本场已开始，请在出招前选盾。'
            : ended()
            ? '本局已结束。'
            : `<h3>下场首题预选</h3>${shieldButtons(
                s.prep
              )}<small>仅做预选，确认出招才消耗。专项盾限本关。</small>`
        }${group(
          (!s.battle && !ended()
            ? btn('loc:shop', '在塔图定位书商') +
              btn('potion', '使用恢复药', 'btn', s.inv[2] && s.hp < 100 ? '' : 'disabled')
            : '') +
            btn('archive', '查看战报') +
            backBtn()
        )}`
      )
    case 'shop':
      return frame(
        '可选补给　/　持有 ' + s.gold + ' 金',
        '塔下书商',
        `<p>本局有效。每题最多出一张盾，选好后可在提交前撤下。</p>${[
          '轻盾 · 抵消 8 伤害',
          '强盾 · 抵消 12 伤害',
          '恢复药 · 回复最多 20 生命',
        ]
          .map((x, i) =>
            entry(
              'buy:' + i,
              x,
              '已持有 ' + s.inv[i] + ' 件',
              s.gold >= (i ? 20 : 10) ? (i ? 20 : 10) + ' 金' : '金币不足'
            )
          )
          .join('')}${group(btn('bag', '查看背包') + btn('back', '返回塔图'))}`
      )
    case 'purchase':
      return frame(
        '确认交易',
        '购买' + ['轻盾', '强盾', '恢复药'][s.item],
        `<p>本次扣除 ${s.item ? 20 : 10} 金。余额将为 ${s.gold - (s.item ? 20 : 10)} 金。</p>${group(
          main('pay', '确认购买') + btn('back', '取消')
        )}`
      )
    case 'rest':
      return frame(
        '可选补给　/　每局一次',
        '篝火休憩',
        `<p>你有 ${s.hp} / 100 生命。${
          s.rest
            ? '已经在这里休整过。'
            : '本次可以恢复 ' + Math.min(20, 100 - s.hp) + ' 生命。满血时保留机会。'
        }</p>${bar(s.hp)}${group(
          main('heal', '休息一次', s.hp === 100 || s.rest ? 'disabled' : '') +
            btn('mistakes', '复习错题') +
            btn('back', '返回塔图')
        )}`
      )
    case 'newrun':
      return frame(
        '开局预览　/　4 场挑战',
        '从索引重新出发',
        `<p>从 100 生命、0 金币和空背包开始。原战报、课程任务、错题和成绩继续保留。每次失败扣 25 生命。</p>${group(
          main('start', '确认开启新局') + btn('back', '暂不开局')
        )}`
      )
  }
}
function tabs(p) {
  return (
    '<div class="tabs">' +
    ['progress', 'grades', 'skill', 'archive']
      .map((k) => btn('tab:' + k, names[k], p === k ? 'active' : ''))
      .join('') +
    '</div>'
  )
}
// 学习页和演示设置。
function learn(p) {
  switch (p) {
    case 'home':
      return home()
    case 'tower':
      return tower()
    case 'battle':
      return battle()
    case 'courses':
      return frame(
        '我的课程　/　1 门',
        'Python 程序设计',
        '<p>从下标、切片到列表推导式，学习序列操作。此演示账号只展示一门课程。</p>' +
          entry('nav:home', '星火营地', '已掌握 1 / 3', '回到本课') +
          entry('graph', '课程章节', '第一章 · 序列操作') +
          entry('tasks', '课程任务', '查看本人已分配的任务')
      )
    case 'why':
      return frame(
        '学习向导　/　规则建议',
        s.skipped ? '为什么回顾索引？' : '为什么先练切片？',
        s.skipped
          ? `<p>你暂时跳过了列表切片。索引是它的先修知识，可以先回顾负数下标。</p>${group(
              main('introK', '回顾索引') + btn('skip', '恢复建议')
            )}`
          : `<p>上次测验得分率低于 60%。两次回看只是一条线索，可以结合错题再判断。</p>${entry(
              'grades',
              '切片测验 · 8 / 20',
              '12 月 17 日已发布',
              '看成绩'
            )}${entry('sliceK', '掌握度 55%', '薄弱 · 先修索引已掌握', '去地图')}${entry(
              'video',
              '切片右边界 · 02:00 – 02:30',
              '同一段回看 2 次',
              '看片段'
            )}${entry(
              'task',
              '切片变式',
              s.submitted ? '已提交，等待批改' : '还有一项关联任务待交',
              '看任务'
            )}${group(
              btn('feedback:1', '有用', 'btn ' + (s.feedback === '1' ? 'selected' : '')) +
                btn('feedback:2', '不太有用', 'btn ' + (s.feedback === '2' ? 'selected' : '')) +
                btn('skip', '换一个')
            )}`
      )
    case 'tasks':
      return frame(
        '课程任务　/　正式记录',
        '本课任务',
        `<p>完成 ${s.submitted ? '3' : '2'} / 3 · ${
          s.submitted ? '1 项待批改' : '1 项待交'
        }。不需要通关就能交作业。</p>${bar(s.submitted ? 100 : 66.67)}${entry(
          'task',
          '切片变式　·　503',
          '测验　12 月 19 日 20:00 截止',
          s.submitted ? '待批改' : '待提交'
        )}${entry('grade:1', '切片测验　·　502', '已批改 · 12 月 17 日', '8 / 20')}${entry(
          'grade:0',
          '索引练习　·　501',
          '已批改 · 12 月 15 日',
          '16 / 20'
        )}`
      )
    case 'task':
      return frame(
        '课程任务　/　测验 503',
        '切片变式',
        `<p>2026 年 12 月 19 日 20:00 截止（北京时间）<br>第 1 章 · 列表切片 · 1 题 · 满分 20 分</p>${
          s.submitted
            ? note(
                '演示提交成功 · 待批改<br>编号 DEMO-503-01　·　第 1 次<br>2026-12-18 12:01　·　成绩发布后计入趋势。'
              )
            : warn('这是正式任务的模拟流程。仅有一次提交机会，点击确认后不可修改。')
        }<p>演示时钟固定在 12 月 18 日。不会向课程平台发送答卷。</p>${group(
          (s.submitted ? '' : main('quiz', s.quiz == null ? '开始测验' : '继续测验')) +
            btn('nav:tasks', '任务列表') +
            btn('nav:home', '回营地')
        )}`
      )
    case 'quiz':
      return frame(
        '模拟正式测验　/　1 题',
        '切片变式',
        choose(16, s.quiz, 'quizpick') +
          '<small>草稿保存在本机，尚未提交。</small>' +
          group(
            main('confirm', '核对答卷', s.quiz === null ? 'disabled' : '') +
              btn('back', '保留草稿并退出')
          )
      )
    case 'confirm':
      return frame(
        '切片变式　/　最后确认',
        '确认提交这份测验？',
        `<p>已答 1 / 1　·　你的选择为 ${Q[16][1][s.quiz]}</p>${note(
          '提交后剩余 0 次。此为演示，未接入真实课堂。',
          true
        )}${group(main('send', '确认正式提交') + btn('back', '返回修改'))}`
      )
    case 'graph':
      return frame(
        '知识地图　/　先修关系',
        '第一章 · 序列操作',
        `<p>沿箭头浏览先修关系。锁住的关卡也可以提前学习。</p><div class="tray">索引　→　列表切片　→　列表推导式</div>${entry(
          'introK',
          '✓　索引',
          '已掌握 · 90%',
          '查看'
        )}${entry('sliceK', '◇　列表切片', '薄弱 · 55%', '补弱')}${entry(
          'listK',
          '○　列表推导式',
          '未评估',
          '预习'
        )}${group(btn('toTower', '查看本局塔图') + btn('skill', '能力分析'))}`
      )
    case 'introK':
    case 'sliceK':
    case 'listK': {
      let i = topics.indexOf(p)
      return frame(
        '知识点　/　' + ['已掌握 90%', '薄弱 55%', '未评估'][i],
        kps[i],
        `<p>${
          [
            '下标从 0 开始。a[-1] 指向最后一项，a[-2] 指向倒数第二项。',
            'a[start:stop] 包含起点，不包含终点。',
            '[x * 2 for x in [1, 2]] 会遍历输入并逐一计算，得到 [2, 4]。',
          ][i]
        }</p>${line}${i ? entry(topics[i - 1], '先修 · ' + kps[i - 1], '查看先修内容') : ''}${
          i < 2 ? entry(topics[i + 1], '后继 · ' + kps[i + 1], '查看接下来的内容') : ''
        }${
          i === 1
            ? entry('task', '切片变式', s.submitted ? '已交待批' : '未提交') +
              entry('video', '切片右边界', '推荐片段 · 30 秒')
            : ''
        }${group(
          (i === 1 ? main('solo', '自主练三题') : '') +
            btn('loc:' + route[i], '在塔图定位') +
            btn('back', '返回来源')
        )}`
      )
    }
    case 'resources':
      return frame(
        '资源中心　/　第一章',
        '课堂书架',
        entry('video', '切片右边界', '上传资源 701　·　02:00 – 02:30', '看示例') +
          entry('lesson', 'Python 课程导论', '课时 1　·　' + (s.read ? '已阅读' : '阅读材料'), '阅读') +
          entry('graph', '按知识点找材料', '按先修顺序浏览章节', '去地图')
      )
    case 'lesson':
      return frame(
        '课时 1　/　阅读材料',
        'Python 课程导论',
        `<p>列表以方括号表示，元素有顺序，可以按位置读取。先找到元素的下标，再决定取一个还是一段。</p>${warn(
          '<span class="code">a = [10, 20, 30]<br>a[0]　 # 10<br>a[1:]　# [20, 30]</span>'
        )}${
          group(s.read ? mark('已确认阅读') : main('read', '确认读完')) +
          group(btn('introK', '学习索引') + btn('back', '返回来源'))
        }`
      )
    case 'video': {
      let i = s.stop || 3
      return frame(
        '资源 701　/　02:00 – 02:30',
        '切片右边界',
        `<p>片段交互示例 · 试着改变右边界，观察取到了哪些元素。</p><div class="tray"><span class="code">a[1:${i}]</span><div class="slices">${[
          0, 1, 2, 3, 4,
        ]
          .map(
            (j) =>
              `<span class="${j >= 1 && j < i ? 'lit' : ''}"><small>${j}</small><em>${
                (j + 1) * 10
              }</em></span>`
          )
          .join('')}</div><div class="code">→ [${[20, 30, 40]
          .slice(0, i - 1)
          .join(', ')}]</div></div>${space(
          '<span>右边界</span>',
          '<div class="row">' +
            [2, 3, 4].map((j) => btn('stop:' + j, j, 'btn ' + (i === j ? 'selected' : ''))).join('') +
            '</div>'
        )}${note(
          '取到下标 ' + (i - 1) + ' 就停下，下标 ' + i + ' 本身不包含在结果里。'
        )}<small>这里用手动示例展示片段内容，不计真实播放时长。</small>${group(
          parent() === 'event'
            ? main('plan', '进入本关备战') + btn('back', '返回精英事件')
            : main('solo', '自主练三题') + btn('back', '返回' + (names[parent()] || '来源'))
        )}`
      )
    }
    case 'solo':
      return frame(
        '自主练习　/　列表切片',
        '练习前确认',
        `<p>三道题，约两分钟。练习会保留错因，不改变正式分数、金币和通关进度。</p>${group(
          main('free', s.free ? '继续自由练习' : '开始自由练习') + btn('back', '先返回')
        )}`
      )
    case 'mistakes':
    case 'roundErrors': {
      let items = s.mistakes.map((m, j) => ({ ...m, j }))
      if (p === 'roundErrors') {
        const r = s.archive[s.which]
        items = items
          .filter((m) => m.round === r.round && m.run === r.run && m.src === '登塔 · ' + title(r.n))
          .slice(0, r.hits.filter((h) => !h.ok).length)
      }
      return frame(
        '错题本　/　学习记录',
        p === 'mistakes' ? '我的错题' : '本场复盘',
        items
          .map((m) =>
            entry(
              'mistake:' + m.j,
              kps[qsOf(m.id)] + ' · ' + m.src,
              Q[m.id][0],
              m.corrected ? '已订正' : '看错因'
            )
          )
          .join('') +
          (p === 'mistakes'
            ? entry('grade:1', '切片测验 · 课堂记录', '本次只开放成绩，正式卷答案未公开', '看成绩')
            : '') +
          group(btn('back', '返回' + (names[parent()] || '上一页')))
      )
    }
    case 'mistake': {
      let m = s.mistakes[s.mi],
        i = qsOf(m.id)
      return frame(
        '复盘　/　' + m.src,
        kps[i],
        `<p>${Q[m.id][0]}<br>之前选了 ${Q[m.id][1][m.answer]}</p>${note(Q[m.id][3])}${
          m.corrected
            ? mark('原题已订正')
            : choose(m.id, s.repick, 'repick') +
              group(main('fix', '核对订正', s.repick == null ? 'disabled' : ''))
        }${group(
          (i === 1
            ? btn('video', '看对应片段') + btn('solo', '同点再练')
            : btn(topics[i], '回顾知识点')) + btn('back', '返回错题')
        )}`
      )
    }
    case 'grade':
      return frame(
        '已发布成绩　/　任务 ' + (501 + s.g),
        s.g ? '切片测验' : '索引练习',
        `<h2>${s.g ? '8 / 20 · 40%' : '16 / 20 · 80%'}</h2><p>12 月 ${
          s.g ? 17 : 15
        } 日发布 · 第一次提交。此试卷未开放标准答案。</p>${group(
          main(topics[s.g], '查看关联知识点') + btn('back', '返回来源')
        )}`
      )
    case 'growth':
    case 'progress':
    case 'grades':
    case 'skill':
    case 'archive': {
      let k = p === 'growth' ? 'progress' : p
      return frame(
        '成长档案　/　Python 程序设计',
        names[k],
        tabs(k) +
          (k === 'progress'
            ? `<h3>已掌握 1 / 3 · 已评估 2 / 3</h3>${bar(
                33.33
              )}<p>索引已掌握，列表切片薄弱，列表推导式还没有评估。</p>${entry(
                'graph',
                '知识点状态',
                '查看先修与证据',
                '去地图'
              )}${entry(
                'tasks',
                '已完成 ' + (s.submitted ? 3 : 2) + ' / 3 项任务',
                '正式提交和批改记录'
              )}${
                s.drilled != null
                  ? note('最近一次切片专项答对 ' + s.drilled + ' / 3。掌握度等待课程系统更新。')
                  : ''
              }`
            : k === 'grades'
            ? `<h3>80%　↘　40%</h3><p>最近两次已发布测验 · 满分均为 20 分</p>${entry(
                'grade:0',
                '12 月 15 日　索引练习',
                '得分率 80%',
                '16 / 20'
              )}${entry('grade:1', '12 月 17 日　切片测验', '得分率 40%', '8 / 20')}${
                s.submitted ? entry('task', '切片变式', '已交待批，不计入趋势', '查看回执') : ''
              }`
            : k === 'skill'
            ? `<h3>序列操作　72.5%</h3>${bar(
                72.5
              )}<p>已评估 2 / 2 个支撑点。等权计算 (90 + 55) ÷ 2。</p>${entry(
                'introK',
                '索引',
                '已掌握',
                '90%'
              )}${entry(
                'sliceK',
                '列表切片',
                '薄弱',
                '55%'
              )}<small>本课样例只有一个能力维度，使用横条。三个及以上有效维度显示雷达图。</small>${group(
                btn('radar', '预览多维课程的雷达图')
              )}`
            : s.archive
                .map((r, j) =>
                  entry(
                    'report:' + j,
                    '第 ' + r.run + ' 局 · ' + title(r.n),
                    r.skip ? '专项通过' : r.won ? '已通过 · +' + r.coins + ' 金' : '未通过 · −25 生命',
                    '看战报'
                  )
                )
                .join('') || '<p>还没有战报，完成一次战斗后可回看过程。</p>') +
          (ended() && s.archive.length ? group(main('newrun', '新局预览')) : '')
      )
    }
    case 'radar':
      return frame(
        '独立示例　/　不计入本课',
        '多维能力演示',
        `<p>点选下方能力查看支撑知识点。此图仅用来展示多维交互。</p><svg viewBox="0 0 400 255" style="display:block;margin:auto;width:min(100%,420px)" aria-label="多维能力示例雷达图">${[
          1, 0.75, 0.5, 0.25,
        ]
          .map(
            (a) =>
              `<path d="M200 23L304 127L200 231L96 127Z" transform="translate(200 127) scale(${a}) translate(-200 -127)" fill="none" stroke="#a4bdb974"/>`
          )
          .join(
            ''
          )}<path d="M200 23V231M96 127H304" stroke="#a4bdb954"/><path d="M200 52L257 127L200 220L127 127Z" fill="#87efcb49" stroke="#95dfd1" stroke-width="3"/><g fill="#ffdfa2" text-anchor="middle" font-size="14"><text x="200" y="16">序列操作</text><text x="348" y="132">边界判断</text><text x="200" y="250">索引定位</text><text x="53" y="132">推导应用</text></g></svg><div class="row">${[
          '序列操作',
          '边界判断',
          '索引定位',
          '推导应用',
        ]
          .map((t, i) => btn('axis:' + i, t, 'btn ' + (i === s.info ? 'selected' : '')))
          .join('')}</div>${note(
          [
            '72.5%　·　索引 90%，切片 55%',
            '55%　·　切片右边界',
            '90%　·　索引和负下标',
            '70%　·　推导式示例',
          ][s.info]
        )}${link('back', '返回本课真实样例')}`
      )
    case 'help':
    case 'guide':
      return frame(
        '向导手册　/　可随时重看',
        '三件值得试的事',
        `<h3>一　看看远处的首领</h3><p>在塔图点锁住的首领，找出要先通过的关卡。实线是前置，虚线通往补给。看一眼不会扣资源。</p>${line}<h3>二　留一张盾，还是现在用？</h3><p>答错会消耗 12 体力。护盾可以挡伤害，挡不住连击中断。每场开局 30 体力，失败扣 25 本局生命。连续答对造成 10、12、14、16 点伤害。</p><p>战斗时按 A、B、C 或 1、2、3 选择答案。再点“确认出招”才会提交。Esc 暂停或继续。</p>${line}<h3>三　打完后回来看一题</h3><p>从战报进错题，试试改变切片的右边界。回看和登塔都不耽误正式交卷，课程任务始终独立开放。</p>${group(
          main('try', '试一次护盾') + btn('back', '自己逛逛') + btn('demo', '演示说明')
        )}`
      )
    case 'try':
      return frame(
        '演练　/　不消耗库存',
        '如果这题答错了',
        `<p>试着换一张盾，再看剩余体力。此处仅演示伤害，不记错题。</p>${group(
          ['不用盾', '轻盾 8', '强盾 12']
            .map((t, i) => btn('trial:' + i, t, 'btn ' + ((s.trial || 0) === i ? 'selected' : '')))
            .join('')
        )}${warn(`30 − 12 + ${[0, 8, 12][s.trial || 0]} = ${[18, 26, 30][s.trial || 0]} 点体力`)}${bar(
          [18, 26, 30][s.trial || 0],
          30
        )}${group(main('back', '结束演练，回到原处'))}`
      )
    case 'demo':
      return frame(
        '交互样机　/　2026 年 12 月 18 日',
        '离线演示',
        `<p>林小满是演示角色。课程进度取自联调样例 7701。塔局、题包和场景已扩展示范。正式提交、片段与雷达都只作用于本地。样例精英事件和精英战共用一个地图入口。样机没有计时限制。没有网络请求。</p>${note(
          '建议先去任务交卷，再去精英关练三题。若想试另一条路线，可以在这里还原初始样例。'
        )}<p>本浏览器允许本地存储时，刷新会回到上次画面。请使用页面内的返回。原型没有多人同步、真实登录或教师端。</p>${group(
          main('back', '继续体验') + btn('reset', '还原初始样例…')
        )}`
      )
    case 'reset':
      return frame(
        '仅影响本地样机',
        '确认清空本次体验？',
        '<p>清除本机演示的答题、战报、物品和任务记录。</p>' +
          group(main('wipe', '确认还原') + btn('back', '保留记录'))
      )
  }
}
function draw(top = false) {
  if (top) {
    clearTimeout(timer)
    el('toast').textContent = ''
  }
  const p = s.page,
    combat = ['battle', 'pause', 'giveup'].includes(p),
    noHead = combat || ['event', 'quiz', 'confirm', 'drill'].includes(p),
    art =
      p === 'tower'
        ? 'room'
        : combat || ['prep', 'event', 'plan', 'direct'].includes(p)
        ? active() === 'boss'
          ? 'boss'
          : 'arena'
        : p === 'shop' || p === 'purchase'
        ? 'shop'
        : p === 'home'
        ? 'camp'
        : 'room'
  el('world').style.setProperty('--art', 'var(--' + art + ')')
  document.body.className = p
  let html = learn(p) ?? panels(p)
  if (!html) throw Error('缺失画面 ' + p)
  app.innerHTML = (noHead ? '' : head()) + html + (noHead ? '' : dock())
  save()
  if (top) {
    window.scrollTo(0, 0)
    let target = app.querySelector('h1,.maptitle,.eyebrow')
    if (target) {
      target.tabIndex = -1
      target.focus({ preventScroll: true })
    }
  }
}
// 演示页动作分发。
function act(a) {
  let [c, v] = a.split(':'),
    i = Number(v),
    b = s.battle
  switch (c) {
    case 'back':
      return back()
    case 'nav':
      return v === 'home' ? go('home', 'root') : origin(v)
    case 'tab':
      return go(v, 'replace')
    case 'wipe':
      s = reset()
      return draw(true)
    case 'actor':
      return go('bag')
    case 'gate':
    case 'resume':
      if (ended()) return origin('archive')
      if (b) return origin('battle')
      if (s.lockDrill) {
        s.bound = true
        return origin('drill', ['home', 'tower'])
      }
      s.focus = active()
      return origin('tower')
    case 'toTower':
      s.focus = active() || 'boss'
      return go('tower')
    case 'loc':
      s.focus = v
      return go('tower')
    case 'focus':
      s.focus = v
      draw()
      if (innerWidth <= 800) el('mapinfo').scrollIntoView({ block: 'nearest' })
      return
    case 'trial':
      s.trial = i
      break
    case 'stop':
      s.stop = i
      break
    case 'axis':
      s.info = i
      break
    case 'feedback':
      s.feedback = v
      toast('已保存本次反馈')
      break
    case 'skip':
      s.skipped = !s.skipped
      if (s.page === 'why') return back()
      break
    case 'read':
      s.read = true
      break
    case 'quizpick':
      s.quiz = i
      break
    case 'send':
      if (!s.submitted && s.quiz !== null) {
        s.submitted = true
        return origin('task', ['home', 'tasks'])
      }
      break
    case 'grade':
      s.g = i
      return go('grade')
    case 'report':
      s.which = i
      return go('reportold')
    case 'errorsHere':
      if (s.page === 'report') s.which = 0
      return go('roundErrors')
    case 'mistake':
      s.mi = i
      s.repick = null
      return go('mistake')
    case 'repick':
      s.repick = i
      break
    case 'fix':
      if (s.repick === Q[s.mistakes[s.mi].id][2]) s.mistakes[s.mi].corrected = true
      else toast('再看看解析，试一次。')
      break
    case 'heal':
      if (s.hp < 100 && !s.rest) {
        const gain = Math.min(20, 100 - s.hp)
        s.hp += gain
        s.rest = true
        toast('休息完毕，生命 +' + gain)
      }
      break
    case 'buy':
      if (s.gold < (i ? 20 : 10)) return toast('金币不足，通关后再来看看。')
      s.item = i
      return go('purchase')
    case 'pay':
      if (s.gold >= (s.item ? 20 : 10)) {
        s.gold -= s.item ? 20 : 10
        s.inv[s.item]++
        back()
        return toast('购买成功，物品已入包')
      }
      return back()
    case 'potion':
      if (s.inv[2] && s.hp < 100 && !ended()) {
        s.hp = Math.min(100, s.hp + 20)
        s.inv[2]--
        toast('已使用恢复药')
      }
      break
    case 'start':
      if (ended()) {
        Object.assign(s, run(true))
        s.rev++
        return act('resume')
      }
      break
    case 'lock':
      s.strategy = 'direct'
      return origin('prep', ['home', 'tower'])
    case 'bind':
      s.strategy = 'bound'
      s.bound = true
      s.lockDrill = { a: [], i: 0 }
      return origin('drill', ['home', 'tower'])
    case 'free':
      s.bound = false
      s.free ??= { a: [], i: 0 }
      return go('drill', 'replace')
    case 'dPick':
      ;(s.bound ? s.lockDrill : s.free).a[(s.bound ? s.lockDrill : s.free).i] = i
      break
    case 'dBack':
      ;(s.bound ? s.lockDrill : s.free).i--
      break
    case 'dNext': {
      let d = s.bound ? s.lockDrill : s.free
      if (d.a[d.i] == null) return
      if (d.i < 2) {
        d.i++
        break
      }
      let score = 0
      d.a.forEach((v, j) => {
        if (Q[j + 17][2] === v) score++
        else remember(j + 17, v, s.bound ? '备战专项' : '自由练习')
      })
      s.lastD = { ...d, score, bound: s.bound }
      s.drilled = score
      if (s.bound) {
        s.lockDrill = null
        if (score === 3) return finish(true, true)
        if (score === 2) {
          s.shield = 1
          s.prep = 3
        }
      } else s.free = null
      return go('results', 'replace')
    }
    case 'toPrep':
      return origin('prep', ['home', 'tower'])
    case 'begin':
      return begin()
    case 'shield':
      if (b && s.page === 'battle') b.shield = i
      else s.prep = i
      break
    case 'pick':
      b.pick = i
      break
    case 'hit':
      return hit()
    case 'lose':
      return finish(false, false, true)
    case 'next':
      if (!b.feed) return
      b.i++
      if (!b.energy || b.i === b.total) return finish(b.energy > 0 && (b.n !== 'boss' || b.enemy === 0))
      b.feed = ''
      b.pick = null
      b.shield = 0
      break
    default:
      return go(c)
  }
  draw()
}
window.addEventListener('hashchange', () => location.reload())
document.addEventListener('keydown', (e) => {
  if (
    e.repeat ||
    e.defaultPrevented ||
    e.isComposing ||
    e.metaKey ||
    e.ctrlKey ||
    e.altKey ||
    !['battle', 'pause', 'event'].includes(s.page)
  )
    return
  const k = e.key.toLowerCase()
  let action
  if (k === 'escape') action = s.page === 'battle' ? 'pause' : s.page === 'pause' ? 'resume' : 'back'
  if (s.page === 'battle' && !s.battle.feed && /^[abc123]$/.test(k))
    action = 'pick:' + ('abc123'.indexOf(k) % 3)
  if (action) {
    const b = app.querySelector('[data-a="' + action + '"]')
    if (b && !b.disabled) {
      e.preventDefault()
      b.click()
      app.querySelector('[data-a="' + action + '"]')?.focus({ preventScroll: true })
    }
  }
})
app.addEventListener('click', (e) => {
  let b = e.target.closest('button[data-a]')
  if (b && !b.disabled) {
    let a = b.dataset.a,
      p = s.page
    act(a)
    if ((a === 'hit' || a === 'next') && s.page === 'battle') {
      const target = app.querySelector(a === 'hit' ? '[data-a="next"]' : '[data-a="pick:0"]')
      target?.focus({ preventScroll: true })
    } else if (p === s.page) app.querySelector(`[data-a="${a}"]`)?.focus({ preventScroll: true })
  }
})
draw()
