/**
 * MikuMiku 官网端到端检查脚本。
 * 用法：
 *   npm run build && npm run test:e2e
 *   或指定已有服务：BASE_URL=http://127.0.0.1:5173 node scripts/e2e-check.mjs
 *
 * 默认会启动 vite preview（dist 静态构建产物），检查完成后自动关闭。
 */
import { chromium } from 'playwright-core'
import { spawn } from 'node:child_process'
import { access, mkdir, writeFile } from 'node:fs/promises'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const root = path.resolve(__dirname, '..')
const resultsDir = path.join(root, 'test-results')
await mkdir(resultsDir, { recursive: true })

const chromeCandidates = [
  process.env.CHROME_PATH,
  'C:/Program Files/Google/Chrome/Application/chrome.exe',
  'C:/Program Files (x86)/Google/Chrome/Application/chrome.exe',
  'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  '/usr/bin/google-chrome',
  '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
].filter(Boolean)

async function findChrome() {
  for (const p of chromeCandidates) {
    try {
      await access(p)
      return p
    } catch {
      // next
    }
  }
  throw new Error('未找到 Chrome / Edge，请设置 CHROME_PATH')
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

async function waitForServer(url, timeoutMs = 30000) {
  const start = Date.now()
  while (Date.now() - start < timeoutMs) {
    try {
      const res = await fetch(url)
      if (res.ok) return true
    } catch {
      // retry
    }
    await sleep(300)
  }
  return false
}

let previewProc = null
let baseUrl = process.env.BASE_URL

if (!baseUrl) {
  previewProc = spawn('npx', ['vite', 'preview', '--host', '127.0.0.1', '--port', '4173', '--strictPort'], {
    cwd: root,
    shell: true,
    stdio: 'ignore',
  })
  baseUrl = 'http://127.0.0.1:4173'
  const ready = await waitForServer(baseUrl)
  if (!ready) {
    previewProc.kill()
    throw new Error('vite preview 未能在 30 秒内启动')
  }
}

function stopPreview() {
  if (!previewProc) return
  try {
    if (process.platform === 'win32') {
      spawn('taskkill', ['/pid', String(previewProc.pid), '/T', '/F'], { stdio: 'ignore' })
    } else {
      previewProc.kill('SIGTERM')
    }
  } catch {
    // ignore
  }
}

const results = []
let currentGroup = ''
function group(name) {
  currentGroup = name
  console.log(`\n── ${name} ──`)
}

async function check(name, fn) {
  try {
    await fn()
    results.push({ group: currentGroup, name, ok: true })
    console.log(`  ✓ ${name}`)
  } catch (err) {
    results.push({ group: currentGroup, name, ok: false, error: err.message })
    console.log(`  ✗ ${name} — ${err.message}`)
  }
}

function assert(cond, msg) {
  if (!cond) throw new Error(msg)
}

const browser = await chromium.launch({ executablePath: await findChrome(), headless: true })

try {
  // =========================================================================
  // 1. 首页桌面端交互
  // =========================================================================
  group('首页 · 首屏与导航')
  const desktop = await browser.newContext({ viewport: { width: 1440, height: 900 }, deviceScaleFactor: 1 })
  const page = await desktop.newPage()
  const consoleErrors = []
  page.on('console', (m) => {
    if (m.type() === 'error') consoleErrors.push(m.text())
  })
  page.on('pageerror', (e) => consoleErrors.push(e.message))
  await page.goto(baseUrl + '/', { waitUntil: 'networkidle' })
  await page.waitForTimeout(700)

  const ALLOWED_APK_PREFIXES = [
    'https://github.com/EricBerglin/Lite-Music/releases/download/',
    'https://cdn.gh-proxy.org/https://github.com/EricBerglin/Lite-Music/releases/download/',
    'https://hk.gh-proxy.org/https://github.com/EricBerglin/Lite-Music/releases/download/',
  ]
  const isWhitelistedApkHref = (href) =>
    typeof href === 'string' && href.endsWith('.apk') && ALLOWED_APK_PREFIXES.some((p) => href.startsWith(p))

  await check('页面标题、首屏标题与主下载按钮存在', async () => {
    assert((await page.title()).includes('MikuMiku'), 'title 不含 MikuMiku')
    assert((await page.locator('.hero__title').innerText()).includes('MikuMiku'), '首屏标题缺失')
    const href = await page.locator('.hero__download').getAttribute('href')
    assert(isWhitelistedApkHref(href), `首屏下载链接不在白名单内：${href}`)
  })

  await check('首屏小电视点击切换表情', async () => {
    const bubble = page.locator('.hero__tv-bubble span')
    const before = await bubble.innerText()
    await page.locator('.hero__tv .tv-mascot').click()
    await page.waitForTimeout(150)
    const after = await bubble.innerText()
    assert(before !== after, '点击后表情文案未变化')
  })

  await check('首屏播放按钮与收藏爱心可交互', async () => {
    const heroVisual = page.locator('.hero__visual')
    await page.locator('.hero__capsule-play').click()
    assert((await heroVisual.getAttribute('data-playing')) === 'true', '点击播放后状态未变化')
    const like = page.locator('.hero__like')
    await like.click()
    assert((await like.getAttribute('aria-pressed')) === 'true', '收藏状态未切换')
    assert((await page.locator('.hero__like-burst').count()) > 0, '未出现收藏粒子动画')
  })

  await check('导航滚动后毛玻璃状态与当前区域高亮', async () => {
    await page.evaluate(() => window.scrollTo(0, 500))
    await page.waitForTimeout(350)
    assert(await page.locator('.site-header').evaluate((el) => el.classList.contains('is-scrolled')), '滚动后导航未进入 is-scrolled')
    await page.locator('.desktop-nav .nav-link', { hasText: '界面展示' }).click()
    await page.waitForTimeout(900)
    const active = await page.locator('.desktop-nav .nav-link.is-active').innerText()
    assert(active.includes('界面展示'), `导航高亮异常：${active}`)
  })

  await check('站点深浅色主题切换并写入 localStorage', async () => {
    const before = await page.evaluate(() => document.documentElement.dataset.theme)
    await page.locator('.header-theme-btn').click()
    await page.waitForTimeout(750)
    const after = await page.evaluate(() => document.documentElement.dataset.theme)
    assert(before !== after, '主题未切换')
    const saved = await page.evaluate(() => localStorage.getItem('mikumiku-site-theme'))
    assert(saved === after, '主题未写入 localStorage')
    await page.locator('.header-theme-btn').click()
    await page.waitForTimeout(650)
    assert((await page.evaluate(() => document.documentElement.dataset.theme)) === before, '主题未切回')
  })

  group('首页 · 音乐与歌单导入')
  await check('音乐分类切换与收藏动画', async () => {
    await page.locator('#music').scrollIntoViewIfNeeded()
    await page.waitForTimeout(500)
    await page.locator('#music .md-tab', { hasText: '日系' }).click()
    await page.waitForTimeout(200)
    const rows = await page.locator('#music .md-track').count()
    assert(rows > 0, '日系分类无歌曲')
    const heart = page.locator('#music .md-heart').first()
    const before = await heart.getAttribute('aria-pressed')
    await heart.click()
    assert((await heart.getAttribute('aria-pressed')) !== before, '收藏状态未切换')
    assert(await heart.evaluate((el) => el.classList.contains('is-pulsing')), '未触发收藏动画')
  })

  await check('心动模式分析动画完成并展示心动推荐', async () => {
    await page.locator('#music .md-heartbeat-btn').click()
    await page.waitForTimeout(250)
    assert((await page.locator('#music .md-analyzing').count()) === 1, '未出现心动分析面板')
    await page.waitForTimeout(3500)
    assert((await page.locator('#music .md-heartbeat-banner').count()) === 1, '心动模式未完成')
    const tags = await page.locator('#music .md-track__tag').count()
    assert(tags > 0, '心动模式列表没有心动推荐标签')
  })

  await check('歌单导入演示从 0 运行到 106 首完成', async () => {
    await page.locator('.pi-start').scrollIntoViewIfNeeded()
    await page.locator('.pi-start').click()
    await page.waitForTimeout(700)
    assert(await page.locator('.pi-panel').evaluate((el) => el.classList.contains('is-running')), '未进入运行状态')
    await page.waitForTimeout(5200)
    assert(await page.locator('.pi-panel').evaluate((el) => el.classList.contains('is-done')), '导入演示未完成')
    const count = await page.locator('.pi-target__count').innerText()
    assert(count.includes('106'), `完成数量异常：${count}`)
    assert((await page.locator('.pi-row.is-visible').count()) === 6, '样例歌曲行未全部显示')
  })

  group('首页 · 沉浸式播放器')
  await check('三套样式切换与黑胶旋转状态', async () => {
    await page.locator('#showcase').scrollIntoViewIfNeeded()
    await page.waitForTimeout(400)
    await page.locator('.pd-seg-btn', { hasText: '经典黑胶' }).click()
    await page.waitForTimeout(200)
    assert((await page.locator('.pd-frame--vinyl').count()) === 1, '未切换到经典黑胶')
    await page.locator('.pd-ctrl--play').click()
    await page.waitForTimeout(450)
    const playState = await page.locator('.pd-turntable').evaluate((el) => el.classList.contains('is-playing'))
    assert(playState, '播放后唱片未进入旋转状态')
    const vinylAnim = await page.locator('.pd-vinyl').evaluate((el) => getComputedStyle(el).animationPlayState)
    assert(vinylAnim === 'running', `黑胶动画状态异常：${vinylAnim}`)
  })

  await check('拖动进度条后歌词高亮与时间变化', async () => {
    const range = page.locator('.pd-progress input[type=range]')
    await range.evaluate((el) => {
      const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set
      setter.call(el, '48')
      el.dispatchEvent(new Event('input', { bubbles: true }))
      el.dispatchEvent(new Event('change', { bubbles: true }))
    })
    await page.waitForTimeout(700)
    const active = await page.locator('.pd-lyric.is-active .pd-lyric__zh').innerText()
    assert(active.includes('如果世界太吵') || active.includes('下一次') || active.includes('每一次'), `歌词未跟随进度：${active}`)
    const times = await page.locator('.pd-times span').first().innerText()
    assert(times !== '0:25', '时间未随进度变化')
  })

  await check('播放列表、均衡器面板与切歌', async () => {
    await page.locator('.pd-icon-btn[aria-label="展开播放列表"]').click()
    assert((await page.locator('.pd-playlist').count()) === 1, '播放列表未展开')
    await page.locator('.pd-playlist__row').nth(1).click()
    await page.waitForTimeout(250)
    assert((await page.locator('.pd-title-row h3').innerText()).includes('星屑慢行'), '切歌失败')
    await page.locator('.pd-mini-btn[aria-label="打开均衡器"]').click()
    assert((await page.locator('.pd-eq-panel').count()) === 1, '均衡器面板未展开')
    await page.locator('.pd-eq-chip', { hasText: '清澈' }).click()
    assert((await page.locator('.pd-eq-band input').first().inputValue()) === '2', '均衡器预设未生效')
    await page.locator('.pd-eq-panel .pd-icon-btn').click()
  })

  await check('横屏切换与音乐胶囊左右滑动切歌', async () => {
    await page.locator('.pd-seg-btn', { hasText: '横屏' }).click()
    await page.waitForTimeout(600)
    assert((await page.locator('.pd-frame.is-landscape').count()) === 1, '横屏样式未生效')
    await page.locator('.pd-capsule').scrollIntoViewIfNeeded()
    await page.waitForTimeout(300)
    const box = await page.locator('.pd-capsule__text').boundingBox()
    assert(box, '胶囊不可见')
    const before = await page.locator('.pd-capsule__text strong').innerText()
    await page.mouse.move(box.x + box.width / 2, box.y + box.height / 2)
    await page.mouse.down()
    await page.mouse.move(box.x + box.width / 2 - 90, box.y + box.height / 2, { steps: 8 })
    await page.mouse.up()
    await page.waitForTimeout(350)
    const after = await page.locator('.pd-capsule__text strong').innerText()
    assert(before !== after, `滑动切歌未生效：${before} → ${after}`)
    await page.locator('.pd-seg-btn', { hasText: '竖屏' }).click()
  })

  group('首页 · 视频 / 直播 / 追番')
  await check('小电视卡片进入播放器并支持弹幕、倍速与横屏展开', async () => {
    await page.locator('#video').scrollIntoViewIfNeeded()
    await page.waitForTimeout(400)
    await page.locator('.vl-video-card').first().click()
    await page.waitForTimeout(300)
    assert((await page.locator('.vl-stage').count()) === 1, '未进入视频播放页')
    assert((await page.locator('.vl-danmaku span').count()) > 0, '弹幕未显示')
    await page.locator('.vl-tool', { hasText: '弹幕开' }).click()
    assert((await page.locator('.vl-danmaku').count()) === 0, '弹幕关闭无效')
    await page.locator('.vl-tool', { hasText: '弹幕关' }).click()
    await page.locator('.vl-tool', { hasText: '调节' }).click()
    assert((await page.locator('.vl-dm-panel').count()) === 1, '弹幕调节面板未展开')
    await page.locator('.vl-tool', { hasText: '调节' }).click()
    await page.locator('.vl-tool').first().click()
    assert((await page.locator('.vl-tool').first().innerText()).includes('1.25x'), '倍速未切换')
    await page.locator('.vl-stage__cinema').click()
    await page.waitForTimeout(350)
    assert((await page.locator('.vl-cinema').count()) === 1, '横屏播放器未展开')
    await page.locator('.vl-cinema__close').click()
    await page.waitForTimeout(300)
    await page.locator('.vl-tool', { hasText: '仅听音频' }).click()
    await page.waitForTimeout(300)
    assert((await page.locator('.vl-audio-mode').count()) === 1, '仅听音频模式未出现')
    await page.locator('.vl-back').click()
    await page.waitForTimeout(200)
  })

  await check('直播切换 Twitch、搜索、进入房间、关注与实时聊天', async () => {
    await page.locator('.vl-tab', { hasText: '直播' }).click()
    await page.waitForTimeout(300)
    await page.locator('.vl-platform-switch button', { hasText: 'Twitch' }).click()
    await page.waitForTimeout(250)
    assert((await page.locator('.vl-live-card').count()) === 4, 'Twitch 演示房间数量异常')
    await page.locator('.vl-search input').fill('lo-fi')
    await page.waitForTimeout(200)
    assert((await page.locator('.vl-live-card').count()) === 1, '直播搜索筛选无效')
    await page.locator('.vl-live-card').first().click()
    await page.waitForTimeout(350)
    assert((await page.locator('.vl-live-room').count()) === 1, '未进入直播间')
    const follow = page.locator('.vl-follow')
    await follow.click()
    assert((await follow.getAttribute('aria-pressed')) === 'true', '关注未生效')
    const rowsBefore = await page.locator('.vl-chat__row').count()
    await page.waitForTimeout(2800)
    const rowsAfter = await page.locator('.vl-chat__row').count()
    assert(rowsAfter > rowsBefore, '实时聊天消息未增长')
    await page.locator('.vl-live-subtabs button', { hasText: '主播资料' }).click()
    assert((await page.locator('.vl-profile').count()) === 1, '主播资料未显示')
    await page.locator('.vl-live-subtabs button', { hasText: '相关推荐' }).click()
    assert((await page.locator('.vl-related__row').count()) > 0, '相关推荐为空')
    await page.locator('.vl-back').click()
  })

  await check('追番页展示 Kazumi 独立应用说明与真实链接', async () => {
    await page.locator('.vl-tab', { hasText: '追番' }).click()
    await page.waitForTimeout(300)
    assert((await page.locator('.vl-kazumi-card').count()) === 1, 'Kazumi 卡片缺失')
    const links = await page.locator('.vl-kazumi-links a').evaluateAll((els) => els.map((e) => e.getAttribute('href')))
    assert(links.every((h) => h && h.startsWith('https://github.com/Predidit/Kazumi')), 'Kazumi 链接不是真实仓库地址')
    const text = await page.locator('.vl-anime').innerText()
    assert(text.includes('独立开源') && text.includes('2.5.0'), 'Kazumi 说明不完整')
  })

  group('首页 · 图文 / 阅读 / 浏览器')
  await check('图文来源筛选、切换文章、灯箱、评论与点赞', async () => {
    await page.locator('#feed').scrollIntoViewIfNeeded()
    await page.waitForTimeout(400)
    await page.locator('.feed-chip--source', { hasText: '知乎' }).click()
    await page.waitForTimeout(250)
    assert((await page.locator('.feed-card').count()) === 2, '知乎筛选结果数量异常')
    await page.locator('.feed-chip--source', { hasText: 'B站' }).click()
    await page.waitForTimeout(250)
    await page.locator('.feed-card__btn').nth(1).click()
    await page.waitForTimeout(250)
    assert((await page.locator('.feed-reader__head h3').innerText()).includes('小电视二楼'), '切换文章失败')
    await page.locator('.feed-gallery__item').first().click()
    await page.waitForTimeout(300)
    assert((await page.locator('.lightbox').count()) === 1, '图片灯箱未打开')
    await page.keyboard.press('Escape')
    await page.waitForTimeout(250)
    assert((await page.locator('.lightbox').count()) === 0, 'Esc 未关闭灯箱')
    await page.locator('.feed-reader__tabs button', { hasText: '评论' }).click()
    assert((await page.locator('.feed-comment').count()) > 0, '评论区未显示')
    await page.locator('.feed-reader__tabs button', { hasText: '正文' }).click()
    await page.locator('.feed-action').first().click()
    assert((await page.locator('.feed-action').first().getAttribute('aria-pressed')) === 'true', '点赞未生效')
    await page.locator('.feed-expand').click()
    await page.waitForTimeout(150)
    assert((await page.locator('.feed-expand').innerText()).includes('收起'), '展开全文未生效')
  })

  await check('阅读器翻页、菜单呼出、字号、背景、目录与书签', async () => {
    await page.locator('#reading').scrollIntoViewIfNeeded()
    await page.waitForTimeout(400)
    const pageNo = page.locator('.reader-page__foot span').last()
    assert((await pageNo.innerText()).includes('1 / 6'), '初始页码异常')
    await page.locator('.reader-controls button', { hasText: '下一页' }).click()
    await page.waitForTimeout(450)
    assert((await pageNo.innerText()).includes('2 / 6'), '下一页失败')
    await page.locator('.reader-controls button', { hasText: '上一页' }).click()
    await page.waitForTimeout(450)
    assert((await pageNo.innerText()).includes('1 / 6'), '上一页失败')
    await page.locator('.reader-sheet').click({ position: { x: 180, y: 250 } })
    await page.waitForTimeout(350)
    assert(!(await page.locator('.reader-topbar').evaluate((el) => el.classList.contains('is-visible'))), '点击页面中央未隐藏菜单')
    await page.locator('.reader-reveal-hint').click()
    await page.waitForTimeout(300)
    await page.locator('.reader-controls__settings').click()
    await page.waitForTimeout(250)
    const fontBefore = await page.locator('.reader-frame').evaluate((el) => el.style.getPropertyValue('--reader-font'))
    await page.locator('.reader-stepper button').last().click()
    const fontAfter = await page.locator('.reader-frame').evaluate((el) => el.style.getPropertyValue('--reader-font'))
    assert(fontBefore !== fontAfter, '字号调整无效')
    await page.locator('.reader-bg-option', { hasText: '深色' }).click()
    assert((await page.locator('.reader-frame').getAttribute('data-bg')) === 'dark', '阅读背景切换无效')
    await page.locator('.reader-settings__head button').click()
    await page.locator('.reader-topbar button[aria-label="打开章节目录"]').click()
    await page.waitForTimeout(300)
    await page.locator('.reader-toc li button').nth(2).click()
    await page.waitForTimeout(500)
    assert((await pageNo.innerText()).includes('5 / 6'), '目录跳转失败')
    const bookmark = page.locator('.reader-topbar button').last()
    const pressedBefore = await bookmark.getAttribute('aria-pressed')
    await bookmark.click()
    assert((await bookmark.getAttribute('aria-pressed')) !== pressedBefore, '书签切换失败')
  })

  await check('浏览器：搜索、标签、收藏、阅读模式、夜间模式、AI 总结、无痕与权限', async () => {
    await page.locator('#browser').scrollIntoViewIfNeeded()
    await page.waitForTimeout(400)
    await page.locator('.browser-search input').fill('安静的工具')
    await page.locator('.browser-search__submit').click()
    await page.waitForTimeout(250)
    assert((await page.locator('.browser-results').count()) === 1, '本地搜索结果未出现')
    assert((await page.locator('.browser-tab').count()) === 1, '标签页标题未更新')
    await page.locator('.browser-result').first().click()
    await page.waitForTimeout(250)
    assert((await page.locator('.browser-article').count()) === 1, '未打开本地文章')
    await page.locator('.browser-address__reader').click()
    await page.waitForTimeout(250)
    assert((await page.locator('.browser-article.is-reader').count()) === 1, '阅读模式未开启')
    await page.locator('.browser-bar__btn[title="网页深色模式"]').click()
    assert(await page.locator('.browser-window').evaluate((el) => el.classList.contains('is-night')), '夜间模式未开启')
    await page.locator('.browser-bar__btn[aria-label="收藏当前页面"]').click()
    assert((await page.locator('.browser-bar__btn[aria-label="取消收藏当前页面"]').count()) === 1, '收藏未生效')
    await page.locator('.browser-bar__btn[title="AI 网页助手"]').click()
    await page.waitForTimeout(1300)
    assert((await page.locator('.browser-ai-points li').count()) === 3, 'AI 总结未显示')
    await page.locator('.browser-panel__head button').click()
    await page.locator('.browser-bar__menu').click()
    await page.locator('.browser-menu__grid button', { hasText: '无痕模式' }).click()
    assert(await page.locator('.browser-window').evaluate((el) => el.classList.contains('is-incognito')), '无痕模式未开启')
    await page.locator('.browser-menu__grid button', { hasText: '网站权限' }).click()
    await page.waitForTimeout(200)
    const sw = page.locator('.browser-switch').first()
    await sw.click()
    assert((await sw.getAttribute('aria-checked')) === 'true', '权限开关无效')
    await page.locator('.browser-panel__head button').click()
    await page.locator('.browser-newtab').click()
    assert((await page.locator('.browser-tab').count()) === 2, '新建标签页失败')
    await page.locator('.browser-tab.is-active .browser-tab__close').click()
    assert((await page.locator('.browser-tab').count()) === 1, '关闭标签页失败')
  })

  group('首页 · 常恒 / Agent / 主题 / 下载')
  await check('常恒专注计时开始、暂停、重置', async () => {
    await page.locator('#changheng').scrollIntoViewIfNeeded()
    await page.waitForTimeout(400)
    const timeEl = page.locator('.ch-ring__center strong')
    const initial = await timeEl.innerText()
    await page.locator('.ch-timer .ch-btn--primary').click()
    await page.waitForTimeout(1600)
    const running = await timeEl.innerText()
    assert(running !== initial, '计时未开始')
    await page.locator('.ch-timer .ch-btn--primary').click()
    await page.waitForTimeout(200)
    assert((await page.locator('.ch-timer .ch-btn--primary').innerText()).includes('继续'), '暂停后按钮未变为继续')
    await page.locator('.ch-timer .ch-btn--ghost').click()
    await page.waitForTimeout(200)
    assert((await timeEl.innerText()) === initial, '重置后时间未恢复')
  })

  await check('常恒环境音试听、待办与速记编辑', async () => {
    await page.locator('.ch-master').click()
    await page.waitForTimeout(400)
    assert(await page.locator('.ch-master').evaluate((el) => el.classList.contains('is-on')), '环境音试听未开启')
    await page.locator('.ch-master').click()
    const todo = page.locator('.ch-todo').first()
    const before = await todo.getAttribute('aria-pressed')
    await todo.click()
    assert((await todo.getAttribute('aria-pressed')) !== before, '待办勾选无效')
    await page.locator('.ch-todo-add input').fill('端到端测试待办')
    await page.locator('.ch-todo-add button').click()
    assert((await page.locator('.ch-todo').count()) === 5, '添加待办失败')
    await page.locator('.ch-note-btn').click()
    await page.waitForTimeout(200)
    assert((await page.locator('.ch-note').count()) === 1, '速记编辑页未打开')
    await page.locator('.ch-note__title').fill('测试速记标题')
    await page.locator('.ch-note__actions button').click()
    await page.waitForTimeout(200)
    assert((await page.locator('.ch-note').count()) === 0, '速记未关闭')
  })

  await check('Agent 示例任务：输入动画、计划、工具卡片、暂停、完成与停止', async () => {
    await page.locator('#ai').scrollIntoViewIfNeeded()
    await page.waitForTimeout(500)
    await page.locator('.agent-chip').first().click()
    await page.waitForTimeout(450)
    assert((await page.locator('.agent-bubble--user').count()) === 1, '用户消息气泡未出现')
    await page.locator('.agent-plan').waitFor({ state: 'visible', timeout: 6000 })
    await page.locator('.agent-tool').first().waitFor({ state: 'visible', timeout: 6000 })
    await page.locator('.agent-ctrl', { hasText: '暂停' }).click()
    await page.waitForTimeout(200)
    assert((await page.locator('.agent-state').innerText()).includes('已暂停'), '暂停状态未显示')
    await page.locator('.agent-ctrl', { hasText: '继续' }).click()
    await page.locator('.agent-done').waitFor({ state: 'visible', timeout: 14000 })
    assert((await page.locator('.agent-state').innerText()).includes('已完成'), '完成状态未显示')
    await page.locator('.agent-chip').nth(3).click()
    await page.waitForTimeout(1800)
    await page.locator('.agent-ctrl--stop').click()
    await page.waitForTimeout(300)
    assert((await page.locator('.agent-stopped').count()) === 1, '停止状态未显示')
  })

  await check('主题实时换肤、预览页切换与拖动对比', async () => {
    await page.locator('#themes').scrollIntoViewIfNeeded()
    await page.waitForTimeout(500)
    const phoneBg = () => page.locator('.theme-preview-stack__overlay .tp-screen').evaluate((el) => getComputedStyle(el).backgroundColor)
    const before = await phoneBg()
    await page.locator('.theme-swatch-btn', { hasText: '纯白卡片 · 深色' }).click()
    await page.waitForTimeout(800)
    const after = await phoneBg()
    assert(before !== after, `换肤后手机背景未变化：${before} -> ${after}`)
    assert((await page.locator('.theme-current strong').innerText()).includes('深色'), '当前主题名称未更新')
    await page.locator('.theme-pages button', { hasText: '播放页' }).click()
    await page.waitForTimeout(350)
    assert((await page.locator('.tp-player-art').count()) >= 1, '播放页预览未显示')
    await page.locator('.theme-pages button', { hasText: '我的' }).click()
    await page.waitForTimeout(250)
    assert((await page.locator('.tp-profile').count()) >= 1, '我的页面预览未显示')
    await page.locator('.theme-pages button', { hasText: '横屏播放器' }).click()
    await page.waitForTimeout(300)
    assert((await page.locator('.tp-landscape').count()) >= 1, '横屏播放器预览未显示')
    await page.locator('.theme-compare input[type=range]').fill('45')
    await page.waitForTimeout(200)
    const clip = await page.locator('.theme-preview-stack__overlay').evaluate((el) => el.style.clipPath)
    assert(clip.includes('55%'), `对比裁剪未更新：${clip}`)
    assert((await page.locator('.theme-compare-handle').count()) === 1, '对比手柄未显示')
  })

  await check('下载区：版本切换、多线路选择、首屏一致性、SHA 复制、二维码与历史版本', async () => {
    await page.locator('#download').scrollIntoViewIfNeeded()
    await page.waitForTimeout(700)
    const hash = page.locator('.dl-hash code')
    const fullHash = await hash.innerText()
    assert(/^[a-f0-9]{64}$/.test(fullHash), '完整版 SHA-256 格式异常')
    const fullHref = await page.locator('.dl-main-btn').getAttribute('href')
    const heroHrefBefore = await page.locator('.hero__download').getAttribute('href')
    assert(isWhitelistedApkHref(fullHref), `完整版链接异常：${fullHref}`)
    assert(fullHref === heroHrefBefore, `首屏按钮与底部下载区链接不一致：${heroHrefBefore} vs ${fullHref}`)

    // 打开线路选择面板并手动切换至 CDN 加速，确认首屏与底部同步更新
    await page.locator('.dl-line-trigger').click()
    await page.waitForTimeout(250)
    assert(await page.locator('.dl-line-panel').isVisible(), '线路选择面板未打开')
    const cdnOption = page.locator('.dl-line-option', { hasText: 'CDN 加速' })
    assert((await cdnOption.count()) === 1, '缺少 CDN 加速线路选项')
    await cdnOption.click()
    await page.waitForTimeout(250)
    const cdnHref = await page.locator('.dl-main-btn').getAttribute('href')
    const heroCdnHref = await page.locator('.hero__download').getAttribute('href')
    assert(cdnHref && cdnHref.startsWith('https://cdn.gh-proxy.org/https://github.com/EricBerglin/Lite-Music/releases/download/'), `切换到 CDN 后链接异常：${cdnHref}`)
    assert(cdnHref === heroCdnHref, '切换线路后首屏下载按钮未同步')

    // 刷新页面验证线路偏好从 localStorage 恢复
    await page.reload({ waitUntil: 'networkidle' })
    await page.locator('#download').scrollIntoViewIfNeeded()
    await page.waitForTimeout(450)
    const restoredHref = await page.locator('.dl-main-btn').getAttribute('href')
    assert(restoredHref === cdnHref, `刷新页面后线路偏好未恢复：${restoredHref} vs ${cdnHref}`)

    // 切换至官方源并测试键盘 Escape 关闭面板
    await page.locator('.dl-line-trigger').click()
    await page.waitForTimeout(200)
    await page.keyboard.press('Escape')
    await page.waitForTimeout(150)
    assert(!(await page.locator('.dl-line-panel').isVisible()), '按 Escape 未关闭线路面板')

    await page.locator('.dl-line-trigger').click()
    await page.waitForTimeout(200)
    await page.locator('.dl-line-option', { hasText: 'GitHub 官方源' }).click()
    await page.waitForTimeout(200)
    const officialHref = await page.locator('.dl-main-btn').getAttribute('href')
    assert(officialHref && officialHref.startsWith('https://github.com/EricBerglin/Lite-Music/releases/download/'), `切回官方源失败：${officialHref}`)

    // 切换轻量版，验证 SHA-256、文件名与链接立即更新且与首屏一致
    await page.locator('.dl-editions button', { hasText: '轻量版' }).click()
    await page.waitForTimeout(250)
    const liteHash = await hash.innerText()
    assert(liteHash !== fullHash && /^[a-f0-9]{64}$/.test(liteHash), '轻量版 SHA-256 未切换')
    const liteHref = await page.locator('.dl-main-btn').getAttribute('href')
    const heroLiteHref = await page.locator('.hero__download').getAttribute('href')
    assert(liteHref && liteHref.includes('-lite.apk') && isWhitelistedApkHref(liteHref), `轻量版链接异常：${liteHref}`)
    assert(liteHref === heroLiteHref, '切换轻量版后首屏按钮未同步')

    await page.locator('.dl-copy').click()
    await page.waitForTimeout(350)
    assert((await page.locator('.dl-copy').innerText()).includes('已复制'), '复制校验值未反馈成功')
    const qr = await page.locator('.dl-qr img').getAttribute('src')
    assert(qr === '/images/download-qr.svg', '二维码路径异常')
    await page.locator('.dl-history summary').click()
    await page.waitForTimeout(200)
    const historyLinks = await page.locator('.dl-history li a').evaluateAll((els) => els.map((e) => e.getAttribute('href')))
    assert(historyLinks.length >= 5 && historyLinks.every((h) => h && h.startsWith('https://github.com/EricBerglin/Lite-Music/releases/')), '历史版本链接异常')
  })

  await check('FAQ 手风琴展开收起', async () => {
    await page.locator('#faq').scrollIntoViewIfNeeded()
    await page.waitForTimeout(400)
    const item = page.locator('.faq-section .accordion__item').nth(1)
    assert(!(await item.evaluate((el) => el.classList.contains('is-open'))), '第二个问题初始应折叠')
    await item.locator('.accordion__trigger').click()
    await page.waitForTimeout(450)
    assert(await item.evaluate((el) => el.classList.contains('is-open')), '点击后未展开')
    await item.locator('.accordion__trigger').click()
    await page.waitForTimeout(450)
    assert(!(await item.evaluate((el) => el.classList.contains('is-open'))), '再次点击未收起')
  })

  await check('桌面端首页无控制台错误与横向溢出', async () => {
    assert(consoleErrors.length === 0, `控制台错误：${consoleErrors.slice(0, 2).join(' | ')}`)
    const overflow = await page.evaluate(() => ({ sw: document.documentElement.scrollWidth, cw: document.documentElement.clientWidth }))
    assert(overflow.sw <= overflow.cw + 1, `横向溢出：${JSON.stringify(overflow)}`)
  })

  await page.screenshot({ path: path.join(resultsDir, 'desktop-home.png') })
  await desktop.close()

  // =========================================================================
  // 2. 子页面与 404
  // =========================================================================
  group('独立页面')
  const subCtx = await browser.newContext({ viewport: { width: 1440, height: 900 } })
  const subPage = await subCtx.newPage()
  const subErrors = []
  subPage.on('console', (m) => {
    if (m.type() === 'error') subErrors.push(m.text())
  })
  subPage.on('pageerror', (e) => subErrors.push(e.message))

  await check('更新日志：筛选、展开历史版本、空分类说明与真实 Release 链接', async () => {
    await subPage.goto(baseUrl + '/changelog', { waitUntil: 'networkidle' })
    await subPage.waitForTimeout(500)
    assert((await subPage.locator('.cl-item').count()) === 5, '正式版本数量异常')
    await subPage.locator('.cl-filter', { hasText: '新增功能' }).click()
    await subPage.waitForTimeout(250)
    assert((await subPage.locator('.cl-tag--pink').count()) > 0, '新增功能筛选无内容')
    await subPage.locator('.cl-filter', { hasText: '问题修复' }).click()
    await subPage.waitForTimeout(250)
    assert((await subPage.locator('.cl-empty').count()) === 1, '空分类未显示说明')
    await subPage.locator('.cl-filter', { hasText: '实验性' }).click()
    await subPage.waitForTimeout(250)
    assert((await subPage.locator('.cl-card--exp').count()) === 1, '实验性进展卡片缺失')
    await subPage.locator('.cl-filter', { hasText: '全部更新' }).click()
    await subPage.waitForTimeout(250)
    const toggle = subPage.locator('.cl-toggle').first()
    await toggle.click()
    await subPage.waitForTimeout(300)
    const hrefs = await subPage.locator('.cl-release-link').evaluateAll((els) => els.map((e) => e.getAttribute('href')))
    assert(hrefs.length === 5 && hrefs.every((h) => h && h.startsWith('https://github.com/EricBerglin/Lite-Music/releases/tag/')), 'Release 链接异常')
  })

  await check('使用帮助：搜索过滤、权限表与指南', async () => {
    await subPage.goto(baseUrl + '/help', { waitUntil: 'networkidle' })
    await subPage.waitForTimeout(500)
    assert((await subPage.locator('.help-guide').count()) === 6, '快速上手指南数量异常')
    await subPage.locator('.help-search input').fill('Kazumi')
    await subPage.waitForTimeout(300)
    const note = await subPage.locator('.help-result-note').innerText()
    assert(note.includes('匹配到'), '搜索结果提示未出现')
    assert((await subPage.locator('.help-guide').count()) >= 1, '指南未被搜索过滤')
    assert((await subPage.locator('.help-table tbody tr').count()) === 8, '权限表行数异常')
    await subPage.locator('.help-search button').click()
    await subPage.waitForTimeout(200)
    assert((await subPage.locator('.help-guide').count()) === 6, '清空搜索后指南未恢复')
  })

  await check('隐私与安全页面完整渲染', async () => {
    await subPage.goto(baseUrl + '/privacy', { waitUntil: 'networkidle' })
    await subPage.waitForTimeout(400)
    assert((await subPage.locator('.legal-section').count()) === 10, '隐私章节数量异常')
    const text = await subPage.locator('.legal-content').innerText()
    assert(text.includes('本地优先') && text.includes('Agent Runtime') && text.includes('无痕'), '隐私关键内容缺失')
  })

  await check('开源许可页面：MIT 全文与第三方声明', async () => {
    await subPage.goto(baseUrl + '/opensource', { waitUntil: 'networkidle' })
    await subPage.waitForTimeout(400)
    const license = await subPage.locator('.license-block').innerText()
    assert(license.includes('MIT License') && license.includes('THE SOFTWARE IS PROVIDED "AS IS"'), 'MIT 许可全文缺失')
    assert((await subPage.locator('.notice-item').count()) >= 5, '第三方声明数量不足')
    const text = await subPage.locator('.legal-content').innerText()
    assert(text.includes('GPL-3.0') && text.includes('MPL-2.0') && text.includes('OFL'), '许可类型缺失')
  })

  await check('未知路径显示 404 且可返回首页', async () => {
    await subPage.goto(baseUrl + '/this-page-does-not-exist', { waitUntil: 'networkidle' })
    await subPage.waitForTimeout(500)
    assert((await subPage.locator('.nf-code').innerText()).replace(/\s/g, '') === '404', '404 页面未渲染')
    await subPage.locator('.nf-actions a', { hasText: '返回首页' }).click()
    await subPage.waitForTimeout(700)
    assert((await subPage.locator('.hero__title').count()) === 1, '返回首页失败')
  })

  await check('子页面无控制台错误', async () => {
    assert(subErrors.length === 0, `控制台错误：${subErrors.slice(0, 2).join(' | ')}`)
  })
  await subCtx.close()

  // =========================================================================
  // 3. 响应式与移动端交互
  // =========================================================================
  group('响应式宽度检查')
  const widths = [320, 360, 375, 390, 412, 430, 768, 1024, 1280, 1440, 1920]
  const respCtx = await browser.newContext({ viewport: { width: 390, height: 844 }, deviceScaleFactor: 1 })
  const respPage = await respCtx.newPage()
  for (const w of widths) {
    await check(`宽度 ${w}px 首页无横向溢出`, async () => {
      await respPage.setViewportSize({ width: w, height: w <= 430 ? 844 : 900 })
      await respPage.goto(baseUrl + '/', { waitUntil: 'networkidle' })
      await respPage.waitForTimeout(600)
      const m = await respPage.evaluate(() => ({ sw: document.documentElement.scrollWidth, cw: document.documentElement.clientWidth, bw: document.body.scrollWidth }))
      assert(m.sw <= m.cw + 1 && m.bw <= m.cw + 1, `横向溢出：${JSON.stringify(m)}`)
    })
  }
  await respCtx.close()

  group('移动端体验（390×844）')
  const mob = await browser.newContext({ viewport: { width: 390, height: 844 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true })
  const mp = await mob.newPage()
  const mobErrors = []
  mp.on('console', (m) => {
    if (m.type() === 'error') mobErrors.push(m.text())
  })
  mp.on('pageerror', (e) => mobErrors.push(e.message))
  await mp.goto(baseUrl + '/', { waitUntil: 'networkidle' })
  await mp.waitForTimeout(900)

  await check('移动端首屏下载按钮可见且主视觉未造成溢出', async () => {
    const btn = mp.locator('.hero__download')
    const box = await btn.boundingBox()
    assert(box && box.y >= 0 && box.y + box.height <= 844, `下载按钮不在首屏：${JSON.stringify(box)}`)
    assert((await btn.getAttribute('href')).startsWith('https://github.com/'), '下载按钮链接异常')
    const mascot = await mp.locator('.hero__mascot').boundingBox()
    assert(mascot && mascot.width > 100, '站娘未正常显示')
  })

  await check('移动端折叠菜单可打开、跳转并关闭', async () => {
    await mp.locator('.mobile-menu-btn').click()
    await mp.waitForTimeout(300)
    assert((await mp.locator('.mobile-menu').count()) === 1, '移动菜单未打开')
    await mp.locator('.mobile-menu__link', { hasText: '功能探索' }).click()
    await mp.waitForTimeout(1000)
    assert((await mp.locator('.mobile-menu').count()) === 0, '点击导航后菜单未关闭')
    const y = await mp.evaluate(() => window.scrollY)
    assert(y > 300, '未滚动到功能区域')
  })

  await check('移动端底部悬浮下载条出现并在下载区隐藏', async () => {
    await mp.evaluate(() => window.scrollTo(0, window.innerHeight * 1.4))
    await mp.waitForTimeout(500)
    const bar = mp.locator('.mobile-download-bar')
    assert(await bar.evaluate((el) => el.classList.contains('is-visible')), '滚动后悬浮下载条未出现')
    await mp.locator('#download').scrollIntoViewIfNeeded()
    await mp.waitForTimeout(800)
    assert(!(await bar.evaluate((el) => el.classList.contains('is-visible'))), '进入下载区后悬浮条未隐藏')
  })

  await check('移动端回到顶部按钮可用', async () => {
    await mp.locator('.back-to-top').click()
    await mp.waitForFunction(() => window.scrollY < 40, null, { timeout: 4000 })
    assert((await mp.evaluate(() => window.scrollY)) < 40, '回到顶部失败')
  })

  await check('移动端图文信息流进入阅读页并可返回', async () => {
    await mp.locator('#feed').scrollIntoViewIfNeeded()
    await mp.waitForTimeout(500)
    assert(!(await mp.locator('.feed-reader').isVisible()), '移动端初始不应显示阅读栏')
    await mp.locator('.feed-card__btn').first().click()
    await mp.waitForTimeout(450)
    assert(await mp.locator('.feed-reader').isVisible(), '点击帖子后未进入阅读页')
    await mp.locator('.feed-reader__back').click()
    await mp.waitForTimeout(350)
    assert(await mp.locator('.feed-stream').isVisible(), '返回信息流失败')
  })

  await check('移动端横向滑动切换视频 / 直播 / 追番', async () => {
    await mp.locator('#video').scrollIntoViewIfNeeded()
    await mp.waitForTimeout(600)
    const phone = await mp.locator('.vl-phone').boundingBox()
    assert(phone, '手机模型不可见')
    const y = phone.y + 90
    await mp.touchscreen.tap(phone.x + phone.width / 2, y)
    await mp.evaluate(
      ({ x, y }) => {
        const el = document.querySelector('.vl-phone')
        const opts = (cx) => ({ bubbles: true, pointerId: 1, pointerType: 'touch', clientX: cx, clientY: y })
        el.dispatchEvent(new PointerEvent('pointerdown', opts(x + 100)))
        el.dispatchEvent(new PointerEvent('pointerup', opts(x - 30)))
      },
      { x: phone.x + phone.width / 2, y },
    )
    await mp.waitForTimeout(450)
    const activeTab = await mp.locator('.vl-tab.is-active strong').innerText()
    assert(activeTab === '直播', `滑动切换未生效，当前：${activeTab}`)
  })

  await check('移动端播放器横屏预览可展示', async () => {
    await mp.locator('#showcase').scrollIntoViewIfNeeded()
    await mp.waitForTimeout(500)
    await mp.locator('.pd-seg-btn', { hasText: '横屏' }).click()
    await mp.waitForTimeout(650)
    const frame = await mp.locator('.pd-frame').boundingBox()
    assert(frame && frame.width <= 390 && frame.height > 250, `横屏播放器尺寸异常：${JSON.stringify(frame)}`)
    const overflow = await mp.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
    assert(overflow <= 1, `横屏模式出现横向溢出：${overflow}`)
  })

  await check('移动端主题预览无溢出', async () => {
    await mp.locator('#themes').scrollIntoViewIfNeeded()
    await mp.waitForTimeout(500)
    await mp.locator('.theme-swatch-btn', { hasText: '卡片风 · 深色' }).click()
    await mp.waitForTimeout(600)
    await mp.locator('.theme-pages button', { hasText: '横屏播放器' }).click()
    await mp.waitForTimeout(300)
    const overflow = await mp.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
    assert(overflow <= 1, `移动端主题区横向溢出：${overflow}`)
  })

  await check('移动端无控制台错误', async () => {
    assert(mobErrors.length === 0, `控制台错误：${mobErrors.slice(0, 2).join(' | ')}`)
  })

  await mp.screenshot({ path: path.join(resultsDir, 'mobile-home.png') })
  await mob.close()

  // =========================================================================
  // 4. 下载链接与外链安全
  // =========================================================================
  group('链接安全扫描')
  const secCtx = await browser.newContext({ viewport: { width: 1440, height: 900 } })
  const secPage = await secCtx.newPage()
  await secPage.goto(baseUrl + '/', { waitUntil: 'networkidle' })
  await secPage.waitForTimeout(500)
  await check('页面不存在危险协议链接，APK 链接均通过 HTTPS 白名单', async () => {
    const links = await secPage.locator('a[href]').evaluateAll((els) => els.map((e) => ({ href: e.getAttribute('href') || '', target: e.getAttribute('target') || '', rel: e.getAttribute('rel') || '' })))
    const badProtocol = links.filter((l) => /^(javascript|data|vbscript):/i.test(l.href) || l.href.startsWith('http://'))
    assert(badProtocol.length === 0, `发现危险或明文链接：${JSON.stringify(badProtocol.slice(0, 3))}`)
    const apk = links.filter((l) => l.href.includes('.apk'))
    assert(apk.length >= 1, '页面未找到 APK 链接')
    assert(apk.every((l) => l.href.startsWith('https://github.com/EricBerglin/Lite-Music/releases/download/')), '存在不在白名单内的 APK 链接')
    const blank = links.filter((l) => l.target === '_blank' && !l.rel.includes('noopener'))
    assert(blank.length === 0, `外链缺少 noopener：${JSON.stringify(blank.slice(0, 2))}`)
  })
  await secCtx.close()
} finally {
  await browser.close()
  stopPreview()
}

const failed = results.filter((r) => !r.ok)
const summary = {
  ranAt: new Date().toISOString(),
  baseUrl,
  total: results.length,
  passed: results.length - failed.length,
  failed: failed.length,
  results,
}
await writeFile(path.join(resultsDir, 'e2e-report.json'), JSON.stringify(summary, null, 2) + '\n', 'utf8')
console.log(`\n═══ 测试汇总：${summary.passed}/${summary.total} 通过，${summary.failed} 失败 ═══`)
if (failed.length) {
  for (const f of failed) console.log(`  ✗ [${f.group}] ${f.name}: ${f.error}`)
  process.exit(1)
}
