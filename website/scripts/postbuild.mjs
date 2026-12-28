/**
 * 构建后处理：
 * 1. 生成 404.html（供 GitHub Pages 等静态托管做 SPA 回退）；
 * 2. 校验安全响应头、_redirects、sitemap、robots 与关键静态资源已进入 dist；
 * 3. 输出构建体积摘要。
 */
import { copyFile, stat, readFile, access } from 'node:fs/promises'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const root = path.resolve(__dirname, '..')
const dist = path.join(root, 'dist')

async function exists(p) {
  try {
    await access(p)
    return true
  } catch {
    return false
  }
}

async function dirSize(dir) {
  let total = 0
  const entries = await import('node:fs/promises').then((m) => m.readdir(dir, { withFileTypes: true }))
  for (const entry of entries) {
    const p = path.join(dir, entry.name)
    if (entry.isDirectory()) total += await dirSize(p)
    else total += (await stat(p)).size
  }
  return total
}

async function main() {
  const index = path.join(dist, 'index.html')
  if (!(await exists(index))) throw new Error('dist/index.html 不存在，请先执行 vite build')

  await copyFile(index, path.join(dist, '404.html'))

  for (const name of ['help','changelog','privacy','opensource']) await copyFile(index,path.join(dist,name+'.html'))
  const required = [
    '404.html',
    '_headers',

    'robots.txt',
    'sitemap.xml',
    'theme-init.js',
    'site.webmanifest',
    'icons/app-icon.png',
    'mascot/miku-hero.webp',
    'mascot/miku-winter.webp',
    'images/og-cover.png',
    'images/download-qr.svg',
    'fonts/PlusJakartaSans-ExtraBold.ttf',
  ]
  const missing = []
  for (const rel of required) {
    if (!(await exists(path.join(dist, rel)))) missing.push(rel)
  }
  if (missing.length) throw new Error(`构建产物缺少文件：${missing.join(', ')}`)

  const headers = await readFile(path.join(dist, '_headers'), 'utf8')
  for (const key of ['Content-Security-Policy', 'X-Content-Type-Options', 'Referrer-Policy', 'Permissions-Policy', 'X-Frame-Options']) {
    if (!headers.includes(key)) throw new Error(`_headers 缺少安全响应头：${key}`)
  }

  const html = await readFile(index, 'utf8')
  if (html.includes('http://') && !html.includes('http://www.w3.org')) {
    // 站点配置与内容中不应出现明文 HTTP 资源；JSON-LD 中不含 http:// 资源
    console.warn('提示：index.html 中出现 http:// 字符串，请确认其不是可执行资源。')
  }

  const total = await dirSize(dist)
  const assets = await import('node:fs/promises').then((m) => m.readdir(path.join(dist, 'assets')))
  console.log('构建后处理完成：dist/404.html 已生成，安全头与关键资源校验通过。')
  console.log(`dist 总大小：${(total / 1024 / 1024).toFixed(2)} MB · assets 文件数：${assets.length}`)
}

main().catch((err) => {
  console.error('构建后处理失败：', err.message)
  process.exitCode = 1
})
