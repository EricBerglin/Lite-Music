import { Link } from 'react-router-dom'
import {
  ArrowUpRight,
  Bot,
  Code2,
  ExternalLink,
  FileCheck2,
  GitFork,
  Github,
  KeyRound,
  Scale,
  ShieldCheck,
  Star,
} from 'lucide-react'
import { Reveal } from '../components/Reveal'
import { SectionHeading } from '../components/SectionHeading'
import { hasValidRelease, release, site } from '../config'
import { useGithubStats } from '../hooks/useGithubStats'
import { EXTERNAL_LINK_PROPS } from '../utils/url'
import { formatDate } from '../utils/format'

const transparency = [
  {
    icon: Code2,
    title: '代码开放，许可清楚',
    text: '原创代码采用 MIT 许可证，使用 Kotlin、Jetpack Compose、Material 3、Media3、SQLite、OkHttp 与 Mozilla GeckoView 构建。',
  },
  {
    icon: ShieldCheck,
    title: '数据默认留在设备上',
    text: '播放历史、自建歌单、离线缓存、B 站登录 Cookie 与 AI API Key 保存在本机应用私有目录，不经过 MikuMiku 的中转服务器。',
  },
  {
    icon: KeyRound,
    title: 'AI 由你选择与配置',
    text: '只有在你主动使用 AI 功能时，相关歌名、歌词或偏好信息才会直接发送给你配置的服务商；密钥只保存在本机，费用与隐私规则由服务商决定。',
  },
  {
    icon: Scale,
    title: '第三方平台与商标',
    text: 'MikuMiku 是独立开发的第三方应用，与哔哩哔哩、网易云音乐、QQ 音乐、酷狗音乐、Twitch、Kazumi 等不存在未经证实的官方合作或背书关系。',
  },
  {
    icon: Bot,
    title: '可选扩展，独立边界',
    text: 'Kazumi 是 Predidit 的独立开源项目（GPL-3.0），完整版仅原样附带官方 APK；Agent Runtime 仍在开发中，尚未公开发布。',
  },
  {
    icon: FileCheck2,
    title: '下载与更新可验证',
    text: '安装包通过 GitHub Releases 的 HTTPS 地址分发，并提供 SHA-256 校验值；应用内更新还会校验清单签名与签名证书。第三方托管限流由对应平台管理。',
  },
]

export function OpenSourceSection() {
  const stats = useGithubStats()

  return (
    <section id="opensource" className="section oss-section">
      <div className="container">
        <SectionHeading
          index="11"
          kicker="开源与隐私"
          title={
            <>
              保持开放，也<span className="text-accent">保持透明</span>。
            </>
          }
          description="开源不只是把代码放到 GitHub，也包括把数据去向、功能边界与合作关系说清楚。"
        />

        <div className="oss-layout">
          <Reveal variant="left" className="oss-repo-wrap">
            <div className="oss-repo">
              <div className="oss-repo__top">
                <div className="oss-repo__name">
                  <Github size={20} aria-hidden="true" />
                  <span>
                    <strong>{site.repo.owner}</strong>
                    <i>/</i>
                    <strong>{site.repo.name}</strong>
                  </span>
                </div>
                <span className="oss-repo__public">Public</span>
              </div>

              <p className="oss-repo__desc">
                以音乐为核心的 Android 原生开源应用：音乐推荐、三套播放器、小电视视频、直播、图文阅读、小说与电子书、GeckoView 浏览器、常恒与 AI Agent 预览。
              </p>

              <div className="oss-repo__topics" aria-label="项目主题">
                {['android', 'kotlin', 'jetpack-compose', 'media3', 'geckoview', 'mit-license'].map((t) => (
                  <span key={t}>{t}</span>
                ))}
              </div>

              <div className="oss-repo__meta">
                <span>
                  <i className="oss-lang-dot" aria-hidden="true" />
                  Kotlin
                </span>
                <a href={site.repo.licenseUrl} {...EXTERNAL_LINK_PROPS}>
                  <Scale size={14} aria-hidden="true" />
                  MIT License
                </a>
                {hasValidRelease && (
                  <span>
                    <FileCheck2 size={14} aria-hidden="true" />
                    最新正式版 v{release.versionName}
                  </span>
                )}
                {release.publishedAt && (
                  <span>
                    <ArrowUpRight size={14} aria-hidden="true" />
                    更新于 {formatDate(release.publishedAt)}
                  </span>
                )}
              </div>

              {stats && (
                <div className="oss-repo__stats" aria-label="GitHub 实时仓库统计">
                  <span className="oss-repo__live">
                    <span className="status-dot" aria-hidden="true" />
                    GitHub 实时数据
                  </span>
                  <span>
                    <Star size={14} aria-hidden="true" />
                    {stats.stars} Stars
                  </span>
                  <span>
                    <GitFork size={14} aria-hidden="true" />
                    {stats.forks} Forks
                  </span>
                  <span>
                    <ExternalLink size={14} aria-hidden="true" />
                    {stats.openIssues} Open Issues
                  </span>
                </div>
              )}

              <div className="oss-repo__actions">
                <a className="btn btn-primary" href={site.repo.url} {...EXTERNAL_LINK_PROPS}>
                  <Github size={17} aria-hidden="true" />
                  查看源代码
                </a>
                <a className="btn btn-outline" href={site.repo.issuesUrl} {...EXTERNAL_LINK_PROPS}>
                  提交问题
                  <ExternalLink size={14} aria-hidden="true" />
                </a>
                <a className="btn btn-outline" href={site.repo.readmeUrl} {...EXTERNAL_LINK_PROPS}>
                  参与贡献
                  <ExternalLink size={14} aria-hidden="true" />
                </a>
              </div>

              <div className="oss-repo__links">
                <Link to="/opensource#license">查看开源许可（MIT）</Link>
                <Link to="/opensource#third-party">查看第三方声明</Link>
                <Link to="/privacy">隐私与安全说明</Link>
              </div>
            </div>

            <div className="oss-repo__foot">
              <ShieldCheck size={15} aria-hidden="true" />
              <p>
                本站为纯静态官网，不设置账号、数据库、评论或文件上传；不使用第三方追踪脚本，也不在前端写入任何私密凭证。GitHub 仓库统计仅在真实接口返回成功时显示，否则自动隐藏。
              </p>
            </div>
          </Reveal>

          <div className="oss-ledger">
            {transparency.map((item, i) => {
              const Icon = item.icon
              return (
                <Reveal key={item.title} className="oss-item" variant="right" delay={i * 45}>
                  <span className="oss-item__no">{String(i + 1).padStart(2, '0')}</span>
                  <span className="oss-item__icon" aria-hidden="true">
                    <Icon size={17} />
                  </span>
                  <div>
                    <h3>{item.title}</h3>
                    <p>{item.text}</p>
                  </div>
                </Reveal>
              )
            })}
          </div>
        </div>
      </div>
    </section>
  )
}
