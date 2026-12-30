// 本机隔离合成库专用。用法见 joint/DESIGN.md。只输出样式差异，不保存登录态和页面内容。
const { readFileSync } = require('node:fs')
const { chromium } = require('playwright')
const port = Number(process.argv[2])
if (!Number.isInteger(port) || port < 1 || port > 65535 || process.stdin.isTTY)
  throw new Error('请指定本机合成预览端口，并从标准输入提供演示口令')
const origin = 'http://localhost:' + port
const taskId = process.argv[3]
if (taskId !== undefined && !/^[1-9]\d*$/.test(taskId)) throw new Error('作业编号必须为正整数')
const password = readFileSync(0, 'utf8').trim()
if (!password) throw new Error('缺少演示口令')

async function open(browser, teacher) {
  const page = await browser.newPage({ viewport: { width: 1206, height: 728 } })
  page.setDefaultTimeout(12000)
  await page.route('**/*', route => {
    const url = new URL(route.request().url())
    if (url.origin !== origin) return route.abort()
    // 查看合成对话时不写回已读状态。
    if (url.pathname.endsWith('/read-all') && route.request().method() === 'PUT')
      return route.fulfill({ json: { code: 200 } })
    return route.continue()
  })
  await page.goto(origin + '/login')
  await page.getByPlaceholder('工号或学号').fill(teacher ? 'demoTeacher' : 'demo01')
  const field = page.getByPlaceholder('密码', { exact: true })
  await field.fill(password)
  await field.press('Enter')
  await page.waitForURL(origin + (teacher ? '/teacher/**' : '/student/**'))
  return page
}

// 测量实际盒子，字重看文字节点。
const shell = {
  sidebar: ['.app-sidebar', 'width backgroundColor borderRight motion:width'],
  masthead: ['aside > .sidebar-header', 'height padding'],
  logo: ['.brand img', 'width height'],
  brand: ['.brand-text', 'fontSize fontWeight letterSpacing color'],
  toggle: ['.collapse-toggle', 'width height borderRadius color'],
  arrow: ['.collapse-toggle svg', 'width height transform motion:transform'],
  nav: ['.sidebar-nav', 'padding overflowY'],
  selected: ['.sidebar-nav .nav-item.is-active', 'width height padding borderRadius backgroundColor color'],
  content: ['.sidebar-nav .is-active .nav-item-content', 'gap transform motion:transform'],
  label: ['.sidebar-nav .is-active .nav-label', 'fontFamily fontSize fontWeight color'],
  icon: ['.sidebar-nav .is-active .nav-icon', 'width height color'],
  other: ['.sidebar-nav .nav-item:not(.is-active)', 'height padding color backgroundColor borderRadius motion:color motion:background-color'],
  otherIcon: ['.sidebar-nav .nav-item:not(.is-active) .nav-icon', 'width height color'],
  otherContent: ['.sidebar-nav .nav-item:not(.is-active) .nav-item-content', 'gap transform'],
  top: ['.workspace-shell > header', 'x y width height padding backgroundColor borderBottom boxShadow'],
  user: ['.user-profile', 'padding gap borderRadius backgroundColor'],
  avatar: ['.user-profile .el-avatar', 'width height color backgroundColor fontSize fontWeight'],
  name: ['.workspace-shell > header .user-name', 'fontSize fontWeight color'],
  canvas: ['.app-main', 'x y width height padding backgroundColor fontFamily'],
}
const profile = {
  popper: ['.profile-dropdown-popper', 'width padding borderRadius boxShadow'],
  avatar: ['.profile-menu-head .profile-avatar', 'width height fontSize fontWeight backgroundColor'],
  info: ['.profile-menu-info', 'padding gap backgroundColor borderRadius'],
  row: ['.profile-menu-card .el-dropdown-menu__item', 'height padding fontSize fontWeight lineHeight'],
  icon: ['.profile-menu-card .el-dropdown-menu__item .el-icon', 'width height marginRight'],
}
const messages = {
  frame: ['.messages-page', 'x y height width border borderRadius boxShadow'],
  list: ['.messages-sidebar', 'x y height width borderRight'],
  tabs: ['.sidebar-tabs button.active', 'height padding fontSize fontWeight color borderBottom'],
  item: ['.sidebar-list .list-item', 'padding gap borderBottom'],
  icon: ['.sidebar-list .item-avatar', 'width height fontSize fontWeight borderRadius backgroundColor'],
}
const course = {
  band: ['.lesson-header', 'x y width height padding backgroundColor border borderRadius boxShadow'],
  heading: ['.lesson-header h1', 'x y fontSize fontWeight color lineHeight'],
  track: ['.segmented-control', 'backgroundColor borderRadius padding'],
  segment: ['.segment-btn.is-active',
    'height padding fontSize fontWeight color backgroundColor borderRadius boxShadow motion:background-color'],
}
const overview = {
  band: ['.list-overview', 'x y width height padding gap backgroundColor border borderRadius boxShadow'],
  heading: ['.list-overview h1', 'x fontSize fontWeight lineHeight color'],
  grid: ['.list-overview .stats-grid', 'gap'],
  card: ['.list-overview .stat-card', 'height padding gap borderRadius backgroundColor'],
  icon: ['.list-overview .stat-icon', 'width height fontSize borderRadius'],
  value: ['.list-overview .stat-val', 'fontSize fontWeight lineHeight color'],
  label: ['.list-overview .stat-lbl', 'fontSize fontWeight lineHeight color'],
}
const filters = {
  toolbar: ['.list-toolbar', 'x y width height gap'],
  search: ['.capsule-search .el-input__wrapper', 'x y width height border padding borderRadius boxShadow'],
  track: ['.list-toolbar .segmented-control', 'x y height backgroundColor borderRadius padding'],
  // 教师任务筛选项带计数，窄窗口收紧两侧内边距。
  segment: ['.list-toolbar .segment-btn.is-active',
    'height paddingBlock fontSize fontWeight color backgroundColor borderRadius boxShadow motion:background-color'],
}
const table = {
  header: ['.el-table th.el-table__cell', 'padding fontSize fontWeight color backgroundColor'],
  cell: ['.el-table td.el-table__cell', 'padding fontSize fontWeight color'],
  hover: ['.el-table', '--el-table-row-hover-bg-color'],
}

async function sample(page, fields, settled = true) {
  await page.evaluate(() => document.fonts.ready.then(() => null))
  // 等待展开、悬停和由此触发的布局过渡结束，忽略循环动画。
  if (settled) await page.evaluate(async () => {
    await new Promise(r => requestAnimationFrame(() => requestAnimationFrame(r)))
    await Promise.allSettled(document.getAnimations().filter(a => a instanceof CSSTransition).map(a => a.finished))
  })
  return page.evaluate(spec => {
    const result = {}
    for (const [key, [selector, properties]] of Object.entries(spec)) {
      const el = document.querySelector(selector)
      if (!el) throw new Error('找不到对照元素 ' + selector)
      const c = getComputedStyle(el)
      const box = el.getBoundingClientRect()
      result[key + '.visible'] = !!(box.height && box.width)
      if (!result[key + '.visible']) continue
      for (const prop of properties.split(' ')) {
        // 按属性比较。all 与分别声明的过渡可以等效，0s 时曲线不参与渲染。
        if (prop.startsWith('motion:')) {
          const name = prop.slice(7)
          const i = c.transitionProperty.split(', ').findLastIndex(p => p === name || p === 'all')
          const at = str => {
            const list = str.split(/, (?![^(]*\))/)
            return list[i % list.length]
          }
          const duration = i < 0 ? '0s' : at(c.transitionDuration)
          result[key + '.' + prop] = duration === '0s' ? duration :
            [duration, at(c.transitionTimingFunction), at(c.transitionDelay)].join(' ')
          continue
        }
        result[key + '.' + prop] = ['x', 'y', 'width', 'height'].includes(prop) ? box[prop]
          : prop.startsWith('--') ? c.getPropertyValue(prop).trim() : c[prop]
      }
    }
    return result
  }, fields)
}

// 切换前、点击后的第一帧和内容就绪后都要保留相同的可点击区域。
async function checkStudyTabs(page) {
  await page.setViewportSize({width:1206,height:728})
  await page.goto(origin + '/teacher/video-study')
  await page.locator('.study-page').waitFor()
  if (!await page.locator('.analysis-tools').count()) {
    await page.locator('.room .el-select__wrapper').click()
    await page.locator('.el-select-dropdown__item:visible').nth(1).click()
  }
  await page.locator('.period').waitFor()
  const fields = {
    overview:['.study-page .list-overview','x y width height'],
    tabs:['.analysis-tools .segmented-control','x y width height'],
    body:['.study-body','x y width height'],
  }
  for (const id of ['videos','chapters','analysis'])
    fields[id] = ['.analysis-tools [data-value="' + id + '"]','x y width height']
  for (const [width,height] of [[1206,760],[1440,900],[900,420],[390,780]]) {
    await page.setViewportSize({width,height})
    const before = await sample(page, fields)
    const check = (after,id) => {
      for (const key of Object.keys(before))
        if (after[key] !== before[key]) throw new Error(
          '视频视图发生位移 ' + [width,id,key,before[key],after[key]].join(' '))
    }
    for (const id of ['chapters','analysis','chapters','videos']) {
      const button=page.locator(fields[id][0])
      await button.click()
      await page.locator(fields[id][0]+'[aria-pressed=true]').waitFor()
      check(await sample(page, fields, false),id)
      await page.locator(id==='analysis' ? '.correlation-toolbar' : '.period').waitFor()
      check(await sample(page, fields),id)
    }
  }
}

async function collect(page, teacher) {
  const data = {}
  const visit = async (path, ready) => {
    await page.goto(origin + path)
    await page.locator(ready).first().waitFor()
    await page.mouse.move(1, 1)
  }
  await visit(teacher ? '/teacher/assistant?tab=today' : '/student/courses', course.heading[0])
  const toggle = page.locator('.collapse-toggle')
  for (const [width,height] of [[1206,728],[1440,900],[900,420],[390,780]]) {
    await page.setViewportSize({width,height})
    const fields = shell
    data['外框 ' + width] = await sample(page, fields)
    data['备课中心 ' + width] = await sample(page, course)
    // 两端共用组件，除互相比较外还要防止共同偏离设计值。
    const layout = data['外框 ' + width]
    const side = width === 390 ? 52 : width === 900 ? 64 : 200
    if (layout['sidebar.width'] !== side || layout['masthead.height'] !== 56 ||
        layout['selected.height'] !== 48 || layout['other.height'] !== 48 ||
        layout['top.width'] !== width - side || (width > 680 && layout['top.height'] !== 56))
      throw new Error('导航或顶栏尺寸偏离设计值，窗口 ' + width)
    if (width === 1206) {
      await page.locator(shell.user[0]).first().click()
      await page.locator(profile.row[0]).first().waitFor()
      data['外框 个人菜单'] = await sample(page, profile)
      await page.keyboard.press('Escape')
      await page.locator(profile.popper[0]).waitFor({state:'hidden'})
      await page.locator(shell.other[0]).first().hover()
      data['外框 hover'] = await sample(page, shell)
    }
    if (width === 1206 || width === 390) {
      await toggle.click()
      await page.mouse.move(1,1)
      data['外框 切换 ' + width] = await sample(page, {
        ...fields, inset: [shell.other[0], 'motion:padding-left motion:padding-right']
      })
      if (data['外框 切换 ' + width]['sidebar.width'] !== (width === 390 ? 200 : 64))
        throw new Error('侧栏切换未生效，窗口 ' + width)
      if (width === 390) await page.keyboard.press('Escape')
      else await toggle.click()
      await page.mouse.move(1,1)
      const restored = await sample(page, fields)
      if (restored['sidebar.width'] !== data['外框 ' + width]['sidebar.width'])
        throw new Error('侧栏未恢复，窗口 ' + width)
    }
  }
  await page.setViewportSize({width:1206,height:728})
  await page.emulateMedia({reducedMotion:'reduce'})
  data['外框 减少动态效果'] = await sample(page, shell)
  await page.emulateMedia({reducedMotion:'no-preference'})
  await page.mouse.move(1,1)
  if (teacher) await visit('/teacher/workbench', '.workbench .segments')
  data['工作台分段'] = await sample(page, {track: course.track, segment: course.segment})
  if (!teacher) await visit('/student/tasks', overview.card[0])
  await page.locator(overview.card[0]).first().waitFor()
  data['工作台概览'] = await sample(page, overview)
  if (!teacher) await visit('/student/grades', table.cell[0])
  await page.locator(table.cell[0]).first().waitFor()
  data['工作台表格'] = await sample(page, table)
  for (const name of ['resources', 'tasks', 'students', 'classes']) {
    const path = teacher ? '/teacher/' + name : '/student/' + (name === 'tasks' ? 'tasks' : 'resources')
    await visit(path, overview.card[0])
    for (const [width,height] of [[1206,728],[1440,900]]) {
      await page.setViewportSize({width,height})
      const fields = { ...overview, title: ['.list-overview h1', 'y height'] }
      if (name === 'tasks' || name === 'resources') Object.assign(fields, filters)
      data[name + ' ' + width] = await sample(page, fields)
    }
  }
  await page.setViewportSize({width:1206,height:728})
  await visit(teacher ? '/teacher/messages' : '/student/messages', messages.frame[0])
  await page.locator('.sidebar-tabs button').last().click()
  await page.locator(messages.item[0]).first().waitFor()
  await page.mouse.move(1,1)
  for (const [width,height] of [[1206,728],[390,780]]) {
    await page.setViewportSize({width,height})
    data['私信 ' + width] = await sample(page, messages)
  }
  await page.locator(messages.item[0]).first().click()
  await page.locator('.chat-input textarea').waitFor()
  for (const [width,height] of [[390,780],[900,420],[1206,728],[1440,900]]) {
    await page.setViewportSize({width,height})
    const chat = await sample(page, {
      frame: messages.frame,
      header: ['.chat-header', 'x y width height padding'],
      composer: ['.chat-input', 'x y width height padding'],
      input: ['.chat-input textarea', 'x y width height fontSize borderRadius'],
      send: ['.chat-input button', 'x y width height fontSize borderRadius'],
    })
    data['私信对话 ' + width] = chat
    if (width === 1206 && (chat['frame.x'] !== 224 || chat['frame.y'] !== 76 ||
        chat['frame.width'] !== 958 || chat['frame.height'] !== 632))
      throw new Error('私信卡片边距或尺寸偏离设计值')
  }
  if (taskId) {
    await visit(teacher ? '/teacher/tasks/' + taskId + '/submissions' : '/student/tasks/' + taskId, '.detail-header h1')
    for (const [width, height] of [[1206, 780], [1206, 728], [1440, 900]]) {
      await page.setViewportSize({width, height})
      data['作业详情 ' + width + '×' + height] = await sample(page, {
        header: ['.detail-header', 'x y width height padding borderRadius backgroundColor boxShadow'],
        back: ['.detail-header .back-link', 'x y height fontSize fontWeight color gap'],
        title: ['.detail-header h1', 'x y width height fontSize fontWeight color lineHeight'],
        status: ['.detail-header .status-chip', 'y padding borderRadius fontSize fontWeight'],
        meta: ['.detail-header .header-meta', 'x y width height gap fontSize color'],
      })
    }
  }
  if (teacher) await checkStudyTabs(page)
  return data
}

async function main() {
  const browser = await chromium.launch({args:['--no-proxy-server']})
  try {
    const reference = await collect(await open(browser,false),false)
    const actual = await collect(await open(browser,true),true)
    const differences = []
    let count = 0
    for (const [state, expected] of Object.entries(reference)) {
      for (const key of new Set([...Object.keys(expected), ...Object.keys(actual[state])])) {
        count++
        if (expected[key] !== actual[state][key])
          differences.push({state,key,student:expected[key] ?? null,teacher:actual[state][key] ?? null})
      }
    }
    const shellDiff = differences.filter(row => row.state.startsWith('外框')).length
    console.log(JSON.stringify({count,shellDiff,differences}, null, 2))
    // 批改使用紧凑页头。继续逐项对照外框、颜色、字重、可见性和返回入口样式。
    const compactFields = new Set([
      'header.height','header.padding','header.borderRadius','back.x','back.y','back.height',
      'title.x','title.y','title.width','title.height','title.fontSize','title.lineHeight',
      'status.y','status.padding','meta.x','meta.y','meta.width','meta.height','meta.gap',
    ])
    for (const [state,values] of Object.entries(actual)) {
      if (!state.startsWith('作业详情')) continue
      if (values['header.height'] >= reference[state]['header.height'] || values['title.fontSize'] !== '20px' ||
          values['title.x'] !== values['meta.x'] || values['back.x'] >= values['title.x'])
        throw new Error('批改页头未收紧或任务信息未对齐 ' + state)
    }
    if (shellDiff || differences.some(row => row.state.startsWith('作业详情') && !compactFields.has(row.key)))
      process.exitCode = 1
  } finally {
    await browser.close()
  }
}
main().catch(err => {console.error(err.message);process.exitCode = 2})
