async (page) => {
  const log = [],
    errs = [],
    states = new Set()
  let count = 0
  const error = (e) => errs.push(e.message)
  page.on('pageerror', error)
  await page.setViewportSize({ width: 1440, height: 900 })
  await page.reload()
  const step = async (a) => {
    let b = page.locator('[data-a="' + a + '"]').first()
    await b.click({ timeout: 2200 })
    count++
    let info = await page.evaluate(() => [
      document.body.className,
      document.body.scrollWidth - innerWidth,
    ])
    if (info[1] > 1) throw Error(info.join())
    states.add(info[0])
    if (errs.length) throw Error(errs.join())
  }
  const seq = async (...arr) => {
    for (const i of arr) await step(i)
  }
  const see = async (t) => {
    let text = await page.locator('body').innerText()
    if (!text.includes(t)) throw Error('missing ' + t + ' in ' + text.slice(0, 450))
  }
  const pass = (t) => log.push(t)
  const snap = async (name) =>
    page.screenshot({ path: 'output/playwright/' + name + '.jpg', quality: 91, fullPage: true })
  const reset = async () => seq('demo', 'reset', 'wipe')
  const attack = async (...picks) => {
    for (const n of picks) await seq('pick:' + n, 'hit', 'next')
  }
  const drill = async (...picks) => {
    for (const n of picks) await seq('dPick:' + n, 'dNext')
  }
  try {
    await reset()
    await snap('01-camp')
    await seq('guide', 'try', 'trial:2')
    await see('30 − 12 + 12 = 30')
    await seq('back', 'back', 'why', 'feedback:1', 'back', 'skip', 'skip', 'video', 'stop:4')
    await see('[20, 30, 40]')
    await seq('solo', 'free')
    await drill(0, 1, 2)
    await see('不改变塔图')
    await seq('back', 'back', 'resume')
    await see('查看精英事件')
    await snap('02-tower')
    pass('引导，自由练习不跳关')
    await seq('focus:boss')
    await see('还需要完成列表切片、列表推导式')
    await seq(
      'focus:elite',
      'nav:home',
      'task',
      'quiz',
      'quizpick:1',
      'confirm',
      'back',
      'confirm',
      'send'
    )
    await see('DEMO-503-01')
    await seq('nav:home')
    await see('3 / 3')
    await see('80% ↘ 40%')
    pass('前置，交卷与待批')
    await seq('resume', 'event')
    await snap('03-event')
    await seq('video', 'plan', 'bind', 'dPick:0', 'dNext', 'back', 'nav:home', 'resume')
    await see('2 / 3')
    await drill(1, 0)
    await see('获得 12 点本关盾')
    await seq('toPrep', 'begin', 'pick:1')
    await snap('04-battle')
    await step('hit')
    await see('护盾抵消 12')
    await see('30 / 30')
    await seq('next', 'pause', 'nav:home')
    await page.reload()
    await see('继续第 2 / 6 题')
    await step('resume')
    await see('第 2 题')
    await attack(1, 2, 0, 1, 2)
    await see('金币 +20')
    await see('生命恢复 5')
    await snap('05-report')
    await page.reload()
    await see('金币 +20')
    await seq('errorsHere', 'mistake:0', 'repick:0', 'fix')
    await see('原题已订正')
    await seq('video', 'back', 'back', 'back')
    await see('成功击败')
    pass('备战中断，出盾答错，刷新续战，结算复盘')
    await seq('resume', 'focus:shop', 'shop', 'buy:1', 'pay', 'bag')
    await see('强盾 × 1')
    await seq('back', 'back', 'focus:rest', 'rest', 'heal')
    await see('100 / 100')
    await seq('back', 'focus:list', 'prep', 'begin')
    await attack(0, 1, 2, 0, 1)
    await see('金币 +15')
    await seq('resume', 'prep', 'begin')
    await snap('08-boss')
    await attack(0, 1, 2, 0, 1, 2, 0, 1)
    await see('序列之塔已登顶')
    await seq('newrun', 'start')
    await see('已完成 0 / 4')
    await seq('nav:home')
    await see('3 / 3')
    await seq('nav:growth', 'tab:archive', 'report:0')
    await see('成功击败')
    pass('购物，休息，登顶重开，历史战报')
    await reset()
    await seq('resume', 'event', 'plan', 'bind')
    await drill(0, 1, 2)
    await see('专项通过')
    await see('金币 +15')
    await step('resume')
    await see('已完成 2 / 4')
    pass('满分只过精英')
    await reset()
    await seq('resume', 'event', 'direct', 'lock', 'begin')
    await attack(1, 0, 0)
    await see('挑战失败')
    await see('50 / 100')
    await seq('resume', 'prep', 'begin')
    await attack(0, 1, 2, 0, 1, 2)
    await see('金币 +30')
    await see('直攻 +10')
    pass('直攻失败，重试及奖励')
    await reset()
    await seq('resume', 'event', 'plan', 'bind')
    await drill(2, 0, 0)
    await see('未获得护盾')
    await seq('toPrep', 'begin')
    for (let j = 0; j < 3; j++) {
      await seq('pause', 'giveup', 'lose')
      if (j !== 2) await seq('resume', 'prep', 'begin')
    }
    await see('生命已经耗尽')
    await seq('newrun', 'start', 'prep', 'begin')
    await attack(0, 1, 2, 0, 1)
    await see('金币 +15')
    pass('0/3 不领盾，认输耗尽，重开普通战')
    await reset()
    await page.setViewportSize({ width: 390, height: 844 })
    await snap('06-phone')
    await seq(
      'courses',
      'graph',
      'sliceK',
      'introK',
      'back',
      'loc:elite',
      'back',
      'nav:resources',
      'lesson',
      'read',
      'back',
      'nav:growth',
      'tab:skill',
      'radar',
      'axis:1',
      'back',
      'tab:grades',
      'grade:1',
      'back',
      'nav:home',
      'resume',
      'event',
      'direct',
      'lock',
      'begin',
      'pick:1'
    )
    await snap('07-phonebattle')
    await seq('hit', 'next', 'pause', 'nav:home')
    await page.reload()
    await see('继续第 2 / 6 题')
    pass('竖屏，知识点往返，课时，雷达，直攻暂停')
    await reset()
    return { log, count, states: [...states], errs }
  } catch (e) {
    return {
      log,
      count,
      problem: e.message,
      screen: (await page.locator('body').innerText()).slice(0, 550),
      errs,
    }
  } finally {
    page.off('pageerror', error)
  }
}
