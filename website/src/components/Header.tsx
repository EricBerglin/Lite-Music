import { useEffect, useRef, useState, type CSSProperties, type MouseEvent } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { flushSync } from 'react-dom'
import { ArrowDownToLine, Flower2, Github, Menu, Moon, Music2, Sun, VolumeX, X } from 'lucide-react'
import { BrandMark } from './BrandMark'
import { useSiteTheme } from '../hooks/useSiteTheme'
import { useSakuraEffect } from '../hooks/useSakuraEffect'
import { useSiteBgm } from '../hooks/useSiteBgm'
import { runCircularReveal } from '../utils/theme'
import { scrollToId } from '../utils/scroll'
import { site } from '../config'
import { EXTERNAL_LINK_PROPS } from '../utils/url'

interface NavItem {
  key: string
  label: string
  to: string
  section?: string
}

const NAV_ITEMS: NavItem[] = [
  { key: 'home', label: '首页', to: '/', section: 'home' },
  { key: 'features', label: '功能探索', to: '/#features', section: 'features' },
  { key: 'showcase', label: '界面展示', to: '/#showcase', section: 'showcase' },
  { key: 'changelog', label: '更新日志', to: '/changelog' },
  { key: 'help', label: '使用帮助', to: '/help' },
  { key: 'opensource', label: '开源项目', to: '/opensource' },
]

const HOME_SECTIONS: { id: string; group: string | null }[] = [
  { id: 'home', group: 'home' },
  { id: 'features', group: 'features' },
  { id: 'music', group: 'features' },
  { id: 'showcase', group: 'showcase' },
  { id: 'video', group: 'features' },
  { id: 'feed', group: 'features' },
  { id: 'reading', group: 'features' },
  { id: 'browser', group: 'features' },
  { id: 'changheng', group: 'features' },
  { id: 'ai', group: 'features' },
  { id: 'themes', group: 'showcase' },
  { id: 'opensource', group: null },
  { id: 'download', group: null },
  { id: 'faq', group: null },
]

const ROUTE_KEYS: Record<string, string> = {
  '/changelog': 'changelog',
  '/help': 'help',
  '/opensource': 'opensource',
}

export function Header() {
  const location = useLocation()
  const { theme, setTheme } = useSiteTheme()
  const { enabled: sakuraEnabled, toggle: toggleSakura } = useSakuraEffect()
  const { playing: bgmPlaying, title: bgmTitle, toggle: toggleBgm } = useSiteBgm()
  const [scrolled, setScrolled] = useState(false)
  const [menuOpen, setMenuOpen] = useState(false)
  const [activeKey, setActiveKey] = useState('home')
  const rafRef = useRef<number | null>(null)

  // 关闭移动端菜单：路由变化或按 Esc
  useEffect(() => {
    setMenuOpen(false)
  }, [location.pathname, location.hash])

  useEffect(() => {
    if (!menuOpen) return
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setMenuOpen(false)
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [menuOpen])

  useEffect(() => {
    const updateScroll = () => {
      setScrolled(window.scrollY > 14)
    }
    updateScroll()
    window.addEventListener('scroll', updateScroll, { passive: true })
    return () => window.removeEventListener('scroll', updateScroll)
  }, [])

  useEffect(() => {
    if (location.pathname !== '/') {
      setActiveKey(ROUTE_KEYS[location.pathname] ?? '')
      return
    }
    const compute = () => {
      rafRef.current = null
      const probe = window.scrollY + window.innerHeight * 0.34
      const nodes = HOME_SECTIONS.map((s) => ({ ...s, el: document.getElementById(s.id) })).filter(
        (s): s is { id: string; group: string | null; el: HTMLElement } => Boolean(s.el),
      )
      let current: string | null = 'home'
      for (const node of nodes) {
        const top = node.el.getBoundingClientRect().top + window.scrollY
        if (top <= probe) current = node.group
      }
      setActiveKey(current ?? '')
    }
    const onScroll = () => {
      if (rafRef.current === null) rafRef.current = requestAnimationFrame(compute)
    }
    compute()
    window.addEventListener('scroll', onScroll, { passive: true })
    window.addEventListener('resize', onScroll)
    return () => {
      window.removeEventListener('scroll', onScroll)
      window.removeEventListener('resize', onScroll)
      if (rafRef.current !== null) cancelAnimationFrame(rafRef.current)
    }
  }, [location.pathname])

  function handleNavClick(e: MouseEvent<HTMLAnchorElement>, item: NavItem) {
    setMenuOpen(false)
    if (location.pathname === '/' && item.section) {
      e.preventDefault()
      const id = item.section
      if (id === 'home') {
        window.scrollTo({ top: 0, behavior: 'smooth' })
        window.history.replaceState(null, '', '/')
      } else {
        scrollToId(id)
        window.history.replaceState(null, '', `/#${id}`)
      }
      setActiveKey(item.key)
    }
  }

  function handleDownloadClick(e: MouseEvent<HTMLAnchorElement>) {
    setMenuOpen(false)
    if (location.pathname === '/') {
      e.preventDefault()
      scrollToId('download')
      window.history.replaceState(null, '', '/#download')
    }
  }

  function toggleTheme(e: MouseEvent<HTMLButtonElement>) {
    const next = theme === 'dark' ? 'light' : 'dark'
    const rect = e.currentTarget.getBoundingClientRect()
    runCircularReveal(rect.left + rect.width / 2, rect.top + rect.height / 2, () => {
      flushSync(() => setTheme(next))
    })
  }

  return (
    <header className={`site-header ${scrolled ? 'is-scrolled' : ''} ${menuOpen ? 'is-menu-open' : ''}`.trim()}>
      <div className="site-header__inner">
        <BrandMark onClick={() => setMenuOpen(false)} />

        <nav className="desktop-nav" aria-label="主导航">
          {NAV_ITEMS.map((item) => {
            const active = activeKey === item.key
            return (
              <Link
                key={item.key}
                to={item.to}
                className={`nav-link ${active ? 'is-active' : ''}`.trim()}
                aria-current={active ? 'page' : undefined}
                onClick={(e) => handleNavClick(e, item)}
              >
                {item.label}
              </Link>
            )
          })}
        </nav>

        <div className="header-actions">
          <button
            type="button"
            className={`icon-btn header-bgm-btn ${bgmPlaying ? 'is-playing' : ''}`.trim()}
            onClick={toggleBgm}
            aria-pressed={bgmPlaying}
            aria-label={bgmPlaying ? `暂停官网背景音乐（${bgmTitle}）` : `播放官网背景音乐（${bgmTitle}）`}
            title={bgmPlaying ? `正在播放：${bgmTitle}（点击暂停）` : `点击播放：${bgmTitle}`}
          >
            {bgmPlaying ? <Music2 size={18} /> : <VolumeX size={18} />}
          </button>
          <button
            type="button"
            className={`icon-btn header-sakura-btn ${sakuraEnabled ? 'is-active' : ''}`.trim()}
            onClick={toggleSakura}
            aria-pressed={sakuraEnabled}
            aria-label={sakuraEnabled ? '关闭樱花飘落特效' : '开启樱花飘落特效'}
            title={sakuraEnabled ? '关闭樱花飘落特效' : '开启樱花飘落特效'}
          >
            <Flower2 size={18} />
          </button>
          <button
            type="button"
            className="icon-btn header-theme-btn"
            onClick={toggleTheme}
            aria-label={theme === 'dark' ? '切换到浅色主题' : '切换到深色主题'}
            title={theme === 'dark' ? '切换到浅色主题' : '切换到深色主题'}
          >
            {theme === 'dark' ? <Sun size={18} /> : <Moon size={18} />}
          </button>
          <a
            className="icon-btn header-github"
            href={site.repo.url}
            aria-label="在 GitHub 查看 MikuMiku 开源仓库"
            title="GitHub 开源仓库"
            {...EXTERNAL_LINK_PROPS}
          >
            <Github size={19} />
          </a>
          <Link to="/#download" className="btn btn-primary btn-sm header-download" onClick={handleDownloadClick}>
            <ArrowDownToLine size={16} aria-hidden="true" />
            下载应用
          </Link>
          <button
            type="button"
            className="icon-btn mobile-menu-btn"
            aria-label={menuOpen ? '关闭导航菜单' : '打开导航菜单'}
            aria-expanded={menuOpen}
            aria-controls="mobile-nav-panel"
            onClick={() => setMenuOpen((v) => !v)}
          >
            {menuOpen ? <X size={21} /> : <Menu size={21} />}
          </button>
        </div>
      </div>

      {menuOpen && (
        <>
          <button
            type="button"
            className="mobile-menu-backdrop"
            aria-label="关闭导航菜单"
            tabIndex={-1}
            onClick={() => setMenuOpen(false)}
          />
          <div id="mobile-nav-panel" className="mobile-menu">
            <nav className="mobile-menu__nav" aria-label="移动端导航">
              {NAV_ITEMS.map((item, i) => {
                const active = activeKey === item.key
                return (
                  <Link
                    key={item.key}
                    to={item.to}
                    className={`mobile-menu__link ${active ? 'is-active' : ''}`.trim()}
                    style={{ '--menu-index': i } as CSSProperties}
                    onClick={(e) => handleNavClick(e, item)}
                  >
                    <span className="mobile-menu__num">{String(i + 1).padStart(2, '0')}</span>
                    {item.label}
                  </Link>
                )
              })}
            </nav>
            <div className="mobile-menu__footer">
              <Link to="/#download" className="btn btn-primary btn-block" onClick={handleDownloadClick}>
                <ArrowDownToLine size={17} aria-hidden="true" />
                下载 Android 版
              </Link>
              <div className="mobile-menu__meta">
                <button type="button" className="btn btn-outline btn-sm" onClick={toggleBgm}>
                  {bgmPlaying ? <Music2 size={16} /> : <VolumeX size={16} />}
                  {bgmPlaying ? '暂停 BGM' : '播放 BGM'}
                </button>
                <button type="button" className="btn btn-outline btn-sm" onClick={toggleSakura}>
                  <Flower2 size={16} />
                  {sakuraEnabled ? '关闭樱花' : '开启樱花'}
                </button>
                <button type="button" className="btn btn-outline btn-sm" onClick={toggleTheme}>
                  {theme === 'dark' ? <Sun size={16} /> : <Moon size={16} />}
                  {theme === 'dark' ? '浅色主题' : '深色主题'}
                </button>
                <a className="btn btn-outline btn-sm" href={site.repo.url} {...EXTERNAL_LINK_PROPS}>
                  <Github size={16} />
                  GitHub
                </a>
              </div>
            </div>
          </div>
        </>
      )}
    </header>
  )
}
