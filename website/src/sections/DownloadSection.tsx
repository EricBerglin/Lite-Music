import { useEffect, useMemo, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  AlertCircle,
  ArrowDownToLine,
  ArrowUpRight,
  Check,
  Copy,
  ExternalLink,
  FileCheck2,
  History,
  QrCode,
  Route,
  ShieldCheck,
  Smartphone,
} from 'lucide-react'
import { Reveal } from '../components/Reveal'
import { DownloadLineSelector } from '../components/DownloadLineSelector'
import { hasValidRelease, release, site } from '../config'
import { useDownload } from '../services/download/DownloadContext'
import { formatBytes, formatDate, formatDateCN } from '../utils/format'
import { EXTERNAL_LINK_PROPS, isSafeReleasePageUrl } from '../utils/url'

async function copyText(text: string): Promise<boolean> {
  try {
    if (navigator.clipboard && window.isSecureContext) {
      await navigator.clipboard.writeText(text)
      return true
    }
  } catch {
    // fall through to legacy fallback
  }
  try {
    const ta = document.createElement('textarea')
    ta.value = text
    ta.setAttribute('readonly', '')
    ta.style.position = 'fixed'
    ta.style.left = '-9999px'
    document.body.appendChild(ta)
    ta.select()
    const ok = document.execCommand('copy')
    document.body.removeChild(ta)
    return ok
  } catch {
    return false
  }
}

const SPLASH_ARTWORKS = [
  {
    id: 'snowboard',
    label: '雪山单板',
    src: '/mascot/miku-winter.webp',
    caption: 'Lite Music 2026 · 雪山日落单板开屏',
    alt: 'MikuMiku 2026 雪山日落单板开屏插画：银白长发站娘脚踏音符雪板、手持长笛在夕阳雪坡滑行',
  },
  {
    id: 'chibi',
    label: '纯白 Q 版',
    src: '/mascot/miku-chibi.webp',
    caption: 'Lite Music 2026 · 纯白 Q 版站娘开屏',
    alt: 'MikuMiku 2026 纯白 Q 版站娘插画：银发冰蓝羽翼发饰、手持长笛与漂浮音符',
  },
  {
    id: 'christmas',
    label: '圣诞礼盒',
    src: '/mascot/miku-christmas.webp',
    caption: 'MikuMiku · 圣诞礼盒限定开屏',
    alt: 'MikuMiku 圣诞礼盒限定插画：银白长发 Q 版站娘坐在圣诞礼盒中，背景是圣诞树与雪花',
  },
] as const

export function DownloadSection() {
  const {
    editions,
    activeEdition,
    activeTarget,
    setEditionId,
    triggerLazyProbe,
    notifyDownloadTriggered,
  } = useDownload()

  const sectionRef = useRef<HTMLElement>(null)
  const [artIdx, setArtIdx] = useState(0)
  const [openLinePanelSeq, setOpenLinePanelSeq] = useState(0)
  const currentArt = SPLASH_ARTWORKS[artIdx] ?? SPLASH_ARTWORKS[0]
  const [copied, setCopied] = useState<'idle' | 'ok' | 'fail'>('idle')
  const timerRef = useRef<number | null>(null)

  useEffect(() => {
    return () => {
      if (timerRef.current) window.clearTimeout(timerRef.current)
    }
  }, [])

  // On-demand lazy probing when user scrolls into the download area (zero heavy requests at initial load)
  useEffect(() => {
    const el = sectionRef.current
    if (!el || typeof IntersectionObserver === 'undefined') return
    const io = new IntersectionObserver(
      (entries) => {
        if (entries[0]?.isIntersecting) {
          triggerLazyProbe()
        }
      },
      { rootMargin: '120px 0px', threshold: 0.05 },
    )
    io.observe(el)
    return () => io.disconnect()
  }, [triggerLazyProbe])

  const safeHistory = useMemo(
    () => release.history.filter((h) => isSafeReleasePageUrl(h.releaseUrl)),
    [],
  )

  async function handleCopy() {
    if (!activeEdition) return
    const ok = await copyText(activeEdition.sha256)
    setCopied(ok ? 'ok' : 'fail')
    if (timerRef.current) window.clearTimeout(timerRef.current)
    timerRef.current = window.setTimeout(() => setCopied('idle'), 2200)
  }

  const metaItems = activeEdition
    ? [
        { label: '最新版本', value: `v${release.versionName}`, sub: `versionCode ${release.versionCode || '—'}` },
        { label: '更新日期', value: formatDate(release.publishedAt), sub: formatDateCN(release.publishedAt) },
        { label: '安装包大小', value: formatBytes(activeEdition.apkSize), sub: activeEdition.label },
        { label: 'Android 最低版本', value: `${site.app.minAndroid} 及以上`, sub: `API ${release.minSdk}` },
        { label: '支持的 CPU 架构', value: release.supportedAbis.join(' / '), sub: '64 位 ARM' },
        { label: '应用包名', value: release.packageName || site.app.packageName, sub: '与历史正式版签名一致' },
      ]
    : []

  return (
    <section id="download" className="section dl-section" ref={sectionRef}>
      <div className="dl-section__bg" aria-hidden="true">
        <span className="dl-section__glow dl-section__glow--a" />
        <span className="dl-section__glow dl-section__glow--b" />
      </div>

      <div className="container">
        <div className="dl-head">
          <div className="kicker">
            <span className="kicker__index">12</span>
            <span className="kicker__line" aria-hidden="true" />
            <span className="kicker__label">正式软件下载</span>
          </div>
          <h2>
            准备好，遇见 <span className="text-accent">MikuMiku</span> 了吗？
          </h2>
          <p>免费、开源，面向 Android 8.0 及以上设备。下载前请核对版本、架构与校验值。</p>
        </div>

        <div className="dl-layout">
          <Reveal variant="left" className="dl-art">
            <figure className="dl-art__frame">
              <img
                key={currentArt.id}
                src={currentArt.src}
                alt={currentArt.alt}
                width={576}
                height={1024}
                loading="lazy"
                decoding="async"
              />
              <figcaption>{currentArt.caption}</figcaption>
            </figure>
            <div className="dl-art__switcher" role="tablist" aria-label="切换官方站娘开屏插画">
              {SPLASH_ARTWORKS.map((art, idx) => (
                <button
                  key={art.id}
                  type="button"
                  role="tab"
                  aria-selected={artIdx === idx}
                  className={`dl-art__tab ${artIdx === idx ? 'is-active' : ''}`.trim()}
                  onClick={() => setArtIdx(idx)}
                >
                  {art.label}
                </button>
              ))}
            </div>
            <span className="dl-art__sticker" aria-hidden="true">
              <ShieldCheck size={14} />
              GitHub Releases 官方分发
            </span>
          </Reveal>

          <Reveal variant="right" delay={80} className="dl-panel">
            {!hasValidRelease || !activeEdition || !activeTarget ? (
              <div className="dl-unpublished" role="status">
                <AlertCircle size={22} aria-hidden="true" />
                <h3>暂未发布</h3>
                <p>当前发布配置不完整或尚未同步正式版本，因此下载入口已停用。我们不会使用占位链接或测试包冒充正式安装包。</p>
                <a className="btn btn-outline" href={site.repo.releasesUrl} {...EXTERNAL_LINK_PROPS}>
                  前往 GitHub Releases 查看
                  <ExternalLink size={14} aria-hidden="true" />
                </a>
              </div>
            ) : (
              <>
                <div className="dl-panel__top">
                  <div className="dl-app">
                    <img className="dl-app__icon" src="/icons/app-icon.png" width={64} height={64} alt="MikuMiku 应用图标：浅蓝色小电视" />
                    <div className="dl-app__text">
                      <div className="dl-app__name">
                        <h3>MikuMiku</h3>
                        <span className="pill pill--ok">
                          <span className="status-dot" aria-hidden="true" />
                          v{release.versionName} 正式版
                        </span>
                      </div>
                      <p>听见喜欢，发现更多。开源 Android 数字娱乐与生活应用。</p>
                    </div>
                  </div>
                  <div className="dl-editions" role="group" aria-label="选择安装包版本">
                    {editions.map((e) => (
                      <button
                        key={e.id}
                        type="button"
                        className={activeEdition.id === e.id ? 'is-active' : ''}
                        onClick={() => {
                          setEditionId(e.id)
                          setCopied('idle')
                        }}
                        aria-pressed={activeEdition.id === e.id}
                      >
                        <strong>{e.label}</strong>
                        <small>{formatBytes(e.apkSize)}</small>
                      </button>
                    ))}
                  </div>
                </div>

                <p className="dl-edition-note">{activeEdition.note}</p>

                <div className="dl-panel__body">
                  <div className="dl-panel__main">
                    <a
                      className="btn btn-primary btn-lg dl-main-btn"
                      href={activeTarget.line.url}
                      onClick={notifyDownloadTriggered}
                      {...EXTERNAL_LINK_PROPS}
                      aria-label={`免费下载 MikuMiku ${activeEdition.label} v${release.versionName}，${formatBytes(activeEdition.apkSize)}，当前线路：${activeTarget.line.name}`}
                    >
                      <ArrowDownToLine size={19} aria-hidden="true" />
                      免费下载 Android 版 · {formatBytes(activeEdition.apkSize)}
                    </a>

                    <DownloadLineSelector externalOpenRequest={openLinePanelSeq} />

                    <div className="dl-secondary">
                      {isSafeReleasePageUrl(release.releaseUrl) && (
                        <a className="btn btn-outline" href={release.releaseUrl} {...EXTERNAL_LINK_PROPS}>
                          GitHub Releases
                          <ExternalLink size={14} aria-hidden="true" />
                        </a>
                      )}
                      <Link className="btn btn-outline" to="/changelog">
                        <History size={15} aria-hidden="true" />
                        查看更新日志
                      </Link>
                      <button
                        type="button"
                        className="btn btn-outline"
                        onClick={() => setOpenLinePanelSeq((n) => n + 1)}
                      >
                        <Route size={15} aria-hidden="true" />
                        切换下载线路
                      </button>
                    </div>

                    <dl className="dl-meta">
                      {metaItems.map((item) => (
                        <div key={item.label}>
                          <dt>{item.label}</dt>
                          <dd>{item.value}</dd>
                          <small>{item.sub}</small>
                        </div>
                      ))}
                    </dl>

                    <div className="dl-hash">
                      <div className="dl-hash__head">
                        <span>
                          <FileCheck2 size={15} aria-hidden="true" />
                          SHA-256 文件校验值（{activeEdition.label}）
                        </span>
                        <button type="button" className={`dl-copy ${copied === 'ok' ? 'is-copied' : ''}`.trim()} onClick={handleCopy}>
                          {copied === 'ok' ? <Check size={14} aria-hidden="true" /> : <Copy size={14} aria-hidden="true" />}
                          {copied === 'ok' ? '已复制' : copied === 'fail' ? '复制失败，请手动选择' : '复制校验值'}
                        </button>
                      </div>
                      <code>{activeEdition.sha256}</code>
                      <p className="dl-hash__file">
                        文件名：{activeEdition.apkName} · {formatBytes(activeEdition.apkSize)} · 校验值来源：GitHub 官方 Release
                      </p>
                      <span className="sr-only" role="status" aria-live="polite">
                        {copied === 'ok' ? 'SHA-256 校验值已复制到剪贴板' : copied === 'fail' ? '复制失败，请手动选择校验值' : ''}
                      </span>
                    </div>
                  </div>

                  <div className="dl-side">
                    <a
                      className="dl-qr"
                      href={isSafeReleasePageUrl(release.releaseUrl) ? release.releaseUrl : site.repo.latestReleaseUrl}
                      {...EXTERNAL_LINK_PROPS}
                      aria-label={`扫码前往 GitHub Releases 页面下载 ${activeEdition.label}`}
                    >
                      <span className="dl-qr__title">
                        <QrCode size={14} aria-hidden="true" />
                        扫码下载
                      </span>
                      <img src="/images/download-qr.svg" width={140} height={140} alt="指向 MikuMiku GitHub Releases 最新版页面的二维码" loading="lazy" />
                      <small>
                        指向 GitHub Releases 最新版（当前已选：{activeEdition.label}）
                      </small>
                    </a>
                    <div className="dl-side__note">
                      <Smartphone size={14} aria-hidden="true" />
                      <span>在手机浏览器中打开本页，可直接选用加速线路下载；桌面端可扫码前往官方 Releases。</span>
                    </div>
                  </div>
                </div>

                <div className="dl-links-row">
                  <a href={site.repo.latestReleaseUrl} {...EXTERNAL_LINK_PROPS}>
                    Releases 最新版
                    <ExternalLink size={13} aria-hidden="true" />
                  </a>
                  <a href={site.repo.releasesUrl} {...EXTERNAL_LINK_PROPS}>
                    全部 Releases
                    <ExternalLink size={13} aria-hidden="true" />
                  </a>
                  <Link to="/help#install">
                    安装与更新帮助
                    <ArrowUpRight size={13} aria-hidden="true" />
                  </Link>
                </div>

                {safeHistory.length > 0 && (
                  <details className="dl-history">
                    <summary>
                      <History size={15} aria-hidden="true" />
                      历史版本（{safeHistory.length}）
                      <span>展开查看各版本 GitHub Release</span>
                    </summary>
                    <ul>
                      {safeHistory.map((h) => (
                        <li key={h.tagName}>
                          <a href={h.releaseUrl} {...EXTERNAL_LINK_PROPS}>
                            <strong>{h.tagName}</strong>
                            <span>{formatDate(h.publishedAt)}</span>
                            <em>{h.name}</em>
                            <ArrowUpRight size={13} aria-hidden="true" />
                          </a>
                        </li>
                      ))}
                    </ul>
                    <p>历史版本仅在对应 GitHub Release 页面提供；旧版本可能不再接收功能更新或问题修复。</p>
                  </details>
                )}
              </>
            )}
          </Reveal>
        </div>

        <p className="dl-footnote">
          <ShieldCheck size={14} aria-hidden="true" />
          下载安全：GitHub Releases 始终是版本信息与 SHA-256 校验值的唯一可信来源；第三方加速镜像由独立公共服务提供，发布同步时已对镜像文件做完整 SHA-256 核对（但浏览器直接下载时不会自动复验），如镜像波动可随时切回 GitHub 官方源，并建议安装前核对上方 SHA-256。
        </p>
      </div>
    </section>
  )
}
