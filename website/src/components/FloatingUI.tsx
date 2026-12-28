import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowDownToLine, ArrowUp } from 'lucide-react'
import { release, hasValidRelease } from '../config'
import { useDownload } from '../services/download/DownloadContext'
import { formatBytes } from '../utils/format'
import { scrollToTop } from '../utils/scroll'
import { EXTERNAL_LINK_PROPS } from '../utils/url'

/** 移动端底部轻量悬浮下载条：超过首屏出现，进入正式下载区自动隐藏。 */
export function MobileDownloadBar() {
  const { activeTarget, notifyDownloadTriggered } = useDownload()
  const [pastHero, setPastHero] = useState(false)
  const [downloadInView, setDownloadInView] = useState(false)

  useEffect(() => {
    const onScroll = () => setPastHero(window.scrollY > window.innerHeight * 0.82)
    onScroll()
    window.addEventListener('scroll', onScroll, { passive: true })
    return () => window.removeEventListener('scroll', onScroll)
  }, [])

  useEffect(() => {
    const target = document.getElementById('download')
    if (!target || typeof IntersectionObserver === 'undefined') return
    const observer = new IntersectionObserver(
      (entries) => setDownloadInView(Boolean(entries[0]?.isIntersecting)),
      { rootMargin: '0px 0px -12% 0px', threshold: 0.04 },
    )
    observer.observe(target)
    return () => observer.disconnect()
  }, [])

  if (!hasValidRelease || !activeTarget) return null
  const visible = pastHero && !downloadInView
  const href = activeTarget.line.url
  const size = activeTarget.edition.apkSize

  return (
    <div className={`mobile-download-bar ${visible ? 'is-visible' : ''}`.trim()} aria-hidden={!visible}>
      <Link to="/#download" className="mobile-download-bar__info" tabIndex={visible ? 0 : -1}>
        <img src="/icons/app-icon.png" width={38} height={38} alt="" />
        <span>
          <strong>MikuMiku v{release.versionName}</strong>
          <small>
            {activeTarget.edition.label} · {formatBytes(size)} · {activeTarget.line.shortName}
          </small>
        </span>
      </Link>
      <a
        className="btn btn-primary btn-sm"
        href={href}
        onClick={notifyDownloadTriggered}
        tabIndex={visible ? 0 : -1}
        {...EXTERNAL_LINK_PROPS}
      >
        <ArrowDownToLine size={15} aria-hidden="true" />
        下载
      </a>
    </div>
  )
}

export function BackToTop() {
  const [visible, setVisible] = useState(false)

  useEffect(() => {
    const onScroll = () => setVisible(window.scrollY > 760)
    onScroll()
    window.addEventListener('scroll', onScroll, { passive: true })
    return () => window.removeEventListener('scroll', onScroll)
  }, [])

  return (
    <button
      type="button"
      className={`back-to-top ${visible ? 'is-visible' : ''}`.trim()}
      onClick={scrollToTop}
      aria-label="回到页面顶部"
      title="回到顶部"
      tabIndex={visible ? 0 : -1}
    >
      <ArrowUp size={18} aria-hidden="true" />
    </button>
  )
}
