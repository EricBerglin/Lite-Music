import { readFile, writeFile } from 'node:fs/promises'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const root = path.resolve(__dirname, '..')

function escapeHtml(s) {
  return String(s ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

async function main() {
  const site = JSON.parse(await readFile(path.join(root, 'config/site.json'), 'utf8'))
  const release = JSON.parse(await readFile(path.join(root, 'config/release.json'), 'utf8'))
  const base = (process.env.SITE_URL || site.siteUrl || '').replace(/\/+$/, '')
  const url = (p) => `${base}${p}`
  const image = url(site.ogImage || '/images/og-cover.png')

  const published = Boolean(
    release.published &&
      release.versionName &&
      release.downloadUrl &&
      /^https:\/\/github\.com\//.test(release.downloadUrl) &&
      /^[a-f0-9]{64}$/i.test(release.sha256),
  )

  const software = {
    '@type': 'SoftwareApplication',
    '@id': `${url('/')}#software`,
    name: site.name,
    alternateName: ['Lite Music', 'MikuMiku Android'],
    description: site.description,
    applicationCategory: 'MultimediaApplication',
    applicationSubCategory: '音乐、视频、阅读与效率工具',
    operatingSystem: 'Android 8.0+',
    processorRequirements: 'arm64-v8a',
    inLanguage: 'zh-CN',
    license: 'https://opensource.org/license/mit',
    isAccessibleForFree: true,
    sameAs: [site.repo.url],
    ...(published
      ? {
          softwareVersion: release.versionName,
          fileSize: `${(release.apkSize / 1_000_000).toFixed(1)} MB`,
          downloadUrl: release.downloadUrl,
          installUrl: release.downloadUrl,
          releaseNotes: url('/changelog'),
          datePublished: release.publishedAt,
          offers: {
            '@type': 'Offer',
            price: '0',
            priceCurrency: 'CNY',
            availability: 'https://schema.org/InStock',
            url: url('/#download'),
          },
        }
      : {}),
  }

  const website = {
    '@type': 'WebSite',
    '@id': `${url('/')}#website`,
    name: site.name,
    url: url('/'),
    description: site.description,
    inLanguage: 'zh-CN',
    publisher: { '@type': 'Organization', name: site.name, url: url('/') },
  }

  const jsonLd = JSON.stringify({ '@context': 'https://schema.org', '@graph': [website, software] })

  const head = `    <title>${escapeHtml(site.title)}</title>
    <meta name="description" content="${escapeHtml(site.description)}" />
    <meta name="author" content="${escapeHtml(site.name)}" />
    <meta name="robots" content="index, follow" />
    <link rel="canonical" href="${escapeHtml(url('/'))}" />
    <meta name="theme-color" content="${escapeHtml(site.themeColor)}" media="(prefers-color-scheme: light)" />
    <meta name="theme-color" content="#0E0B12" media="(prefers-color-scheme: dark)" />
    <meta property="og:type" content="website" />
    <meta property="og:locale" content="zh_CN" />
    <meta property="og:site_name" content="${escapeHtml(site.name)}" />
    <meta property="og:title" content="${escapeHtml(site.title)}" />
    <meta property="og:description" content="${escapeHtml(site.description)}" />
    <meta property="og:url" content="${escapeHtml(url('/'))}" />
    <meta property="og:image" content="${escapeHtml(image)}" />
    <meta property="og:image:width" content="1200" />
    <meta property="og:image:height" content="630" />
    <meta property="og:image:alt" content="MikuMiku - 听见喜欢，发现更多" />
    <meta name="twitter:card" content="summary_large_image" />
    <meta name="twitter:title" content="${escapeHtml(site.title)}" />
    <meta name="twitter:description" content="${escapeHtml(site.description)}" />
    <meta name="twitter:image" content="${escapeHtml(image)}" />
    <script type="application/ld+json">${jsonLd.replace(/</g, '\\u003c')}</script>`

  const indexPath = path.join(root, 'index.html')
  const html = await readFile(indexPath, 'utf8')
  const next = html.replace(/<!-- SEO:START -->[\s\S]*?<!-- SEO:END -->/, `<!-- SEO:START -->\n${head}\n    <!-- SEO:END -->`)
  if (next === html && !html.includes(head.slice(0, 80))) {
    throw new Error('index.html 中未找到 SEO 标记')
  }
  await writeFile(indexPath, next, 'utf8')

  const routes = [
    { path: '/', changefreq: 'weekly', priority: '1.0' },
    { path: '/changelog', changefreq: 'weekly', priority: '0.7' },
    { path: '/help', changefreq: 'monthly', priority: '0.7' },
    { path: '/privacy', changefreq: 'monthly', priority: '0.5' },
    { path: '/opensource', changefreq: 'monthly', priority: '0.5' },
  ]
  const lastmod = site.lastUpdated || new Date().toISOString().slice(0, 10)
  const sitemap = `<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
${routes
  .map(
    (r) => `  <url>
    <loc>${escapeHtml(url(r.path))}</loc>
    <lastmod>${lastmod}</lastmod>
    <changefreq>${r.changefreq}</changefreq>
    <priority>${r.priority}</priority>
  </url>`,
  )
  .join('\n')}
</urlset>
`
  await writeFile(path.join(root, 'public/sitemap.xml'), sitemap, 'utf8')
  await writeFile(
    path.join(root, 'public/robots.txt'),
    `User-agent: *\nAllow: /\n\nSitemap: ${url('/sitemap.xml')}\n`,
    'utf8',
  )
  console.log(`SEO 已同步：${base || '(空站点地址)'} · 版本 ${published ? release.versionName : '暂未发布'}`)
}

main().catch((err) => {
  console.error('SEO 同步失败：', err)
  process.exitCode = 1
})
