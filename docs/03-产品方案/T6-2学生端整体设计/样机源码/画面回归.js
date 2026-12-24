async (page) => {
  const base = page.url().split('#')[0]
  const logs = [],
    errors = [],
    requests = []
  const err = (e) => errors.push(e.message),
    req = (r) => {
      if (/^https?:/.test(r.url())) requests.push(r.url())
    }
  page.on('pageerror', err)
  page.on('request', req)
  const wait = async () => {
    await page.locator('main button, #app button').first().waitFor({ state: 'visible', timeout: 2500 })
    await page.evaluate(async () => {
      await document.fonts.ready
      await new Promise((done) => requestAnimationFrame(() => requestAnimationFrame(done)))
    })
  }
  const see = async (entry) => {
    await page.goto('about:blank')
    await page.goto(base + '#' + entry)
    await wait()
    const body = await page.locator('body').getAttribute('class')
    if (body !== (['normal', 'boss'].includes(entry) ? 'battle' : entry))
      throw Error('Unexpected screen ' + entry + ' ' + body)
  }
  const shot = async (file) =>
    page.screenshot({ path: `output/playwright/${file}.jpg`, quality: 93, fullPage: true })
  try {
    await page.setViewportSize({ width: 1440, height: 900 })
    await see('home')
    const imgs = await page.evaluate(() =>
      Promise.all(
        'camp map arena room boss shop me head guard cast atlas foes'.split(' ').map(async (id) => {
          const img = new Image()
          img.src = getComputedStyle(document.documentElement)
            .getPropertyValue('--' + id)
            .split('"')[1]
          await img.decode()
          return [id, img.naturalWidth, img.naturalHeight]
        })
      )
    )
    for (const entry of ['home', 'tower', 'event', 'battle', 'normal', 'boss']) {
      await see(entry)
      for (const [width, height] of [
        [1440, 900],
        [1366, 768],
        [820, 720],
        [390, 844],
        [320, 640],
      ]) {
        await page.setViewportSize({ width, height })
        await wait()
        let state = await page.evaluate(() => {
          const bw = document.body.scrollWidth
          let outside = Array.from(document.querySelectorAll('button'))
            .filter((e) => {
              const b = e.getBoundingClientRect()
              return b.width > 0 && (b.x < -1 || b.right > innerWidth + 1)
            })
            .map((e) => e.dataset.a)
          const b = (s) => document.querySelector(s)?.getBoundingClientRect()
          const overlap = b('.player')?.right > b('.rival')?.left
          return { x: bw - innerWidth, y: document.body.scrollHeight - innerHeight, outside, overlap }
        })
        if (state.x > 0 || state.outside.length || state.overlap) errors.push([entry, width, state])
        logs.push([entry, width, state.y])
        if (width === 1440 && entry === 'normal') await shot('09-ordinary')
        if ([820, 320].includes(width) && ['home', 'battle', 'event', 'tower'].includes(entry))
          await shot(entry + '-' + width)
      }
    }
    await page.setViewportSize({ width: 1440, height: 900 })
    await see('battle')
    const text = async (t) => {
      if (!(await page.locator('body').innerText()).includes(t)) throw Error('Missing ' + t)
    }
    const step = async (a) => await page.locator(`[data-a="${a}"]`).first().click({ timeout: 1800 })
    await text('答错扣 0 体力')
    await step('shield:0')
    await text('答错扣 12 体力')
    if (await page.locator('.defending').count()) throw Error('Incorrect shield pose')
    await step('shield:3')
    if (!(await page.locator('.defending').count())) throw Error('Missing shield pose')
    await page.keyboard.press('b')
    if ((await page.locator('[data-a="pick:1"]').getAttribute('aria-pressed')) !== 'true')
      throw Error('Cannot choose B')
    await page.keyboard.press('Escape')
    await text('暂时歇一歇')
    await page.keyboard.press('Escape')
    await step('hit')
    await text('护盾抵消 12')
    await text('30 / 30')
    await text('正确答案')
    await page.reload()
    await wait()
    await text('正确答案')
    if (await page.locator('[data-a="hit"]').count()) throw Error('Duplicate answer possible')
    await shot('10-feedback')
    await step('next')
    await text('第 2 题')
    await see('home')
    await step('actor')
    await text('角色备战')
    await step('back')
    await step('gate')
    await text('查看精英事件')
    await page.goto('about:blank')
    await page.goto(base)
    await wait()
    await step('nav:home')
    return { checks: logs, imgs, errors, requests, keys: 'B / Escape / feedback saved / gate / bag ok' }
  } finally {
    page.off('pageerror', err)
    page.off('request', req)
  }
}
