import { Link } from 'react-router-dom'
import {
  ArrowUpRight,
  BookOpen,
  Box,
  CheckCircle2,
  ExternalLink,
  FileCode2,
  Github,
  HeartHandshake,
  Scale,
  ShieldCheck,
  Terminal,
} from 'lucide-react'
import { usePageMeta } from '../hooks/usePageMeta'
import { release, site } from '../config'
import { EXTERNAL_LINK_PROPS } from '../utils/url'

const TOC = [
  { id: 'license', label: 'MIT 开源许可' },
  { id: 'third-party', label: '第三方声明' },
  { id: 'website-deps', label: '官网依赖' },
  { id: 'build', label: '本地构建' },
  { id: 'contribute', label: '参与贡献' },
]

const MIT_LICENSE = `MIT License

Copyright (c) 2026 EricBerglin and Lite Music contributors

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.`

const notices = [
  {
    name: 'Kazumi（完整版随包附带的独立关联应用）',
    license: 'GNU GPL-3.0',
    detail:
      '完整版 APK 原样附带 Predidit 与贡献者开发的官方原版 Kazumi 2.5.0（com.predidit.kazumi，versionCode 215002，arm64-v8a）。两个应用使用独立包名、签名证书、存储与更新机制，不共享凭证、Cookie 或 API Key。固定 APK SHA-256：786f9b6d67ce74e423ee8baf6a00991d735541874baf46ff223fe3995f63ea6f。轻量版不附带该安装包。',
    link: 'https://github.com/Predidit/Kazumi',
  },
  {
    name: 'Mozilla GeckoView',
    license: 'MPL-2.0',
    detail: '内置浏览器统一使用 GeckoView 150（geckoview-arm64-v8a），用于标签页渲染、隐私会话、内容拦截与阅读模式。',
    link: 'https://github.com/mozilla/geckoview',
  },
  {
    name: 'AndroidX / Jetpack Compose / Material 3 / Media3 / WorkManager',
    license: 'Apache-2.0',
    detail: '用于原生界面、媒体播放、后台任务与生命周期管理。',
    link: 'https://developer.android.com/jetpack',
  },
  {
    name: 'OkHttp / Kotlinx Serialization / Coil / ZXing / Jsoup',
    license: 'Apache-2.0 / MIT / BSD',
    detail: '用于网络请求、JSON 序列化、图片加载、二维码生成与网页解析；各组件的具体许可随依赖与源码分发。',
    link: 'https://github.com/square/okhttp',
  },
  {
    name: 'Plus Jakarta Sans ExtraBold',
    license: 'SIL Open Font License 1.1',
    detail: '用于应用与官网的品牌字标、数字与英文展示字体。字体文件与 OFL 许可证文本位于网站 public/fonts/。',
    link: 'https://github.com/tokotype/PlusJakartaSans',
  },
  {
    name: 'Agent Runtime 组件（开发中，尚未公开发布）',
    license: 'MIT / GPL-2.0+ / LGPL-3.0+ / Apache-2.0 等',
    detail: '规划中的独立 Runtime APK 包含 @deepseek-ai/dsh（MIT）、Node.js v24.22.3（MIT）、Ubuntu Base 24.04.5（多开源许可）、Termux PRoot 5.1.107.105（GPL-2.0+）、libtalloc 2.6.0（LGPL-3.0+）与 libandroid-shmem 0.7（Apache-2.0）。对应许可文本随 Runtime 资源保留；该安装包当前未在公开 Release 中提供。',
    link: 'https://github.com/EricBerglin/Lite-Music',
  },
]

export default function OpenSourcePage() {
  usePageMeta({
    title: '开源许可与第三方声明 - MikuMiku',
    description: 'MikuMiku 采用 MIT 开源许可。查看完整 MIT 许可证、Kazumi（GPL-3.0）与 GeckoView 等第三方组件声明、官网依赖与本地构建说明。',
    path: '/opensource',
  })

  return (
    <div className="legal-page oss-page">
      <header className="page-hero">
        <div className="page-hero__glow" aria-hidden="true" />
        <div className="container page-hero__inner">
          <div className="kicker">
            <span className="kicker__index">OPEN SOURCE</span>
            <span className="kicker__line" aria-hidden="true" />
            <span className="kicker__label">开源许可与第三方声明</span>
          </div>
          <h1>
            开放代码，<span className="text-accent">也尊重每一份许可</span>。
          </h1>
          <p>
            MikuMiku 原创代码采用 MIT 许可证；随包组件、第三方库、字体与关联应用分别遵循各自许可。这里列出完整的许可文本与来源。
          </p>
          <div className="page-hero__actions">
            <a className="btn btn-primary" href={site.repo.url} {...EXTERNAL_LINK_PROPS}>
              <Github size={16} aria-hidden="true" />
              查看 GitHub 仓库
              <ArrowUpRight size={14} aria-hidden="true" />
            </a>
            <a className="btn btn-outline" href={site.repo.licenseUrl} {...EXTERNAL_LINK_PROPS}>
              <Scale size={15} aria-hidden="true" />
              原始 LICENSE 文件
              <ExternalLink size={13} aria-hidden="true" />
            </a>
          </div>
          <div className="page-hero__meta">
            <span>
              <CheckCircle2 size={14} aria-hidden="true" />
              原创代码：MIT
            </span>
            <span>
              <Box size={14} aria-hidden="true" />
              Android 原生 · Kotlin / Compose / Media3
            </span>
            <span>
              <FileCode2 size={14} aria-hidden="true" />
              最新正式版：{release.versionName ? `v${release.versionName}` : '暂未发布'}
            </span>
          </div>
        </div>
      </header>

      <div className="container legal-layout">
        <aside className="legal-toc" aria-label="本页目录">
          <span>本页目录</span>
          <nav>
            {TOC.map((t) => (
              <a key={t.id} href={`#${t.id}`}>
                {t.label}
              </a>
            ))}
          </nav>
          <div className="legal-toc__note">
            <ShieldCheck size={14} aria-hidden="true" />
            <p>本页文本依据仓库 LICENSE、THIRD_PARTY_NOTICES.md 与依赖清单整理；如与上游许可原文有差异，以上游原文为准。</p>
          </div>
        </aside>

        <div className="legal-content">
          <section id="license" className="legal-section">
            <div className="legal-section__head">
              <span className="legal-section__icon">
                <Scale size={18} />
              </span>
              <h2>MIT 开源许可</h2>
            </div>
            <p>
              MikuMiku（仓库名 Lite-Music）的原创源代码采用 MIT 许可证。你可以自由使用、复制、修改、合并、发布、分发、再许可或销售软件的副本，但需在副本或重要部分中保留版权声明与许可声明。
            </p>
            <pre className="license-block" aria-label="MIT 许可证全文">
              <code>{MIT_LICENSE}</code>
            </pre>
            <p className="legal-small">
              许可证原文：
              <a href={site.repo.licenseUrl} {...EXTERNAL_LINK_PROPS} className="text-link">
                EricBerglin/Lite-Music · LICENSE
                <ExternalLink size={13} aria-hidden="true" />
              </a>
            </p>
          </section>

          <section id="third-party" className="legal-section">
            <div className="legal-section__head">
              <span className="legal-section__icon">
                <BookOpen size={18} />
              </span>
              <h2>第三方声明</h2>
            </div>
            <p>
              MIT 许可仅覆盖 MikuMiku 的原创代码，不覆盖第三方内容、服务、商标与随包组件。下列组件分别遵循其自身许可证，相关名称与商标归各自权利人所有。
            </p>
            <div className="notice-list">
              {notices.map((n) => (
                <article className="notice-item" key={n.name}>
                  <div className="notice-item__head">
                    <h3>{n.name}</h3>
                    <span className="pill pill--lav">{n.license}</span>
                  </div>
                  <p>{n.detail}</p>
                  <a href={n.link} {...EXTERNAL_LINK_PROPS} className="text-link">
                    查看上游项目
                    <ExternalLink size={13} aria-hidden="true" />
                  </a>
                </article>
              ))}
            </div>
            <div className="legal-callout">
              <ShieldCheck size={17} aria-hidden="true" />
              <p>
                <strong>内容与平台声明：</strong>
                仓库和安装包不存储、不分发、不提供任何受版权保护的音视频资源。在线内容由客户端运行时从各平台公开接口请求，部分功能需要账号授权。请遵守各平台用户协议、版权规定与当地法律法规，禁止利用本项目绕过付费会员限制、恶意高频爬取或未经授权商业使用第三方内容。
              </p>
            </div>
          </section>

          <section id="website-deps" className="legal-section">
            <div className="legal-section__head">
              <span className="legal-section__icon">
                <FileCode2 size={18} />
              </span>
              <h2>官网依赖</h2>
            </div>
            <p>本官网作为独立静态项目维护，不修改 Android 主项目源码。官网使用的开源依赖与素材如下：</p>
            <ul className="legal-list">
              <li>
                <strong>React / React DOM：</strong>MIT License，用于构建交互界面。
              </li>
              <li>
                <strong>React Router：</strong>MIT License，用于前端路由与页面导航。
              </li>
              <li>
                <strong>Vite：</strong>MIT License，用于开发服务器与生产构建。
              </li>
              <li>
                <strong>Lucide：</strong>ISC License，用于界面图标；小电视吉祥物与站娘相关图形为项目自绘或来自官方素材。
              </li>
              <li>
                <strong>Plus Jakarta Sans ExtraBold：</strong>SIL Open Font License 1.1，字体与许可证文本位于 <code>public/fonts/</code>。
              </li>
              <li>
                <strong>站娘与开屏插画：</strong>来自 MikuMiku Android 项目的官方开屏资源，经裁切与 WebP 压缩后用于官网展示；冬季雪景插画为官方开屏图之一。
              </li>
            </ul>
          </section>

          <section id="build" className="legal-section">
            <div className="legal-section__head">
              <span className="legal-section__icon">
                <Terminal size={18} />
              </span>
              <h2>本地构建</h2>
            </div>
            <p>
              Android 项目使用 JDK 21、Android SDK Platform 36、Build Tools 36.0.0 与仓库内的 Gradle Wrapper 9.1.0。最低 API 26，编译与目标 API 36；正式版包名为 <code>com.bilipure.music</code>。
            </p>
            <div className="build-table-wrap">
              <table className="help-table">
                <thead>
                  <tr>
                    <th scope="col">用途</th>
                    <th scope="col">命令（Windows PowerShell）</th>
                    <th scope="col">输出目录</th>
                  </tr>
                </thead>
                <tbody>
                  <tr>
                    <td>
                      <strong>调试</strong>
                    </td>
                    <td>
                      <code>.\gradlew.bat assembleDebug --no-daemon</code>
                    </td>
                    <td>
                      <code>app/build/outputs/apk/debug/</code>
                    </td>
                  </tr>
                  <tr>
                    <td>
                      <strong>本地精简版</strong>
                    </td>
                    <td>
                      <code>.\gradlew.bat assembleOptimized --no-daemon</code>
                    </td>
                    <td>
                      <code>app/build/outputs/apk/optimized/</code>
                    </td>
                  </tr>
                  <tr>
                    <td>
                      <strong>正式版</strong>
                    </td>
                    <td>
                      <code>.\gradlew.bat assembleRelease --no-daemon</code>
                    </td>
                    <td>
                      <code>app/build/outputs/apk/release/</code>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
            <p className="legal-small">
              正式发布需要通过 GitHub Actions 配置签名 Secrets（KEYSTORE_BASE64、KEYSTORE_PASSWORD、KEY_ALIAS、KEY_PASSWORD），并推送 <code>v&lt;versionName&gt;</code> 标签或手动运行 Android release 工作流。签名私钥与口令不应出现在源码、官网或公开日志中。详见{" "}
              <a href={site.repo.readmeUrl} {...EXTERNAL_LINK_PROPS} className="text-link">
                README
                <ExternalLink size={13} aria-hidden="true" />
              </a>
              。
            </p>
          </section>

          <section id="contribute" className="legal-section">
            <div className="legal-section__head">
              <span className="legal-section__icon">
                <HeartHandshake size={18} />
              </span>
              <h2>参与贡献</h2>
            </div>
            <p>
              欢迎提交问题、改进文档、修复缺陷或发起 Pull Request。参与前请先阅读 README 与许可证，确认新增依赖的许可证与项目兼容，并避免在 Issue、截图或提交中暴露 Cookie、API Key、签名文件与个人信息。
            </p>
            <div className="contribute-actions">
              <a className="btn btn-primary" href={site.repo.newIssueUrl} {...EXTERNAL_LINK_PROPS}>
                <Github size={16} aria-hidden="true" />
                提交 Issue
                <ArrowUpRight size={14} aria-hidden="true" />
              </a>
              <a className="btn btn-outline" href={site.repo.url} {...EXTERNAL_LINK_PROPS}>
                查看源代码
                <ExternalLink size={13} aria-hidden="true" />
              </a>
              <Link to="/privacy" className="btn btn-outline">
                隐私与安全说明
              </Link>
            </div>
          </section>
        </div>
      </div>
    </div>
  )
}
