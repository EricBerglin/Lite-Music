import { Link } from 'react-router-dom'
import { ArrowUpRight, Github, Heart, ShieldCheck } from 'lucide-react'
import { site, release, hasValidRelease } from '../config'
import { EXTERNAL_LINK_PROPS } from '../utils/url'
import { TvMascot } from './TvMascot'

const productLinks = [
  { label: '音乐与推荐', to: '/#music' },
  { label: '沉浸式播放器', to: '/#showcase' },
  { label: '小电视与直播', to: '/#video' },
  { label: '图文与资讯', to: '/#feed' },
  { label: '小说与电子书', to: '/#reading' },
  { label: '内置浏览器', to: '/#browser' },
  { label: '常恒', to: '/#changheng' },
  { label: 'AI Agent 预览', to: '/#ai' },
]

const resourceLinks = [
  { label: '更新日志', to: '/changelog' },
  { label: '使用帮助', to: '/help' },
  { label: '隐私与安全', to: '/privacy' },
  { label: '开源许可', to: '/opensource#license' },
  { label: '第三方声明', to: '/opensource#third-party' },
]

export function Footer() {
  const year = new Date().getFullYear()
  return (
    <footer className="site-footer">
      <div className="container site-footer__inner">
        <div className="site-footer__brand">
          <div className="site-footer__brandline">
            <img src="/icons/app-icon.png" width={44} height={44} alt="" className="site-footer__icon" loading="lazy" />
            <div>
              <p className="site-footer__name">MikuMiku</p>
              <p className="site-footer__tagline">听见喜欢，发现更多。</p>
            </div>
          </div>
          <p className="site-footer__desc">
            一款以音乐为核心的开源 Android 应用。把视频、直播、阅读、浏览器与专注工具放在一起，也把选择权留给你。
          </p>
          <div className="site-footer__badge">
            <ShieldCheck size={15} aria-hidden="true" />
            <span>MIT 开源 · 本地优先 · 无追踪脚本</span>
          </div>
          <div className="site-footer__mascot" aria-hidden="true">
            <TvMascot size={72} expression="happy" />
          </div>
        </div>

        <div className="site-footer__col">
          <h3>产品功能</h3>
          <ul>
            {productLinks.map((l) => (
              <li key={l.to}>
                <Link to={l.to}>{l.label}</Link>
              </li>
            ))}
          </ul>
        </div>

        <div className="site-footer__col">
          <h3>资源与帮助</h3>
          <ul>
            {resourceLinks.map((l) => (
              <li key={l.to}>
                <Link to={l.to}>{l.label}</Link>
              </li>
            ))}
            <li>
              <a href={site.repo.issuesUrl} {...EXTERNAL_LINK_PROPS}>
                问题反馈
                <ArrowUpRight size={13} aria-hidden="true" />
              </a>
            </li>
          </ul>
        </div>

        <div className="site-footer__col">
          <h3>下载与项目</h3>
          <ul>
            <li>
              <Link to="/#download">下载 Android 版</Link>
            </li>
            <li>
              <a href={site.repo.releasesUrl} {...EXTERNAL_LINK_PROPS}>
                GitHub Releases
                <ArrowUpRight size={13} aria-hidden="true" />
              </a>
            </li>
            <li>
              <a href={site.repo.url} {...EXTERNAL_LINK_PROPS}>
                <Github size={14} aria-hidden="true" />
                源代码仓库
              </a>
            </li>
            <li>
              <a href={site.thirdParty.kazumiRepo} {...EXTERNAL_LINK_PROPS}>
                Kazumi 项目
                <ArrowUpRight size={13} aria-hidden="true" />
              </a>
            </li>
          </ul>
          {hasValidRelease && (
            <div className="site-footer__release">
              <span className="status-dot" aria-hidden="true" />
              当前正式版 v{release.versionName}
            </div>
          )}
        </div>
      </div>

      <div className="container site-footer__bottom">
        <p>
          © {year} MikuMiku · 原创代码采用 MIT 许可证 · 独立开发的第三方应用，与相关内容平台不存在未经证实的官方合作关系。
        </p>
        <p className="site-footer__made">
          <Heart size={13} aria-hidden="true" />
          为喜欢音乐、也认真生活的人而做
        </p>
      </div>
    </footer>
  )
}
