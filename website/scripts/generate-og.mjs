/**
 * 使用本机 Chrome 渲染 1200×630 的社交分享预览图。
 * 用法：node scripts/generate-og.mjs
 */
import { chromium } from 'playwright-core'
import path from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { access } from 'node:fs/promises'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const root = path.resolve(__dirname, '..')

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
      // try next
    }
  }
  throw new Error('未找到可用的 Chrome / Edge 可执行文件，请设置 CHROME_PATH')
}

async function main() {
  const executablePath = await findChrome()
  const browser = await chromium.launch({ executablePath, headless: true })
  const page = await browser.newPage({ viewport: { width: 1200, height: 630 }, deviceScaleFactor: 1 })
  const url = pathToFileURL(path.join(root, 'scripts/og-template.html')).href
  await page.goto(url, { waitUntil: 'networkidle' })
  await page.evaluate(() => document.fonts.ready)
  await page.waitForTimeout(300)
  await page.screenshot({ path: path.join(root, 'public/images/og-cover.png'), type: 'png' })
  await browser.close()
  console.log('已生成 public/images/og-cover.png（1200×630）')
}

main().catch((err) => {
  console.error('生成 OG 图片失败：', err.message)
  process.exitCode = 1
})
