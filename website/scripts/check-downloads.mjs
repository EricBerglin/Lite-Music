/**
 * 下载链接与发布配置安全检查（不发起大文件下载）。
 * 检查项：
 * - 所有 APK 链接必须 HTTPS 且位于 GitHub 仓库 Releases 下载白名单路径
 * - SHA-256 为 64 位十六进制，大小 > 0
 * - Release 页面与历史版本链接位于白名单
 * - 可选：--remote 参数会向下载地址发起 HEAD 请求，确认可访问（GitHub 返回 302 后跟随到 CDN）
 * - 源码与配置中不出现常见私密凭证模式
 */
import { readFile, readdir } from 'node:fs/promises'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const root = path.resolve(__dirname, '..')
const checkRemote = process.argv.includes('--remote')

const site = JSON.parse(await readFile(path.join(root, 'config/site.json'), 'utf8'))
const release = JSON.parse(await readFile(path.join(root, 'config/release.json'), 'utf8'))

const errors = []
const warnings = []
const checks = []

function ok(msg) {
  checks.push(msg)
}

function fail(msg) {
  errors.push(msg)
}

const downloadPrefix = `/${site.repo.owner}/${site.repo.name}${site.downloadPathPrefix}`
const releasePrefix = `/${site.repo.owner}/${site.repo.name}${site.releasePagePathPrefix}`

function assertDownload(url, label) {
  try {
    const u = new URL(url)
    if (u.protocol !== 'https:') fail(`${label}: 不是 HTTPS (${url})`)
    if (u.hostname !== 'github.com') fail(`${label}: 主机不在白名单 (${u.hostname})`)
    if (!u.pathname.startsWith(downloadPrefix)) fail(`${label}: 路径不在下载白名单 (${u.pathname})`)
    if (u.username || u.password) fail(`${label}: 不允许包含凭证`)
    if (u.protocol === 'https:' && u.hostname === 'github.com' && u.pathname.startsWith(downloadPrefix)) ok(`${label}: HTTPS + 下载白名单通过`)
  } catch {
    fail(`${label}: URL 无法解析 (${url})`)
  }
}

function assertReleasePage(url, label) {
  try {
    const u = new URL(url)
    if (u.protocol !== 'https:' || u.hostname !== 'github.com' || !(u.pathname === releasePrefix || u.pathname.startsWith(`${releasePrefix}/`))) {
      fail(`${label}: Release 页面不在白名单 (${url})`)
    } else {
      ok(`${label}: Release 页面白名单通过`)
    }
  } catch {
    fail(`${label}: Release URL 无法解析 (${url})`)
  }
}

function assertSha(sha, label) {
  if (!/^[a-f0-9]{64}$/i.test(sha || '')) fail(`${label}: SHA-256 格式无效`)
  else ok(`${label}: SHA-256 格式通过`)
}

if (release.published) {
  assertDownload(release.downloadUrl, '完整版 APK')
  assertSha(release.sha256, '完整版 APK')
  if (!(release.apkSize > 0)) fail('完整版 APK 大小无效')
  assertReleasePage(release.releaseUrl, '最新 Release 页面')
  if (release.lite) {
    assertDownload(release.lite.downloadUrl, '轻量版 APK')
    assertSha(release.lite.sha256, '轻量版 APK')
    if (!(release.lite.apkSize > 0)) fail('轻量版 APK 大小无效')
  }
  for (const h of release.history || []) {
    assertReleasePage(h.releaseUrl, `历史版本 ${h.tagName}`)
  }
  for (const b of release.backupUrls || []) {
    if (!/^https:\/\//i.test(b.url)) fail(`备用下载地址必须是 HTTPS: ${b.url}`)
    else warnings.push(`备用下载地址 ${b.label || b.url} 使用外部主机，请自行确认可信度。`)
  }
  for (const u of release.backupUrls || []) {
    if (!/^https:\/\//i.test(u.url)) fail('备用下载地址未通过 HTTPS 检查')
  }
} else {
  ok('当前配置为暂未发布：下载按钮会自动禁用，不校验 APK 链接。')
}

// 校验 GitHub latest 页面（静态配置）
if (site.repo.latestReleaseUrl !== `https://github.com/${site.repo.owner}/${site.repo.name}/releases/latest`) {
  fail('latestReleaseUrl 与仓库配置不一致')
} else {
  ok('latestReleaseUrl 与仓库配置一致')
}

// 校验二维码指向
const qrSvg = await readFile(path.join(root, 'public/images/download-qr.svg'), 'utf8')
if (qrSvg.includes('<svg')) ok('下载二维码 SVG 存在')
else fail('下载二维码 SVG 无效')

// 扫描源码/配置中疑似机密（排除 node_modules、.shots、dist、.git）
const secretPatterns = [
  { name: 'GitHub PAT', re: /gh[pousr]_[A-Za-z0-9_]{30,}/ },
  { name: 'OpenAI/DeepSeek 风格密钥', re: /sk-[A-Za-z0-9]{20,}/ },
  { name: '私钥块', re: /-----BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY-----/ },
  { name: 'AWS Access Key', re: /AKIA[0-9A-Z]{16}/ },
]
const skipDirs = new Set(['node_modules', '.git', 'dist', '.shots', '.gradle'])
async function scan(dir) {
  const entries = await readdir(dir, { withFileTypes: true })
  for (const e of entries) {
    if (skipDirs.has(e.name)) continue
    const p = path.join(dir, e.name)
    if (e.isDirectory()) {
      await scan(p)
    } else if (/\.(ts|tsx|js|mjs|json|md|html|yml|yaml|toml)$/i.test(e.name) && e.name !== 'check-downloads.mjs') {
      const text = await readFile(p, 'utf8')
      for (const pat of secretPatterns) {
        if (pat.re.test(text)) fail(`疑似敏感信息（${pat.name}）出现在 ${path.relative(root, p)}`)
      }
    }
  }
}
await scan(root)
ok('源码与配置敏感信息扫描完成')

if (checkRemote && release.published) {
  const targets = [
    ['完整版 APK', release.downloadUrl],
    ...(release.lite ? [['轻量版 APK', release.lite.downloadUrl]] : []),
    ['最新 Release 页面', release.releaseUrl],
  ]
  for (const [label, url] of targets) {
    try {
      const res = await fetch(url, { method: 'HEAD', redirect: 'follow' })
      if (res.ok) ok(`${label}: 远程可访问 HTTP ${res.status}`)
      else fail(`${label}: 远程返回 HTTP ${res.status}`)
    } catch (err) {
      fail(`${label}: 远程检查失败 (${err.message})`)
    }
  }
}

for (const c of checks) console.log('  ✓ ' + c)
for (const w of warnings) console.warn('  ! ' + w)
if (errors.length) {
  console.error('\n下载安全检查未通过：')
  for (const e of errors) console.error('  ✗ ' + e)
  process.exit(1)
}
console.log(`\n下载安全检查通过：${checks.length} 项通过，0 项失败。`)
